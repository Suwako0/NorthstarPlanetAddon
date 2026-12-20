package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 轨道照明弹实体：高空伞降照明 + 范围标敌信标（规格书 §1.7）。
 *
 * <ul>
 *   <li>{@link #STATE_DESCENDING}（20 tick）：从部署点上方 +14 格拖着暖金磷光尾迹降落，到达后展开伞翼点亮灯笼；</li>
 *   <li>{@link #STATE_DEPLOYED}（600 tick）：缓降悬停 + 临时 {@code Blocks.LIGHT}(15) 强照明
 *       （吊灯自身 + 落点周围地表的 9 个光块环，真正照到地面）+ 每 20 tick 给周围敌对生物挂
 *       {@code Glowing} + 每 40 tick 青白扫描光环；</li>
 *   <li>绝不打断金星 Boss 的 {@code RECOVERING} 回血，也不提供 {@code NOVA_CAST} 掩体阴影；</li>
 *   <li>清理全部临时光源后离场，不破坏任何世界方块、零残留。</li>
 * </ul>
 */
public class OrbitalFlareEntity extends Entity implements GeoEntity {

    /** 下降态（20 tick = 1.0s）：自部署点上方 +14 格降落。 */
    public static final int STATE_DESCENDING = 0;
    /** 部署态（600 tick = 30s）：悬停照明 + 标敌。 */
    public static final int STATE_DEPLOYED = 1;

    public static final int DESCENDING_DURATION_TICKS = 20;
    public static final int DEPLOYED_DURATION_TICKS = 600;

    /** 露天时部署在目标上方的高度（格）。 */
    public static final double DEPLOY_HIGH_OFFSET = 18.0D;
    /** 上方扫描的最大高度（格）。 */
    public static final double DEPLOY_SCAN_HEIGHT = 20.0D;
    /** 有屋顶时部署在屋顶下方多少格。 */
    public static final double DEPLOY_CEILING_CLEARANCE = 3.5D;
    /** 部署高度相对目标点的最低净空。 */
    public static final double DEPLOY_MIN_HEIGHT = 3.0D;
    /** 下降视觉起点偏移（格）。 */
    public static final double DESCEND_VISUAL_OFFSET = 14.0D;

    /** 部署后每 tick 缓降距离（格）。 */
    public static final double DESCEND_SPEED = 0.008D;
    /** 距下方实心方块不足该值时原地悬停不再下降。 */
    public static final double HOVER_CLEARANCE = 5.0D;

    /** 标敌扫描：水平半径 / 垂直范围 / Glowing 时长（tick）。 */
    public static final double SCAN_HORIZONTAL_RADIUS = 40.0D;
    public static final double SCAN_VERTICAL_RANGE = 28.0D;
    public static final int GLOWING_DURATION_TICKS = 60;

    public static final int LIGHT_INTERVAL_TICKS = 10;
    public static final int SCAN_INTERVAL_TICKS = 20;
    public static final int RING_INTERVAL_TICKS = 40;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(OrbitalFlareEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(OrbitalFlareEntity.class, EntityDataSerializers.INT);

    /** GeckoLib 资源（Blockbench 工程导出的 4.5 格高空伞灯）。 */
    private static final ResourceLocation GEO_RESOURCE = IndustryModule.id("geo/entity/orbital_flare.geo.json");
    private static final ResourceLocation TEXTURE_RESOURCE = IndustryModule.id("textures/entity/orbital_flare.png");
    private static final ResourceLocation ANIMATION_RESOURCE =
            IndustryModule.id("animations/entity/orbital_flare.animation.json");
    private static final RawAnimation ANIM_DESCENDING = RawAnimation.begin().thenLoop("descending");
    private static final RawAnimation ANIM_DEPLOYED = RawAnimation.begin().thenLoop("deployed");

    private static final String TAG_STATE = "FlareState";
    private static final String TAG_STATE_TICKS = "FlareStateTicks";
    private static final String TAG_OWNER = "OwnerUUID";
    private static final String TAG_LIGHTS = "PlacedLights";

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);

    /** 本实体放置过的临时光源坐标（退出时严格还原为空气）。 */
    private final Set<BlockPos> placedLights = new LinkedHashSet<>();

    @Nullable
    private UUID ownerUuid;
    private int clientDescendTicks;

    public OrbitalFlareEntity(EntityType<? extends OrbitalFlareEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** 供 Ponder 演示场景直接进入高空展开悬停态。 */
    public void configureForPonder() {
        this.entityData.set(DATA_STATE, STATE_DEPLOYED);
        this.entityData.set(DATA_STATE_TICKS, 20);
    }

    /** 在目标点上方的高空净空处生成照明弹（露天与洞穴自适应）。 */
    public static OrbitalFlareEntity create(ServerLevel level, Vec3 target, @Nullable UUID ownerUuid) {
        OrbitalFlareEntity entity = new OrbitalFlareEntity(ModEntities.ORBITAL_FLARE.get(), level);
        double deployY = computeDeployY(level, target);
        entity.setPos(target.x, deployY, target.z);
        entity.ownerUuid = ownerUuid;
        entity.setState(STATE_DESCENDING, 0);
        return entity;
    }

    /**
     * 高空部署高度自适应：从 {@code targetY} 向上扫描最多 +20 格；
     * 全程畅通则部署于 {@code targetY + 18} 格，否则部署于屋顶下方 3.5 格（不低于 {@code targetY + 3.0}）。
     */
    public static double computeDeployY(ServerLevel level, Vec3 target) {
        double targetY = target.y;
        int x = Mth.floor(target.x);
        int z = Mth.floor(target.z);
        int startY = Mth.floor(targetY) + 1;
        int maxY = Mth.floor(targetY + DEPLOY_SCAN_HEIGHT);
        for (int y = startY; y <= maxY; y++) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                // 有实心屋顶：部署在屋顶下方 3.5 格的净空高度（最低不低于目标 +3）
                return Math.max(targetY + DEPLOY_MIN_HEIGHT, y - DEPLOY_CEILING_CLEARANCE);
            }
        }
        return targetY + DEPLOY_HIGH_OFFSET;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, STATE_DESCENDING);
        builder.define(DATA_STATE_TICKS, 0);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);

        if (this.level().isClientSide || !(this.level() instanceof ServerLevel serverLevel)) {
            if (this.getFlareState() == STATE_DESCENDING) {
                this.clientDescendTicks = Math.min(DESCENDING_DURATION_TICKS, this.clientDescendTicks + 1);
            } else {
                this.clientDescendTicks = 0;
            }
            return;
        }

        int state = this.getFlareState();
        int ticks = this.getStateTicks();
        if (state == STATE_DESCENDING) {
            tickDescending(serverLevel, ticks);
        } else if (state == STATE_DEPLOYED) {
            tickDeployed(serverLevel, ticks);
        } else {
            clearLights(serverLevel);
            this.discard();
        }
    }

    private void tickDescending(ServerLevel serverLevel, int ticks) {
        // 暖金磷光尾迹
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.spark(0xFFE59E, 0xFFF6DC, 0.28F, 0.05F, 14, 0.02F),
                this.getX(), this.getY() + DESCEND_VISUAL_OFFSET * (1.0D - ticks / (double) DESCENDING_DURATION_TICKS),
                this.getZ(), 3, 0.12D, 0.25D, 0.12D, 0.02D);
        VfxNetwork.forceParticles(serverLevel, ParticleTypes.END_ROD,
                this.getX(), this.getY() + DESCEND_VISUAL_OFFSET * (1.0D - ticks / (double) DESCENDING_DURATION_TICKS),
                this.getZ(), 2, 0.1D, 0.2D, 0.1D, 0.01D);

        int next = ticks + 1;
        if (next >= DESCENDING_DURATION_TICKS) {
            // 到达瞬间展开八角云帆伞翼并点亮白热磷光灯笼
            this.setState(STATE_DEPLOYED, 0);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.4F, 1.1F);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.4F, 1.35F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glow(0xFFFFFF, 0xFFE59E, 0.32F, 0.06F, 18, -0.01F),
                    this.getX(), this.getY() + 1.0D, this.getZ(), 24, 1.2D, 0.5D, 1.2D, 0.05D);
            updateLights(serverLevel);
        } else {
            this.entityData.set(DATA_STATE_TICKS, next);
        }
    }

    private void tickDeployed(ServerLevel serverLevel, int ticks) {
        int next = ticks + 1;
        if (next >= DEPLOYED_DURATION_TICKS) {
            // 30 秒到期：清理全部临时光源、熄灭烟尘与轻音后退场
            clearLights(serverLevel);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1.0F, 0.7F);
            VfxNetwork.forceParticles(serverLevel, ParticleTypes.SMOKE,
                    this.getX(), this.getY() + 1.0D, this.getZ(), 18, 0.6D, 0.8D, 0.6D, 0.03D);
            this.discard();
            return;
        }
        this.entityData.set(DATA_STATE_TICKS, next);

        // 缓降悬停：距下方实心方块不足 5 格时原地悬停
        if (distanceToSolidBelow() > HOVER_CLEARANCE) {
            double newY = this.getY() - DESCEND_SPEED;
            this.setPos(this.getX(), newY, this.getZ());
        }

        if (next % LIGHT_INTERVAL_TICKS == 0) {
            updateLights(serverLevel);
        }
        if (next % SCAN_INTERVAL_TICKS == 0) {
            markHostiles(serverLevel);
        }
        if (next % RING_INTERVAL_TICKS == 0) {
            emitScanRing(serverLevel);
        }
        if (next % 5 == 0) {
            // 持续飘落的青白磷光火星
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glow(0xFFFFFF, 0xFFE59E, 0.26F, 0.04F, 12, -0.02F),
                    this.getX(), this.getY() + 0.4D, this.getZ(), 4, 1.6D, 0.3D, 1.6D, 0.02D);
        }
    }

    /** 扫描下方首个可碰撞方块的距离（最多向下扫 12 格，未找到返回很大值）。 */
    private double distanceToSolidBelow() {
        int x = Mth.floor(this.getX());
        int z = Mth.floor(this.getZ());
        int startY = Mth.floor(this.getY()) - 1;
        for (int y = startY; y >= startY - 12; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (this.level().getBlockState(pos).blocksMotion()) {
                double top = y + 1.0D;
                return Math.max(0.0D, this.getY() - top);
            }
        }
        return Double.MAX_VALUE;
    }

    /**
     * 高空大范围强照明：在自身坐标与正下方投影空气格（至多 2 处）放置 {@code Blocks.LIGHT}(15)。
     * 另外在地表按配置半径布置一圈临时光块（中心 + 8 个方向），因为光照等级随距离每格 -1，
     * 18 格高空的吊灯自身照不到地面。仅替换 {@code isAir()} 方块；旧位置预先还原为空气，
     * 保证位置迁移 / 退出无残留。
     */
    private void updateLights(ServerLevel serverLevel) {
        Set<BlockPos> desired = new LinkedHashSet<>();
        BlockPos at = this.blockPosition();
        if (this.isAirOrOwnLight(serverLevel, at)) {
            desired.add(at);
        }
        BlockPos below = at.below();
        if (this.isAirOrOwnLight(serverLevel, below)) {
            desired.add(below);
        }
        addGroundIllumination(serverLevel, desired);
        // 先清除不再需要的旧光源
        for (BlockPos old : new LinkedHashSet<>(this.placedLights)) {
            if (!desired.contains(old)) {
                restoreLight(serverLevel, old);
            }
        }
        // 再放置新的临时光源
        for (BlockPos pos : desired) {
            if (!serverLevel.getBlockState(pos).isAir()) {
                continue;
            }
            serverLevel.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(
                    net.minecraft.world.level.block.LightBlock.LEVEL, 15), 3);
            this.placedLights.add(pos);
        }
    }

    /** 地面照明：在落点周围按配置半径布置一圈临时光块（中心 + 8 个方向）。 */
    private void addGroundIllumination(ServerLevel serverLevel, Set<BlockPos> desired) {
        double radius = IndustryConfig.orbitalFlareLightRadius();
        if (radius < 1.0D) {
            return;
        }
        int cx = Mth.floor(this.getX());
        int cz = Mth.floor(this.getZ());
        addGroundLightColumn(serverLevel, desired, cx, cz);
        int points = 8;
        for (int i = 0; i < points; i++) {
            double angle = i * Math.PI * 2.0D / points;
            int px = cx + Mth.floor(Math.cos(angle) * radius);
            int pz = cz + Mth.floor(Math.sin(angle) * radius);
            addGroundLightColumn(serverLevel, desired, px, pz);
        }
    }

    /** 从照明弹高度向下找地面，在地表上方首个空气层放一个光块（找不到地面就跳过）。 */
    private void addGroundLightColumn(ServerLevel serverLevel, Set<BlockPos> desired, int x, int z) {
        int startY = Mth.floor(this.getY()) - 1;
        int minY = Math.max(serverLevel.getMinBuildHeight(), startY - 96);
        for (int y = startY; y >= minY; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!serverLevel.getBlockState(pos).blocksMotion()) {
                continue;
            }
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos lightPos = new BlockPos(x, y + dy, z);
                if (this.isAirOrOwnLight(serverLevel, lightPos)) {
                    desired.add(lightPos);
                    return;
                }
            }
            return;
        }
    }

    /** 空气，或本实体此前放置的临时光块（避免周期刷新时把已经放好的光块误删、灯光闪烁）。 */
    private boolean isAirOrOwnLight(ServerLevel serverLevel, BlockPos pos) {
        BlockState state = serverLevel.getBlockState(pos);
        return state.isAir() || (state.is(Blocks.LIGHT) && this.placedLights.contains(pos));
    }

    private void restoreLight(ServerLevel serverLevel, BlockPos pos) {
        if (serverLevel.getBlockState(pos).is(Blocks.LIGHT)) {
            serverLevel.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        this.placedLights.remove(pos);
    }

    /** 严格清除本实体放置过的全部临时光源（onRemovedFromLevel / 超时 / 存档清理共用）。 */
    private void clearLights(ServerLevel serverLevel) {
        for (BlockPos pos : new LinkedHashSet<>(this.placedLights)) {
            restoreLight(serverLevel, pos);
        }
        this.placedLights.clear();
    }

    /** 高空光学扫描：给水平 40 格、垂直 ±28 格内所有敌对生物刷新 60 tick 的 Glowing。 */
    private void markHostiles(ServerLevel serverLevel) {
        AABB box = new AABB(
                this.getX() - SCAN_HORIZONTAL_RADIUS, this.getY() - SCAN_VERTICAL_RANGE, this.getZ() - SCAN_HORIZONTAL_RADIUS,
                this.getX() + SCAN_HORIZONTAL_RADIUS, this.getY() + SCAN_VERTICAL_RANGE, this.getZ() + SCAN_HORIZONTAL_RADIUS);
        var targets = serverLevel.getEntitiesOfClass(LivingEntity.class, box, target ->
                target.isAlive()
                        && !(target instanceof Player)
                        && target instanceof Enemy
                        && Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ()) <= SCAN_HORIZONTAL_RADIUS);
        for (LivingEntity target : targets) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOWING_DURATION_TICKS, 0,
                    false, false));
        }
    }

    /** 每 40 tick 向下扩散一圈青白扫描光环（轻量版冲击波）。 */
    private void emitScanRing(ServerLevel serverLevel) {
        VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() - 0.25D, this.getZ(),
                1.0F, 14.0F, 0.6F, 14, 0x5CE6E0, 0xFFFFFF, 0.0F, 0.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.glow(0x5CE6E0, 0xFFFFFF, 0.24F, 0.04F, 12, -0.01F),
                this.getX(), this.getY() - 0.4D, this.getZ(), 16, 6.0D, 0.1D, 6.0D, 0.01D);
    }

    // ------------------------------------------------------------------ 物理 / 免疫契约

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
            if (this.level() instanceof ServerLevel serverLevel) {
                clearLights(serverLevel);
            }
            this.discard();
            return true;
        }
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (this.level() instanceof ServerLevel serverLevel) {
            clearLights(serverLevel);
        }
        super.remove(reason);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (this.level() instanceof ServerLevel serverLevel) {
            clearLights(serverLevel);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // 视觉高约 4.5 格、顶伞跨度 3.2 格：外扩 2.5 格防视锥剔除。
        return this.getBoundingBox().inflate(2.5D, 2.5D, 2.5D);
    }

    // ------------------------------------------------------------------ 状态访问

    public int getFlareState() {
        return this.entityData.get(DATA_STATE);
    }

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

    private PlayState animationPredicate(AnimationState<OrbitalFlareEntity> state) {
        if (this.getFlareState() == STATE_DESCENDING) {
            state.getController().setAnimation(ANIM_DESCENDING);
        } else {
            state.getController().setAnimation(ANIM_DEPLOYED);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animCache;
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public int getClientDescendTicks() {
        return this.clientDescendTicks;
    }

    public boolean isDeployed() {
        return this.getFlareState() == STATE_DEPLOYED;
    }

    public int placedLightCount() {
        return this.placedLights.size();
    }

    public Set<BlockPos> placedLights() {
        return java.util.Collections.unmodifiableSet(this.placedLights);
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

    // ------------------------------------------------------------------ 存档

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int state = tag.getInt(TAG_STATE);
        if (state != STATE_DESCENDING && state != STATE_DEPLOYED) {
            state = STATE_DESCENDING;
        }
        this.setState(state, Math.max(0, tag.getInt(TAG_STATE_TICKS)));
        this.ownerUuid = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        this.placedLights.clear();
        if (tag.contains(TAG_LIGHTS)) {
            long[] arr = tag.getLongArray(TAG_LIGHTS);
            for (long encoded : arr) {
                this.placedLights.add(BlockPos.of(encoded));
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt(TAG_STATE, this.getFlareState());
        tag.putInt(TAG_STATE_TICKS, this.getStateTicks());
        if (this.ownerUuid != null) {
            tag.putUUID(TAG_OWNER, this.ownerUuid);
        }
        long[] arr = new long[this.placedLights.size()];
        int i = 0;
        for (BlockPos pos : this.placedLights) {
            arr[i++] = pos.asLong();
        }
        tag.put(TAG_LIGHTS, new LongArrayTag(arr));
    }
}
