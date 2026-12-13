package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 云帆鳐（Cloud Sail Ray）—— 金星云海的开阔空域里成群巡游的被动飞行生物。
 *
 * <p>几何来自 Blockbench 工程 {@code build/scratch/models/cloud_ray.bbmodel}：
 * 13 根骨骼 / 174 个方块，扁平机身 + 分层装甲 + 前置发光舷窗 + 左右三段翼 + 四节长尾。
 * 动画 {@code idle / glide / startle / hurt / death}，由单个控制器按同步动作位切换。</p>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>高度</b>：始终维持在地表之上 9 格（酸雨季压到 5 格）且不低于 y=72，叠加正弦起伏；
 *       它是“云海生物”，不会贴地，也不会飞进虚空；</li>
 *   <li><b>巡游</b>：在出生点周围 8–22 格随机取点，滑翔过去后悬停 3–8 秒；</li>
 *   <li><b>群飞</b>：每 8 tick 取 12 格内最多 4 只同类做轻量分离 + 方向对齐，所以它们会自然编成松散的队；</li>
 *   <li><b>惊飞</b>：受击、或被玩家贴到 4 格内且视线通畅时，向反方向 26–34 格、抬升 6–11 格急飞 2.75 秒，
 *       播 {@code startle} 并留下云迹；冷却 8 秒，避免被一路追着无限加速；</li>
 *   <li><b>酸雨季</b>：{@link AcidMonsoonManager#isAcidRaining} 为真时整体压低 4 格、巡游速度略快——
 *       读起来像在暴雨前贴着云层赶路；</li>
 *   <li><b>死亡</b>：失去悬浮、翻滚下坠；被涅斐勒召唤的个体不掉落。</li>
 * </ul>
 *
 * <h2>生成条件（{@link #checkSpawnRules}）</h2>
 * <ul>
 *   <li>只在金星维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y 50–220，自身与上方 2 格是空气，且不低于地形最高点（原版刷怪器只会把自然生成点给到
 *       地表 / 地表上一格，所以这里只排除“地下”；刷出来后由 AI 自己爬升到地表之上 9 格）；</li>
 *   <li>能看到天空且局部亮度 &gt; 6（云海生物只在开阔空域出现）；</li>
 *   <li>刷怪蛋 / 指令 / Boss 召唤等非自然来源直接放行。</li>
 * </ul>
 */
public class CloudRayEntity extends PathfinderMob implements GeoEntity {

    // ------------------------------------------------------------------ 移动参数
    /** 巡游转向加速度（稳态约 0.16–0.24 格/tick）。 */
    private static final double CRUISE_STEER = 0.028D;
    /** 惊飞转向加速度。 */
    private static final double STARTLE_STEER = 0.062D;
    /** 巡游水平限速。 */
    private static final double MAX_CRUISE = 0.26D;
    /** 惊飞水平限速。 */
    private static final double MAX_STARTLE = 0.46D;
    /** 巡游半径（以出生点为中心）。 */
    private static final double WANDER_RADIUS = 22.0D;
    /** 悬停时离地高度。 */
    private static final double ALTITUDE_NORMAL = 9.0D;
    /** 酸雨季压低后的离地高度。 */
    private static final double ALTITUDE_RAIN = 5.0D;
    /** 云海最低巡航高度。 */
    private static final double MIN_ALTITUDE = 72.0D;
    /** 惊飞持续 tick（2.75 s）。 */
    private static final int STARTLE_TICKS = 55;
    /** 惊飞冷却（8 s）。 */
    private static final int STARTLE_COOLDOWN = 160;
    /** 巡游目标的有效时长。 */
    private static final int CRUISE_MIN = 120;
    private static final int CRUISE_MAX = 280;
    /** 到点后的悬停时长。 */
    private static final int HOVER_MIN = 60;
    private static final int HOVER_MAX = 160;
    /** 群飞扫描间隔。 */
    private static final int FLOCK_INTERVAL = 8;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_GLIDE = RawAnimation.begin().thenLoop("glide");
    private static final RawAnimation ANIM_STARTLE = RawAnimation.begin().then("startle", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 动作 id：0 = 无，1 = 惊飞，2 = 受击。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_STARTLE = 1;
    public static final int ACTION_HURT = 2;

    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            CloudRayEntity.class, EntityDataSerializers.BYTE);
    /** 同步“是否在推进”给客户端，动画控制器用它选 glide / idle（不能只信客户端的 delta）。 */
    private static final EntityDataAccessor<Boolean> DATA_GLIDING = SynchedEntityData.defineId(
            CloudRayEntity.class, EntityDataSerializers.BOOLEAN);

    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            VenusModule.id("entities/cloud_ray"));

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 出生点 / 归巢点。 */
    @Nullable
    private Vec3 home;
    /** 当前巡游目标。 */
    @Nullable
    private Vec3 cruiseTarget;
    /** 惊飞目标。 */
    @Nullable
    private Vec3 fleeTarget;
    /** 群飞转向分量，每 {@link #FLOCK_INTERVAL} tick 重算一次。 */
    private Vec3 flockSteer = Vec3.ZERO;

    private int cruiseTicks;
    private int hoverTicks;
    private int startleTicks;
    private int startleCooldown;
    private int actionTicks;
    private int flockTicks;

    public CloudRayEntity(EntityType<? extends CloudRayEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 25.0D)
                // 被动生物：不攻击，ATTACK_DAMAGE 只留 0 以免误配目标选择器
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.4D)
                .add(Attributes.FLYING_SPEED, 0.4D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.SAFE_FALL_DISTANCE, 999.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
        builder.define(DATA_GLIDING, false);
    }

    @Override
    protected void registerGoals() {
        // 位移完全由本类自己算：地面寻路对“飞在云层上方”的生物只会一直报 no route。
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / glide / startle / hurt / death 抢的是同一批骨骼，拆开会互相覆盖。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<CloudRayEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        int action = this.getAction();
        if (action == ACTION_STARTLE) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_STARTLE);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_HURT) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        boolean moving = this.entityData.get(DATA_GLIDING);
        state.getController().setAnimationSpeed(1.0D).setAnimation(moving ? ANIM_GLIDE : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }

    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    private void setAction(int action, int ticks) {
        if (this.level().isClientSide) {
            return;
        }
        this.entityData.set(DATA_ACTION, (byte) action);
        this.actionTicks = ticks;
    }

    // ================================================================== 每 tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.actionTicks > 0 && --this.actionTicks <= 0) {
            this.entityData.set(DATA_ACTION, (byte) ACTION_NONE);
        }
        if (this.startleCooldown > 0) {
            this.startleCooldown--;
        }
        if (this.isDeadOrDying()) {
            return;
        }
        if (this.startleTicks > 0) {
            this.startleTicks--;
        }
        this.tickFlight();
        this.entityData.set(DATA_GLIDING,
                this.getDeltaMovement().horizontalDistanceSqr() > 0.012D || this.startleTicks > 0);
        this.tickStartleTrigger();
    }

    /** 自定义飞行：巡游 / 悬停 / 惊飞 / 群飞 / 高度维持，全部自己算速度。 */
    private void tickFlight() {
        Vec3 pos = this.position();
        Vec3 steering = Vec3.ZERO;
        boolean startled = this.startleTicks > 0;
        boolean raining = AcidMonsoonManager.isAcidRaining(this.level());

        if (startled) {
            Vec3 aim = this.fleeTarget != null ? this.fleeTarget : pos.add(0.0D, 4.0D, 0.0D);
            // 别让逃跑目标扎进云岛：把目标高度抬到地表之上
            double safeY = this.surfaceBelow(aim.x, aim.z) + 6.0D;
            if (aim.y < safeY) {
                aim = new Vec3(aim.x, safeY, aim.z);
            }
            Vec3 flat = new Vec3(aim.x - pos.x, 0.0D, aim.z - pos.z);
            if (flat.lengthSqr() > 1.0E-4D) {
                steering = steering.add(flat.normalize().scale(STARTLE_STEER));
            }
            steering = steering.add(0.0D, Mth.clamp((aim.y - pos.y) * 0.06D, -0.06D, 0.06D), 0.0D);
            if (pos.distanceToSqr(aim) < 16.0D || this.startleTicks <= 1) {
                this.startleTicks = 0;
                this.fleeTarget = null;
                this.cruiseTarget = null;
            }
        } else {
            if (this.hoverTicks > 0) {
                this.hoverTicks--;
            } else {
                if (this.cruiseTarget == null || this.cruiseTicks-- <= 0) {
                    this.pickCruiseTarget();
                } else if (pos.distanceToSqr(this.cruiseTarget) < 16.0D) {
                    // 到点：原地悬停 3–8 秒，再取下一个巡游点
                    this.hoverTicks = HOVER_MIN + this.random.nextInt(HOVER_MAX - HOVER_MIN);
                    this.cruiseTarget = null;
                }
                Vec3 aim = this.cruiseTarget;
                if (aim != null) {
                    Vec3 flat = new Vec3(aim.x - pos.x, 0.0D, aim.z - pos.z);
                    double dist = flat.length();
                    if (dist > 2.0D) {
                        steering = steering.add(flat.normalize().scale(CRUISE_STEER));
                    }
                }
            }

            // 高度：贴地会撞山，飞太高会进虚空；按地表 + 正弦起伏维持
            double surface = this.surfaceBelow();
            double altitude = raining ? ALTITUDE_RAIN : ALTITUDE_NORMAL;
            double targetY = Math.max(surface + altitude, MIN_ALTITUDE)
                    + Math.sin((this.tickCount + this.getId() * 17) * 0.03D) * 0.9D;
            steering = steering.add(0.0D, Mth.clamp((targetY - pos.y) * 0.035D, -0.035D, 0.035D), 0.0D);
        }

        // 群飞：轻量分离 + 方向对齐，别把同类叠成一坨
        if (++this.flockTicks >= FLOCK_INTERVAL) {
            this.flockTicks = 0;
            this.flockSteer = this.computeFlockSteer();
        }
        steering = steering.add(this.flockSteer);

        Vec3 movement = this.getDeltaMovement().scale(0.90D).add(steering);
        double maxSpeed = startled ? MAX_STARTLE : MAX_CRUISE;
        Vec3 flatMove = new Vec3(movement.x, 0.0D, movement.z);
        if (flatMove.length() > maxSpeed) {
            flatMove = flatMove.normalize().scale(maxSpeed);
            movement = new Vec3(flatMove.x, Mth.clamp(movement.y, -0.2D, 0.2D), flatMove.z);
        }
        // 垂直速度单独限幅：爬升/下压最多 0.14 格/tick，避免“电梯”式上升
        movement = new Vec3(movement.x, Mth.clamp(movement.y, -0.14D, 0.14D), movement.z);
        this.setDeltaMovement(movement);

        if (movement.horizontalDistanceSqr() > 1.0E-4D) {
            this.faceTowards(pos.add(movement.x * 24.0D, 0.0D, movement.z * 24.0D));
        }
    }

    /** 惊飞触发：贴脸的玩家或受击来源。冷却中不重复触发。 */
    private void tickStartleTrigger() {
        if (this.startleTicks > 0 || this.startleCooldown > 0) {
            return;
        }
        Player player = this.level().getNearestPlayer(this, 4.0D);
        if (player != null && !player.isCreative() && !player.isSpectator()
                && this.hasLineOfSight(player)) {
            this.startleFrom(player);
        }
    }

    /** 向远离 {@code threat} 的方向急飞，并播放 {@code startle}。 */
    public void startleFrom(@Nullable Entity threat) {
        if (this.level().isClientSide || this.startleCooldown > 0) {
            return;
        }
        Vec3 away;
        if (threat != null) {
            away = this.position().subtract(threat.position());
            away = new Vec3(away.x, 0.0D, away.z);
        } else {
            away = Vec3.ZERO;
        }
        if (away.lengthSqr() < 1.0E-4D) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            away = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        }
        away = away.normalize();
        double distance = 26.0D + this.random.nextDouble() * 8.0D;
        this.fleeTarget = this.position().add(away.x * distance,
                6.0D + this.random.nextDouble() * 5.0D, away.z * distance);
        this.startleTicks = STARTLE_TICKS;
        this.startleCooldown = STARTLE_COOLDOWN;
        this.setAction(ACTION_STARTLE, 20);
        this.playSound(SoundEvents.PHANTOM_FLAP, 1.0F, 1.15F);
    }

    /** 在出生点周围取一个新的巡游点；酸雨季压低 4 格。 */
    private void pickCruiseTarget() {
        Vec3 pos = this.position();
        if (this.home == null || this.home.distanceToSqr(pos) > 64.0D * 64.0D) {
            this.home = pos;
        }
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 8.0D + this.random.nextDouble() * (WANDER_RADIUS - 8.0D);
        double x = this.home.x + Math.cos(angle) * radius;
        double z = this.home.z + Math.sin(angle) * radius;
        double surface = this.surfaceBelow(x, z);
        double altitude = AcidMonsoonManager.isAcidRaining(this.level()) ? ALTITUDE_RAIN : ALTITUDE_NORMAL;
        double y = Math.max(surface + altitude, MIN_ALTITUDE)
                + this.random.nextDouble() * 5.0D - 1.5D;
        this.cruiseTarget = new Vec3(x, y, z);
        this.cruiseTicks = CRUISE_MIN + this.random.nextInt(CRUISE_MAX - CRUISE_MIN);
        this.hoverTicks = 0;
    }

    /** 同类分离 + 方向对齐。 */
    private Vec3 computeFlockSteer() {
        List<CloudRayEntity> neighbours = this.level().getEntitiesOfClass(CloudRayEntity.class,
                this.getBoundingBox().inflate(12.0D), e -> e != this && e.isAlive());
        Vec3 separation = Vec3.ZERO;
        Vec3 alignment = Vec3.ZERO;
        int count = 0;
        for (CloudRayEntity other : neighbours) {
            Vec3 delta = this.position().subtract(other.position());
            double dist = delta.length();
            if (dist > 1.0E-3D && dist < 3.2D) {
                separation = separation.add(delta.normalize().scale((3.2D - dist) / 3.2D));
            }
            alignment = alignment.add(other.getDeltaMovement());
            if (++count >= 4) {
                break;
            }
        }
        if (count == 0) {
            return Vec3.ZERO;
        }
        return separation.scale(0.012D).add(alignment.scale(0.12D / count));
    }

    /** 把身体与头一起转向某个点（模型面向 -Z，所以 yaw 要 -90；每 tick 最多转 6°）。 */
    private void faceTowards(Vec3 point) {
        double dx = point.x - this.getX();
        double dz = point.z - this.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return;
        }
        float target = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float delta = Mth.wrapDegrees(target - this.getYRot());
        float yaw = this.getYRot() + Mth.clamp(delta, -6.0F, 6.0F);
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYHeadRot(yaw);
        this.yHeadRotO = yaw;
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
    }

    /** 脚下地表高度（含云岛/酸液面）；脚下方 12 格内没有东西时退回自身下方 8 格。 */
    private double surfaceBelow() {
        return this.surfaceBelow(this.getX(), this.getZ());
    }

    private double surfaceBelow(double x, double z) {
        int top = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(x), Mth.floor(z));
        return Math.max(top, this.getY() - 8.0D);
    }

    // ================================================================== 受击 / 死亡 / 掉落

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setAction(ACTION_HURT, 10);
            this.startleFrom(source.getEntity());
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel server) {
            // 死亡演出：翻滚下坠 + 一团云屑
            server.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.35D, this.getZ(),
                    22, 0.75D, 0.35D, 0.75D, 0.04D);
            server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.4D, this.getZ(),
                    8, 0.45D, 0.25D, 0.45D, 0.02D);
        }
        super.die(source);
    }

    /** 由涅斐勒召唤出来的个体不掉落（WP-6.3）。 */
    @Override
    protected boolean shouldDropLoot() {
        return !this.getTags().contains(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.SUMMON_TAG);
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return LOOT;
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件：金星维度 + 开阔高空 + 位于地形之上。
     *
     * <p>刷怪蛋 / 指令 / Boss 召唤一律放行，否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<CloudRayEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        if (pos.getY() < 50 || pos.getY() > 220) {
            return false;
        }
        // 悬浮生物：自身与上方两格必须都是空气
        if (!level.getBlockState(pos).isAir()
                || !level.getBlockState(pos.above()).isAir()
                || !level.getBlockState(pos.above(2)).isAir()) {
            return false;
        }
        // 原版 NaturalSpawner 的自然生成点最高只到“地表 + 1 格”（见 getRandomPosWithin），
        // 所以这里不能要求“地表 + 4”；只排除地下/洞穴，刷出后由本类的高度维持在 1 秒内爬升到 +9。
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        if (pos.getY() < surface - 1) {
            return false;
        }
        // 只在开阔空域：能看见天空，且不贴着方块缝隙
        if (!level.canSeeSky(pos)) {
            return false;
        }
        return level.getMaxLocalRawBrightness(pos) > 6;
    }

    @Override
    @Nullable
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level,
                                                                   net.minecraft.world.DifficultyInstance difficulty,
                                                                   MobSpawnType spawnType,
                                                                   @Nullable net.minecraft.world.entity.SpawnGroupData spawnGroupData) {
        this.home = this.position();
        this.hoverTicks = 40 + this.random.nextInt(80);
        return super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
    }

    // ================================================================== 其他

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.home != null) {
            tag.putDouble("HomeX", this.home.x);
            tag.putDouble("HomeY", this.home.y);
            tag.putDouble("HomeZ", this.home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomeX")) {
            this.home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
        }
    }

    /** 翼展 2.33 格，远超 2.0 格判定箱；剔除盒必须外扩，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(1.2D, 0.4D, 1.2D);
    }

    /** 悬浮生物被玩家推着走会很怪。 */
    @Override
    public boolean isPushable() {
        return false;
    }

    /** 活着时无重力；死亡后交还重力，让尸体翻滚下坠。 */
    @Override
    public boolean isNoGravity() {
        return !this.isDeadOrDying();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }
}
