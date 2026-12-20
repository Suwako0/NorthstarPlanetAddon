package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

/**
 * 轨道穿甲柱实体：锁定（2.0s）→ 高速穿顶坠落（0.4s）→ 钉地实体掩体态（最长 30s）。
 *
 * <p>严格遵守规格书约束：</p>
 * <ul>
 *   <li>无重力、不可推动、免疫一切常规伤害（仅在 Boss 全向大招结算时通过 {@link #shatterByBossNova()} 碎裂）；</li>
 *   <li>无任何附加光环（禁止引力场、减速场、增伤光环），仅承担「撞击打断回血 + 实心掩体柱」职责；</li>
 *   <li>绝不破坏任何世界方块。</li>
 * </ul>
 */
public class OrbitalPiercerEntity extends Entity implements GeoEntity {

    private static final ResourceLocation GEO_RESOURCE =
            IndustryModule.id("geo/entity/orbital_piercer.geo.json");
    private static final ResourceLocation TEXTURE_RESOURCE =
            IndustryModule.id("textures/entity/orbital_piercer.png");
    private static final ResourceLocation ANIMATION_RESOURCE =
            IndustryModule.id("animations/entity/orbital_piercer.animation.json");

    private static final RawAnimation ANIM_DROPPING =
            RawAnimation.begin().thenLoop("dropping");
    private static final RawAnimation ANIM_IMPACT_THEN_ANCHORED =
            RawAnimation.begin()
                    .then("impact", Animation.LoopType.PLAY_ONCE)
                    .thenLoop("anchored");

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);

    /** 锁定态（40 tick = 2.0s）：地面雷达圈 + 垂直定位激光 + 渐急蜂鸣。 */
    public static final int STATE_LOCKING = 0;
    /** 坠落态（8 tick = 0.4s）：从 y+72 沿微斜轨道高速砸落并触发撞击。 */
    public static final int STATE_DROPPING = 1;
    /** 锚定掩体态（最长 600 tick = 30.0s）：实心柱体掩体。 */
    public static final int STATE_ANCHORED = 2;

    public static final int LOCKING_DURATION_TICKS = 40;
    public static final int DROPPING_DURATION_TICKS = 8;
    public static final int ANCHORED_MAX_TICKS = 600;

    /** 打断金星 Boss 回血的水平扫描半径（格）与垂直容差（±格）。 */
    public static final double BOSS_INTERRUPT_RADIUS = 5.5D;
    public static final double BOSS_INTERRUPT_VERTICAL_TOLERANCE = 6.0D;

    /** 撞击波对敌对实体的扫描半径（格）与固定伤害。 */
    public static final double IMPACT_DAMAGE_RADIUS = 5.5D;
    public static final float IMPACT_DAMAGE = 30.0F;

    /** 坠落视觉起始高度偏移（格）。 */
    public static final float DROP_START_HEIGHT = 72.0F;
    /** 坠落途经这两处时额外释放音爆冲击环（格）。 */
    public static final float DROP_SONIC_RING_HIGH = 30.0F;
    public static final float DROP_SONIC_RING_LOW = 12.0F;
    /** 落地后白热散热冷却时长（3 秒）。 */
    public static final int HEAT_COOLING_TICKS = 60;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(OrbitalPiercerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(OrbitalPiercerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TILT_PITCH =
            SynchedEntityData.defineId(OrbitalPiercerEntity.class, EntityDataSerializers.FLOAT);

    private static final String TAG_STATE = "PiercerState";
    private static final String TAG_STATE_TICKS = "PiercerStateTicks";
    private static final String TAG_OWNER = "OwnerUUID";
    private static final String TAG_TILT_PITCH = "TiltPitch";

    @Nullable
    private UUID ownerUuid;
    /** 客户端本地平滑坠落帧计数，避免网络同步节拍导致坠落高度回弹闪烁。 */
    private int clientDropTicks;

    public OrbitalPiercerEntity(EntityType<? extends OrbitalPiercerEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 供 Ponder 演示场景直接进入锚定展开态（无服务端结算）。 */
    public void configureForPonder() {
        this.entityData.set(DATA_STATE, STATE_ANCHORED);
        this.entityData.set(DATA_STATE_TICKS, HEAT_COOLING_TICKS);
        this.entityData.set(DATA_TILT_PITCH, 4.5F);
    }

    public static OrbitalPiercerEntity create(ServerLevel level, Vec3 pos, @Nullable UUID ownerUuid) {
        OrbitalPiercerEntity entity = new OrbitalPiercerEntity(ModEntities.ORBITAL_PIERCER.get(), level);
        entity.setPos(pos.x, pos.y, pos.z);
        entity.ownerUuid = ownerUuid;
        // 电影感斜插：随机 4°~6° 倾角 + 0°~360° 朝向。
        float pitch = 4.0F + level.getRandom().nextFloat() * 2.0F;
        float yaw = level.getRandom().nextFloat() * 360.0F;
        entity.setYRot(yaw);
        entity.setXRot(pitch);
        entity.entityData.set(DATA_TILT_PITCH, pitch);
        entity.setState(STATE_LOCKING, 0);
        return entity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, STATE_LOCKING);
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_TILT_PITCH, 0.0F);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);

        if (this.level().isClientSide || !(this.level() instanceof ServerLevel serverLevel)) {
            if (this.getPiercerState() == STATE_DROPPING) {
                this.clientDropTicks = Math.min(DROPPING_DURATION_TICKS, this.clientDropTicks + 1);
            } else {
                this.clientDropTicks = 0;
            }
            return;
        }

        int state = this.getPiercerState();
        int ticks = this.getStateTicks();

        switch (state) {
            case STATE_LOCKING -> tickLocking(serverLevel, ticks);
            case STATE_DROPPING -> tickDropping(serverLevel, ticks);
            case STATE_ANCHORED -> tickAnchored(serverLevel, ticks);
            default -> this.discard();
        }
    }

    private void tickLocking(ServerLevel serverLevel, int ticks) {
        if (ticks == 0) {
            VfxNetwork.targetBeacon(serverLevel,
                    this.getX(), this.getY() + 0.08D, this.getZ(),
                    5.0F, 64.0F, 42, 0x5CE6E0, 0xFFE59E);
        }

        // 前半段每 8 tick、后半段每 4 tick 播放渐急锁定蜂鸣音。
        int pingInterval = ticks < (LOCKING_DURATION_TICKS / 2) ? 8 : 4;
        if (ticks % pingInterval == 0) {
            float progress = Math.min(1.0F, ticks / (float) LOCKING_DURATION_TICKS);
            float pitch = 0.85F + progress * 1.15F;
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 1.1F, pitch);
        }

        int next = ticks + 1;
        if (next >= LOCKING_DURATION_TICKS) {
            this.setState(STATE_DROPPING, 0);
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    private void tickDropping(ServerLevel serverLevel, int ticks) {
        if (ticks == 0) {
            VfxNetwork.plasmaPillar(serverLevel,
                    this.getX(), this.getY(), this.getZ(),
                    2.2F, 72.0F, 14, 0xF4FFD6, 0x5CE6E0, 0.70F);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.5F, 0.45F);
        }

        // 下落途经 y+30 / y+12 时释放两圈音爆冲击环（纯视觉，不破坏方块）
        float before = dropOffsetAt(ticks);
        float after = dropOffsetAt(ticks + 1);
        for (float ringY : new float[]{DROP_SONIC_RING_HIGH, DROP_SONIC_RING_LOW}) {
            if (before >= ringY && after <= ringY) {
                VfxNetwork.shockwave(serverLevel,
                        this.getX(), this.getY() + ringY, this.getZ(),
                        0.9F, 6.5F, 1.0F, 12,
                        0xF4FFD6, 0x5CE6E0, 0.35F, 24.0F);
            }
        }

        int next = ticks + 1;
        if (next >= DROPPING_DURATION_TICKS) {
            resolveImpact(serverLevel);
            this.setState(STATE_ANCHORED, 0);
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    private void tickAnchored(ServerLevel serverLevel, int ticks) {
        // 纯实体掩体态：严禁添加任何引力/减速/增伤光环。
        // 落地后 3 秒白热散热冷却：持续上升蒸汽粒子（发光强度渐变由渲染器按 anchoredTicks 着色）。
        if (ticks < HEAT_COOLING_TICKS && ticks % 2 == 0) {
            double spread = 0.55D + (ticks / (double) HEAT_COOLING_TICKS) * 0.9D;
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    this.getX(), this.getY() + 0.6D, this.getZ(),
                    3, spread, 0.35D, spread, 0.04D);
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.LARGE_SMOKE,
                    this.getX(), this.getY() + 1.1D, this.getZ(),
                    2, spread * 0.8D, 0.30D, spread * 0.8D, 0.03D);
        }
        int next = ticks + 1;
        if (next >= ANCHORED_MAX_TICKS) {
            emitDisintegrationFx(serverLevel, false);
            this.discard();
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    /** 第 8 tick 落地瞬间结算：冲击波特效、打断 Boss 回血、范围 30 点冲击伤（绝不破坏方块）。 */
    private void resolveImpact(ServerLevel serverLevel) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();

        VfxNetwork.shockwave(serverLevel,
                x, y + 0.15D, z,
                1.2F, 10.5F, 2.0F, 22,
                0x5CE6E0, 0xFFF4D2, 0.90F, 48.0F);
        serverLevel.playSound(null, x, y, z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.8F, 0.65F);
        serverLevel.playSound(null, x, y, z,
                SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.3F, 0.55F);

        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.spark(0x5CE6E0, 0xFFF4D2, 0.30F, 0.04F, 22, 0.02F),
                x, y + 0.6D, z,
                32, 1.8D, 0.6D, 1.8D, 0.18D);
        VfxNetwork.forceParticles(serverLevel,
                ParticleTypes.CLOUD,
                x, y + 0.3D, z,
                20, 1.5D, 0.2D, 1.5D, 0.12D);

        // 1. 扫描水平 ≤ 5.5 格（垂直容差 ±6 格）的 Boss，触发回血打断入口。
        AABB bossBox = new AABB(
                x - BOSS_INTERRUPT_RADIUS, y - BOSS_INTERRUPT_VERTICAL_TOLERANCE, z - BOSS_INTERRUPT_RADIUS,
                x + BOSS_INTERRUPT_RADIUS, y + BOSS_INTERRUPT_VERTICAL_TOLERANCE, z + BOSS_INTERRUPT_RADIUS);
        List<AbstractBossEntity> bosses = serverLevel.getEntitiesOfClass(AbstractBossEntity.class, bossBox,
                boss -> boss.isAlive()
                        && horizontalDistance(boss, x, z) <= BOSS_INTERRUPT_RADIUS
                        && Math.abs(boss.getY() - y) <= BOSS_INTERRUPT_VERTICAL_TOLERANCE);
        for (AbstractBossEntity boss : bosses) {
            boss.onOrbitalPiercerInterrupt(this);
        }

        // 2. 对 5.5 格内敌对实体（排除施放者与友方玩家）造成 30.0F 固定冲击伤。
        Entity owner = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
        DamageSource impactSource = serverLevel.damageSources().explosion(this, owner);
        AABB damageBox = new AABB(
                x - IMPACT_DAMAGE_RADIUS, y - 3.0D, z - IMPACT_DAMAGE_RADIUS,
                x + IMPACT_DAMAGE_RADIUS, y + 5.5D, z + IMPACT_DAMAGE_RADIUS);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, damageBox,
                target -> isValidImpactTarget(target, x, y, z));
        for (LivingEntity target : targets) {
            target.hurt(impactSource, IMPACT_DAMAGE);
        }
    }

    private boolean isValidImpactTarget(LivingEntity target, double x, double y, double z) {
        if (!target.isAlive() || target.isSpectator()) {
            return false;
        }
        // 排除施放者与所有友方玩家。
        if (target instanceof Player) {
            return false;
        }
        if (this.ownerUuid != null && this.ownerUuid.equals(target.getUUID())) {
            return false;
        }
        if (!(target instanceof Enemy)) {
            return false;
        }
        return horizontalDistance(target, x, z) <= IMPACT_DAMAGE_RADIUS
                && Math.abs(target.getY() - y) <= 5.5D;
    }

    private static double horizontalDistance(Entity entity, double x, double z) {
        return Math.hypot(entity.getX() - x, entity.getZ() - z);
    }

    /** 坠落第 {@code ticks} tick 时离最终落点的视觉高度偏移（匀加速下落）。 */
    private static float dropOffsetAt(int ticks) {
        float progress = Math.min(1.0F, ticks / (float) DROPPING_DURATION_TICKS);
        return DROP_START_HEIGHT * (1.0F - progress * progress);
    }

    /**
     * 当 Boss 完成 {@code NOVA_CAST} 全向大招爆发后调用：播放金属崩碎粒子与音效并退场。
     */
    public void shatterByBossNova() {
        if (this.isRemoved()) {
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            emitDisintegrationFx(serverLevel, true);
        }
        this.discard();
    }

    private void emitDisintegrationFx(ServerLevel serverLevel, boolean violentShatter) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();

        if (violentShatter) {
            serverLevel.playSound(null, x, y + 1.5D, z,
                    SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.BLOCKS, 1.5F, 0.72F);
            serverLevel.playSound(null, x, y + 1.5D, z,
                    SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.2F, 0.55F);
            serverLevel.playSound(null, x, y + 1.5D, z,
                    SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.4F, 0.62F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.spark(0x5CE6E0, 0xFFE59E, 0.28F, 0.04F, 20, 0.03F),
                    x, y + 1.8D, z,
                    36, 0.65D, 1.5D, 0.65D, 0.22D);
            VfxNetwork.forceParticles(serverLevel,
                    ParticleTypes.CRIT,
                    x, y + 1.8D, z,
                    28, 0.6D, 1.4D, 0.6D, 0.25D);
        } else {
            serverLevel.playSound(null, x, y + 1.5D, z,
                    SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.BLOCKS, 0.85F, 0.6F);
            VfxNetwork.forceParticles(serverLevel,
                    ParticleTypes.SMOKE,
                    x, y + 1.6D, z,
                    18, 0.5D, 1.2D, 0.5D, 0.04D);
        }
    }

    // ------------------------------------------------------------------ 物理 / 免疫契约

    @Override
    public boolean canBeCollidedWith() {
        return this.getPiercerState() == STATE_ANCHORED;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // 不可推动
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.discard();
            return true;
        }
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    // ------------------------------------------------------------------ 状态访问

    public int getPiercerState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public int getClientDropTicks() {
        return this.clientDropTicks;
    }

    /** 生成时随机到的斜插倾角（4°~6°，同步给客户端供渲染器使用）。 */
    public float getTiltPitch() {
        return this.entityData.get(DATA_TILT_PITCH);
    }

    /** 锚定态已经历的 tick（用于落地后 3 秒白热散热渐变）。 */
    public int getAnchoredTicks() {
        return this.getPiercerState() == STATE_ANCHORED ? this.getStateTicks() : 0;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // 视觉总高 9 格、底座展开 3.8 格：上下左右外扩 3.5 格，防止贴近柱脚抬头时被视锥剔除。
        return this.getBoundingBox().inflate(3.5D, 3.5D, 3.5D);
    }

    public boolean isAnchored() {
        return this.getPiercerState() == STATE_ANCHORED;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public void setOwnerUuid(@Nullable UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    private void setState(int state, int ticks) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, ticks);
    }

    // ------------------------------------------------------------------ GeckoLib 资源与单控制器

    public static ResourceLocation geoResource() {
        return GEO_RESOURCE;
    }

    public static ResourceLocation textureResource() {
        return TEXTURE_RESOURCE;
    }

    public static ResourceLocation animationResource() {
        return ANIMATION_RESOURCE;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<OrbitalPiercerEntity> state) {
        int piercerState = this.getPiercerState();
        if (piercerState == STATE_DROPPING) {
            state.getController().setAnimation(ANIM_DROPPING);
            return PlayState.CONTINUE;
        }
        if (piercerState == STATE_ANCHORED) {
            state.getController().setAnimation(ANIM_IMPACT_THEN_ANCHORED);
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animCache;
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int state = tag.getInt(TAG_STATE);
        if (state < STATE_LOCKING || state > STATE_ANCHORED) {
            state = STATE_LOCKING;
        }
        int ticks = Math.max(0, tag.getInt(TAG_STATE_TICKS));
        this.setState(state, ticks);
        if (tag.contains(TAG_TILT_PITCH)) {
            this.entityData.set(DATA_TILT_PITCH, tag.getFloat(TAG_TILT_PITCH));
        }
        this.ownerUuid = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt(TAG_STATE, this.getPiercerState());
        tag.putInt(TAG_STATE_TICKS, this.getStateTicks());
        tag.putFloat(TAG_TILT_PITCH, this.getTiltPitch());
        if (this.ownerUuid != null) {
            tag.putUUID(TAG_OWNER, this.ownerUuid);
        }
    }
}
