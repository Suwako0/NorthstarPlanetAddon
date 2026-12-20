package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * 轨道哨戒机枪（{@code orbital_sentry_gun}，规格书 {@code docs/ORBITAL-SENTRY-GUN-SPEC.md}）。
 *
 * <p>空投落地 → 三脚架展开 → 自动索敌 → 有限弹链射击 → 弹药耗尽 / 寿命到期 / 主人离线 / 处决伤害时
 * 冒烟回收（discard）。绝不破坏方块、不拦截 Boss 回血累计、不提供 NOVA 掩体。</p>
 */
public class OrbitalSentryGunEntity extends Entity implements GeoEntity {

    /** 空中下落（渲染器按 dropHeight 抬升，逻辑坐标停在落点）。 */
    public static final int STATE_FALLING = 0;
    /** 落地后三脚架/枪管展开，不索敌、不开火。 */
    public static final int STATE_DEPLOYING = 1;
    /** 索敌开火。 */
    public static final int STATE_ACTIVE = 2;

    /** 逻辑/视觉枪口点高度（相对实体脚底）。 */
    public static final double MUZZLE_HEIGHT = 1.35D;

    private static final ResourceLocation GEO_RESOURCE =
            IndustryModule.id("geo/entity/orbital_sentry_gun.geo.json");
    private static final ResourceLocation TEXTURE_RESOURCE =
            IndustryModule.id("textures/entity/orbital_sentry_gun.png");
    private static final ResourceLocation ANIMATION_RESOURCE =
            IndustryModule.id("animations/entity/orbital_sentry_gun.animation.json");

    private static final RawAnimation ANIM_DEPLOY = RawAnimation.begin().thenPlay("deploy");
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FALL_TICKS =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_DROP_HEIGHT =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_AMMO =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_YAW =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_FIRE_FLASH_TICKS =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TRACER_LENGTH =
            SynchedEntityData.defineId(OrbitalSentryGunEntity.class, EntityDataSerializers.FLOAT);

    private static final String TAG_STATE = "SentryState";
    private static final String TAG_STATE_TICKS = "SentryStateTicks";
    private static final String TAG_AMMO = "SentryAmmo";
    private static final String TAG_OWNER = "OwnerUUID";

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID ownerUuid;
    private int ammo;
    /** 当前目标实体 id（不保存 NBT，读档后重新索敌）。 */
    private int targetId = -1;

    public OrbitalSentryGunEntity(EntityType<? extends OrbitalSentryGunEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 供 Ponder 演示场景直接进入战斗待机态。 */
    public void configureForPonder(float aimYaw) {
        this.entityData.set(DATA_STATE, STATE_ACTIVE);
        this.entityData.set(DATA_STATE_TICKS, 20);
        this.entityData.set(DATA_AIM_YAW, aimYaw);
        this.entityData.set(DATA_AIM_PITCH, 0.0F);
    }

    /** 在轨道定位信标解析出的落点生成一台哨戒机枪。 */
    public static OrbitalSentryGunEntity create(ServerLevel level, Vec3 target, @Nullable UUID ownerUuid) {
        OrbitalSentryGunEntity entity = new OrbitalSentryGunEntity(ModEntities.ORBITAL_SENTRY_GUN.get(), level);
        entity.setPos(target.x, target.y, target.z);
        entity.ownerUuid = ownerUuid;
        entity.ammo = IndustryConfig.orbitalSentryAmmo();
        entity.entityData.set(DATA_FALL_TICKS, IndustryConfig.orbitalSentryFallTicks());
        entity.entityData.set(DATA_DROP_HEIGHT, (float) IndustryConfig.orbitalSentryDropHeight());
        entity.entityData.set(DATA_AMMO, entity.ammo);
        entity.setState(STATE_FALLING, 0);
        return entity;
    }

    // ------------------------------------------------------------------ 数量限制（派发时用）

    /** 某玩家名下所有维度中尚未移除的哨戒机枪数量。 */
    public static int countActiveFor(MinecraftServer server, UUID owner) {
        if (server == null || owner == null) {
            return 0;
        }
        int count = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof OrbitalSentryGunEntity sentry
                        && !sentry.isRemoved()
                        && owner.equals(sentry.getOwnerUuid())) {
                    count++;
                }
            }
        }
        return count;
    }

    /** 某维度中所有哨戒机枪（含 FALLING / DEPLOYING）数量。 */
    public static int countActiveInLevel(ServerLevel level) {
        if (level == null) {
            return 0;
        }
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof OrbitalSentryGunEntity sentry && !sentry.isRemoved()) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ 同步数据

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, STATE_FALLING);
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_FALL_TICKS, 0);
        builder.define(DATA_DROP_HEIGHT, 0.0F);
        builder.define(DATA_AMMO, 0);
        builder.define(DATA_AIM_YAW, 0.0F);
        builder.define(DATA_AIM_PITCH, 0.0F);
        builder.define(DATA_FIRE_FLASH_TICKS, 0);
        builder.define(DATA_TRACER_LENGTH, 0.0F);
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        int flash = this.getFireFlashTicks();
        if (flash > 0) {
            this.entityData.set(DATA_FIRE_FLASH_TICKS, flash - 1);
        }

        int state = this.getSentryState();
        int ticks = this.getStateTicks();
        switch (state) {
            case STATE_FALLING -> tickFalling(serverLevel, ticks);
            case STATE_DEPLOYING -> tickDeploying(serverLevel, ticks);
            case STATE_ACTIVE -> tickActive(serverLevel, ticks);
            default -> this.recoverAndDiscard(serverLevel);
        }
    }

    private void tickFalling(ServerLevel serverLevel, int ticks) {
        int fallTicks = Math.max(1, this.getFallTicks());
        int next = ticks + 1;
        if (next >= fallTicks) {
            this.setState(STATE_DEPLOYING, 0);
            double x = this.getX();
            double y = this.getY();
            double z = this.getZ();
            serverLevel.playSound(null, x, y, z, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 1.1F);
            VfxNetwork.shockwave(serverLevel, x, y + 0.1D, z,
                    0.6F, 3.0F, 0.8F, 12, 0xFFE59E, 0xFF6A1E, 0.25F, 10.0F);
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.CLOUD,
                    x, y + 0.3D, z, 12, 0.8D, 0.2D, 0.8D, 0.02D);
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    private void tickDeploying(ServerLevel serverLevel, int ticks) {
        int deployTicks = Math.max(1, IndustryConfig.orbitalSentryDeployTicks());
        int next = ticks + 1;
        if (next >= deployTicks) {
            this.setState(STATE_ACTIVE, 0);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8F, 1.0F);
            VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.15D, this.getZ(),
                    0.8F, 4.0F, 0.8F, 12, 0x5CE6E0, 0xE8FFFF, 0.0F, 0.0F);
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    private void tickActive(ServerLevel serverLevel, int ticks) {
        int activeTicks = ticks + 1;
        // 每 20 tick 检查一次主人是否离线；离线立即回收（避免无主哨戒机枪绕过玩家 DPS 预算）
        if (this.ownerUuid != null && activeTicks % 20 == 0
                && serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid) == null) {
            this.recoverAndDiscard(serverLevel);
            return;
        }
        if (activeTicks >= IndustryConfig.orbitalSentryLifeTicks() || this.ammo <= 0) {
            this.recoverAndDiscard(serverLevel);
            return;
        }
        this.entityData.set(DATA_STATE_TICKS, activeTicks);

        LivingEntity target = this.resolveCurrentTarget(serverLevel);
        if (target == null || activeTicks % IndustryConfig.orbitalSentryScanIntervalTicks() == 0) {
            target = this.acquireTarget(serverLevel);
            this.targetId = target != null ? target.getId() : -1;
        }
        if (target == null) {
            return;
        }
        this.updateAim(target);
        if (activeTicks % IndustryConfig.orbitalSentryFireIntervalTicks() == 0) {
            this.tryFire(serverLevel, target);
        }
    }

    // ------------------------------------------------------------------ 索敌 / 瞄准 / 开火

    @Nullable
    private LivingEntity resolveCurrentTarget(ServerLevel level) {
        if (this.targetId < 0) {
            return null;
        }
        Entity entity = level.getEntity(this.targetId);
        if (entity instanceof LivingEntity living
                && this.isValidTarget(living)
                && this.hasLineOfSight(level, living.getBoundingBox().getCenter())) {
            return living;
        }
        return null;
    }

    @Nullable
    private LivingEntity acquireTarget(ServerLevel level) {
        double range = IndustryConfig.orbitalSentryRange();
        AABB box = new AABB(this.position(), this.position()).inflate(range);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box, this::isValidTarget)) {
            double distance = candidate.position().distanceTo(this.position());
            if (distance > range) {
                continue;
            }
            if (!this.hasLineOfSight(level, candidate.getBoundingBox().getCenter())) {
                continue;
            }
            double score = distance;
            if (candidate instanceof AbstractBossEntity) {
                score += IndustryConfig.orbitalSentryBossPriorityPenalty();
            }
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private boolean isValidTarget(LivingEntity living) {
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (!(living instanceof Enemy)) {
            return false;
        }
        if (living instanceof Player) {
            return false;
        }
        if (living instanceof OwnableEntity) {
            return false;
        }
        if (living instanceof AbstractBossEntity boss) {
            // 无主模式（仅测试/调试）不索敌任何 Boss
            if (this.ownerUuid == null) {
                return false;
            }
            if (!boss.usesOrbitalCycle()) {
                return false;
            }
            if (boss.isDamageImmune()) {
                return false;
            }
        }
        double range = IndustryConfig.orbitalSentryRange();
        return living.position().distanceToSqr(this.position()) <= range * range;
    }

    /** 从枪口点（再沿目标方向前移 0.5 格避免打到自己）到目标中心做方块遮挡检测。 */
    private boolean hasLineOfSight(ServerLevel level, Vec3 end) {
        Vec3 start = this.position().add(0.0D, MUZZLE_HEIGHT, 0.0D);
        Vec3 delta = end.subtract(start);
        if (delta.lengthSqr() < 1.0E-4D) {
            return true;
        }
        Vec3 from = start.add(delta.normalize().scale(0.5D));
        BlockHitResult hit = level.clip(new ClipContext(
                from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() != HitResult.Type.BLOCK;
    }

    private void updateAim(LivingEntity target) {
        Vec3 muzzle = this.position().add(0.0D, MUZZLE_HEIGHT, 0.0D);
        Vec3 center = target.getBoundingBox().getCenter();
        double dx = center.x - muzzle.x;
        double dy = center.y - muzzle.y;
        double dz = center.z - muzzle.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, horizontal) * (180.0D / Math.PI));
        this.entityData.set(DATA_AIM_YAW, yaw);
        this.entityData.set(DATA_AIM_PITCH, pitch);
    }

    private void tryFire(ServerLevel level, LivingEntity target) {
        if (this.ammo <= 0 || !this.isValidTarget(target)) {
            return;
        }
        Vec3 end = target.getBoundingBox().getCenter();
        if (!this.hasLineOfSight(level, end)) {
            this.targetId = -1;
            return;
        }
        ServerPlayer owner = null;
        if (this.ownerUuid != null) {
            owner = level.getServer().getPlayerList().getPlayer(this.ownerUuid);
            if (owner == null) {
                return;
            }
        }

        this.ammo--;
        this.entityData.set(DATA_AMMO, this.ammo);
        float damage = (float) IndustryConfig.orbitalSentryAttackDamage();
        if (target instanceof AbstractBossEntity) {
            damage *= (float) IndustryConfig.orbitalSentryBossDamageMultiplier();
        }
        DamageSource source = ModDamageSources.orbitalSentryBullet(level, this, owner);
        target.hurt(source, damage);

        Vec3 muzzle = this.position().add(0.0D, MUZZLE_HEIGHT, 0.0D);
        this.updateAim(target);
        this.entityData.set(DATA_FIRE_FLASH_TICKS, 2);
        this.entityData.set(DATA_TRACER_LENGTH, (float) muzzle.distanceTo(end));
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.55F,
                0.55F + level.getRandom().nextFloat() * 0.08F);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.spark(0xFFE59E, 0xFFFFFF, 0.18F, 0.03F, 8, 0.02F),
                end.x, end.y, end.z, 3, 0.12D, 0.12D, 0.12D, 0.02D);
    }

    /** 冒烟回收：烟雾 + 少量火花 + 声响，然后 discard；不掉物品、不改方块。 */
    private void recoverAndDiscard(ServerLevel level) {
        VfxNetwork.forceParticles(level, ParticleTypes.SMOKE,
                this.getX(), this.getY() + 0.8D, this.getZ(), 14, 0.6D, 0.6D, 0.6D, 0.03D);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.spark(0xFFE59E, 0xFF6A1E, 0.20F, 0.03F, 12, 0.02F),
                this.getX(), this.getY() + 0.8D, this.getZ(), 6, 0.4D, 0.4D, 0.4D, 0.02D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.BLOCKS, 0.8F, 1.1F);
        this.discard();
    }

    // ------------------------------------------------------------------ 物理 / 免疫契约

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.recoverAndDiscard(serverLevel);
            } else {
                this.discard();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(2.0D, 2.5D, 2.0D);
    }

    // ------------------------------------------------------------------ 状态访问

    public int getSentryState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public int getFallTicks() {
        return this.entityData.get(DATA_FALL_TICKS);
    }

    public float getDropHeight() {
        return this.entityData.get(DATA_DROP_HEIGHT);
    }

    public int getAmmo() {
        return this.entityData.get(DATA_AMMO);
    }

    public float getAimYaw() {
        return this.entityData.get(DATA_AIM_YAW);
    }

    public float getAimPitch() {
        return this.entityData.get(DATA_AIM_PITCH);
    }

    public int getFireFlashTicks() {
        return this.entityData.get(DATA_FIRE_FLASH_TICKS);
    }

    public float getTracerLength() {
        return this.entityData.get(DATA_TRACER_LENGTH);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    private void setState(int state, int ticks) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, ticks);
    }

    // ------------------------------------------------------------------ GeckoLib 资源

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
        // 单控制器：deploy 展开一次，idle 待机循环；yaw/gun 的瞄准旋转由渲染器程序化设置
        controllers.add(new AnimationController<>(this, "main", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<OrbitalSentryGunEntity> state) {
        int sentryState = this.getSentryState();
        if (sentryState == STATE_DEPLOYING) {
            state.getController().setAnimation(ANIM_DEPLOY);
            return PlayState.CONTINUE;
        }
        if (sentryState == STATE_ACTIVE) {
            state.getController().setAnimation(ANIM_IDLE);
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
        if (state < STATE_FALLING || state > STATE_ACTIVE) {
            state = STATE_FALLING;
        }
        this.setState(state, Math.max(0, tag.getInt(TAG_STATE_TICKS)));
        this.ammo = tag.contains(TAG_AMMO)
                ? Mth.clamp(tag.getInt(TAG_AMMO), 0, 2000)
                : IndustryConfig.orbitalSentryAmmo();
        this.ownerUuid = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        this.entityData.set(DATA_AMMO, this.ammo);
        this.entityData.set(DATA_FALL_TICKS, IndustryConfig.orbitalSentryFallTicks());
        this.entityData.set(DATA_DROP_HEIGHT, (float) IndustryConfig.orbitalSentryDropHeight());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt(TAG_STATE, this.getSentryState());
        tag.putInt(TAG_STATE_TICKS, this.getStateTicks());
        tag.putInt(TAG_AMMO, this.ammo);
        if (this.ownerUuid != null) {
            tag.putUUID(TAG_OWNER, this.ownerUuid);
        }
    }
}
