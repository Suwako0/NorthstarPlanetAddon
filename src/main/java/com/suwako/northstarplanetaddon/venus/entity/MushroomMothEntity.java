package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.registry.ModTags;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;

/**
 * 菌伞蛾 · {@code mushroom_moth}（金星 · 菌类森林）。
 *
 * <p>一只顶着菌伞的小型夜行飞蛾：被动、无攻击、8 点血、只掉磷粉。它是菌类森林的"生态底板"——
 * 夜里在菌伞之间飞来飞去撒孢子，天亮就找一顶暴露在空气里的菌伞落在上面合翅休息。</p>
 *
 * <h2>客户端表现</h2>
 * <ul>
 *   <li>模型 {@code geo/entity/mushroom_moth.geo.json}：22 骨 / 104 立方体 / 256×256 贴图
 *       （伞盖 4 层切角八边形 + 伞褶盘 + 5 节腹部 + 四片带眼斑的翅 + 羽状触角 + 6 足）；</li>
 *   <li>动画 {@code animations/entity/mushroom_moth.animation.json}：
 *       {@code idle}（3.0 s 悬停：慢扇翅 ±32°、身体起伏、腹节与触角飘动）、
 *       {@code fly}（0.8 s 赶路：翅 ±60° 快扇、身体前倾 10°、足收拢）、
 *       {@code perch}（2.4 s 停憩：翅折到体侧、菌伞压低盖住头）、
 *       {@code hurt}（0.4 s 受击弹一下）。</li>
 * </ul>
 *
 * <h2>行为逻辑</h2>
 * <ul>
 *   <li><b>夜行日憩</b>：白天（{@code dayTime % 24000 < 12000}）会飞向 9 格内最近的、顶面朝天的
 *       菌类方块（{@code #northstar_planet_addon:fungus}）并落在上面播 {@code perch}；
 *       入夜或被打下伞后重新起飞；</li>
 *   <li><b>悬停巡游</b>：以出生点为家，在 8–14 格半径内取点，途中悬停 1–3 秒再走；
 *       位移由本类自己算（不吃原版寻路），每 tick 最多转 6°，不会像电梯一样直上直下；</li>
 *   <li><b>避人</b>：非停憩状态下玩家贴到 2.5 格内就往反方向飞 8–12 格（冷却 3 秒）；</li>
 *   <li><b>孢子光点</b>：飞行时每 25–40 tick 从腹末抖出 2–4 颗磷粉青光点（纯表现，不造成任何效果）；</li>
 *   <li><b>掉落</b>：磷粉 1–2（{@link ModItems#PHOSPHOR_DUST}），经验 1–3。</li>
 * </ul>
 *
 * <h2>生成条件（{@link #checkSpawnRules}）</h2>
 * <ul>
 *   <li>只在金星维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y 40–200，自身与上方两格是空气，且不低于地表（避免刷在地底洞穴里）；</li>
 *   <li><b>黑暗</b>：局部亮度 ≤ 7 —— 也就是夜行生物，白天不出门；</li>
 *   <li><b>菌类 12 格内</b>：附近要有一顶菌伞（否则菌伞蛾没有理由出现在这里）；</li>
 *   <li>刷怪蛋 / 指令 / 结构生成等非 {@link MobSpawnType#NATURAL} 来源一律放行。</li>
 * </ul>
 */
public class MushroomMothEntity extends Mob implements GeoEntity {

    // ------------------------------------------------------------------ 状态
    /** 悬停（原地慢扇翅）。 */
    public static final byte STATE_HOVER = 0;
    /** 赶路（飞向 {@code target}）。 */
    public static final byte STATE_FLY = 1;
    /** 停憩（落在菌伞上，翅折起）。 */
    public static final byte STATE_PERCH = 2;
    /** 受击（短暂）。 */
    public static final byte STATE_HURT = 3;

    /** hurt 动画 0.4 s = 8 tick。 */
    private static final int HURT_TICKS = 8;

    /** 家半径。 */
    private static final double HOME_RADIUS = 14.0D;
    /** 巡游点到达判定。 */
    private static final double ARRIVE_SQR = 2.25D;
    /** 停憩点到达判定。 */
    private static final double PERCH_ARRIVE_SQR = 0.36D;

    /** 水平最大速度（格/tick，稳态约 0.20）。 */
    private static final double MAX_SPEED = 0.26D;
    /** 转向加速度。 */
    private static final double STEER = 0.055D;

    /** 玩家靠得太近就换点的距离。 */
    private static final double FLEE_RANGE = 2.5D;
    /** 避人冷却。 */
    private static final int FLEE_COOLDOWN = 60;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation ANIM_PERCH = RawAnimation.begin().thenLoop("perch");
    private static final RawAnimation ANIM_HURT =
            RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);

    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(MushroomMothEntity.class, EntityDataSerializers.BYTE);
    /** 是否正在推进（写进同步位：直驱位移不会写 deltaMovement，客户端读不到）。 */
    private static final EntityDataAccessor<Boolean> DATA_MOVING =
            SynchedEntityData.defineId(MushroomMothEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 家（出生点）。 */
    @Nullable
    private Vec3 home;
    /** 当前飞行目标。 */
    @Nullable
    private Vec3 target;
    /** 停憩点（菌伞顶面中心）。 */
    @Nullable
    private Vec3 perchSpot;

    private int stateTicks;
    private int hoverTicks;
    private int fleeCooldown;
    private int sporeTicks;

    public MushroomMothEntity(EntityType<? extends MushroomMothEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 2;
        this.sporeTicks = 20 + level.random.nextInt(20);
        // 常规怪不设 setPersistenceRequired：否则它们永不自然消失，世界里的实体只增不减。
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 8.0D)
                // 被动生物：ATTACK_DAMAGE 留 0，避免误配目标选择器把它变成敌人
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FLYING_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.SAFE_FALL_DISTANCE, 999.0D);
    }

    // ================================================================== 动画

    @Override
    protected void registerGoals() {
        // 位移全部由本类自己算（见 tickFlight）：原版寻路对悬停生物只会一直报 no route。
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_HOVER);
        builder.define(DATA_MOVING, false);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / fly / perch / hurt 抢的是同一批骨骼（body + 四翅 + 腹节），
        // 拆成两个控制器会互相覆盖，实测表现是「只有翅尖动一下、身体完全不动」。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<MushroomMothEntity> state) {
        byte mode = this.getState();
        switch (mode) {
            case STATE_HURT -> {
                state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
                return PlayState.CONTINUE;
            }
            case STATE_PERCH -> {
                state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_PERCH);
                return PlayState.CONTINUE;
            }
            default -> {
                // 赶路时扇翅快一点，悬停时慢一点（同一段动画，只改播放速度）
                double speed = this.entityData.get(DATA_MOVING) ? 1.35D : 1.0D;
                state.getController().setAnimationSpeed(speed)
                        .setAnimation(mode == STATE_FLY ? ANIM_FLY : ANIM_IDLE);
                return PlayState.CONTINUE;
            }
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }

    public byte getState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setState(byte next, int ticks) {
        if (this.level().isClientSide) {
            return;
        }
        this.entityData.set(DATA_STATE, next);
        this.stateTicks = ticks;
    }

    // ================================================================== 每 tick

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.stateTicks > 0 && --this.stateTicks == 0) {
            this.entityData.set(DATA_STATE, STATE_HOVER);
        }
        if (this.fleeCooldown > 0) {
            this.fleeCooldown--;
        }
        if (this.isDeadOrDying()) {
            return;
        }
        this.tickBehaviour(serverLevel);
    }

    private void tickBehaviour(ServerLevel level) {
        // 受击硬直：只跑位移，绝不写 DATA_STATE —— 否则 hurt 动画会被下一帧的 idle/fly 顶掉
        if (this.getState() == STATE_HURT) {
            this.tickFlight(false);
            this.tickSpores(level);
            return;
        }

        // ---- 作息：白天找菌伞停憩，入夜重新起飞
        boolean dayTime = this.level().getDayTime() % 24000L < 12000L;
        if (dayTime) {
            if (this.perchSpot == null) {
                this.perchSpot = this.findPerch(level);
                if (this.perchSpot != null) {
                    this.target = this.perchSpot;
                    this.hoverTicks = 0;
                }
            }
        } else if (this.perchSpot != null) {
            this.perchSpot = null;
            this.target = null;
            if (this.getState() == STATE_PERCH) {
                this.entityData.set(DATA_STATE, STATE_HOVER);
            }
        }

        // ---- 到点就落：落到菌伞顶面后切 perch
        if (this.perchSpot != null && this.position().distanceToSqr(this.perchSpot) < PERCH_ARRIVE_SQR) {
            this.entityData.set(DATA_STATE, STATE_PERCH);
            this.target = null;
        }

        if (this.getState() == STATE_PERCH) {
            this.tickPerch();
        } else {
            this.tickFlight(true);
        }
        this.tickSpores(level);
    }

    /** 孢子光点：飞行时从腹末抖出几粒磷粉青光点，纯表现。 */
    private void tickSpores(ServerLevel level) {
        if (--this.sporeTicks > 0) {
            return;
        }
        this.sporeTicks = 25 + this.random.nextInt(16);
        if (this.getState() == STATE_PERCH && this.random.nextInt(4) != 0) {
            return;   // 停憩时撒得稀一点
        }
        this.puffSpores(level);
    }

    /** 停憩：定住位置，只做很轻的高度微调，避免和菌伞表面互相穿插。 */
    private void tickPerch() {
        this.setDeltaMovement(this.getDeltaMovement().scale(0.4D));
        if (this.perchSpot != null) {
            double dy = this.perchSpot.y - this.getY();
            this.setDeltaMovement(0.0D, Mth.clamp(dy * 0.2D, -0.03D, 0.03D), 0.0D);
        }
        this.entityData.set(DATA_MOVING, false);
    }

    /** 自主飞行：巡游点 / 悬停 / 避人 / 高度维持，全部自己算速度。 */
    private void tickFlight(boolean writeState) {
        Vec3 pos = this.position();
        if (this.home == null) {
            this.home = pos;
        }

        // ---- 避人：贴脸就换方向，避免被玩家一路推着走
        this.tickFlee(4.0D);

        // ---- 取点
        if (this.target == null || pos.distanceToSqr(this.target) < ARRIVE_SQR) {
            if (this.hoverTicks > 0) {
                this.hoverTicks--;
                this.target = null;
                this.setState(STATE_HOVER, 0);
            } else {
                this.pickTarget();
            }
        }

        Vec3 steering = Vec3.ZERO;
        if (this.target != null) {
            Vec3 flat = new Vec3(this.target.x - pos.x, 0.0D, this.target.z - pos.z);
            double dist = flat.length();
            if (dist > 0.35D) {
                steering = steering.add(flat.normalize().scale(STEER));
            }
            double dy = this.target.y - pos.y;
            steering = steering.add(0.0D, Mth.clamp(dy * 0.09D, -0.07D, 0.07D), 0.0D);
            if (writeState) {
                this.entityData.set(DATA_STATE, STATE_FLY);
            }
        } else {
            // 悬停：正弦起伏，身体不飘走
            double bob = Math.sin((this.tickCount + this.getId() * 13) * 0.06D) * 0.012D;
            steering = steering.add(0.0D, bob, 0.0D);
            if (writeState) {
                this.entityData.set(DATA_STATE, STATE_HOVER);
            }
        }

        // ---- 不要飞进地面/方块里：前方有碰撞就把目标抬高
        if (this.horizontalCollision) {
            this.hoverTicks = 0;
            this.target = null;
            steering = steering.add(0.0D, 0.06D, 0.0D);
        }

        Vec3 movement = this.getDeltaMovement().scale(0.88D).add(steering);
        Vec3 flatMove = new Vec3(movement.x, 0.0D, movement.z);
        if (flatMove.length() > MAX_SPEED) {
            flatMove = flatMove.normalize().scale(MAX_SPEED);
            movement = new Vec3(flatMove.x, movement.y, flatMove.z);
        }
        movement = new Vec3(movement.x, Mth.clamp(movement.y, -0.12D, 0.12D), movement.z);
        this.setDeltaMovement(movement);

        boolean moving = movement.horizontalDistanceSqr() > 0.004D;
        this.entityData.set(DATA_MOVING, moving);
        if (moving) {
            this.faceTowards(pos.add(movement.x * 24.0D, 0.0D, movement.z * 24.0D));
        }
        this.keepAboveGround();
    }

    /** 玩家贴近时朝反方向换一个远点；冷却中不重复。 */
    private void tickFlee(double range) {
        if (this.fleeCooldown > 0 || this.perchSpot != null) {
            return;
        }
        Player player = this.level().getNearestPlayer(this, range);
        if (player == null || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        Vec3 away = this.position().subtract(player.position());
        away = new Vec3(away.x, 0.0D, away.z);
        if (away.lengthSqr() < 1.0E-4D) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            away = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        }
        away = away.normalize();
        double distance = 8.0D + this.random.nextDouble() * 4.0D;
        this.target = this.position().add(away.x * distance,
                1.5D + this.random.nextDouble() * 2.5D, away.z * distance);
        this.hoverTicks = 0;
        this.fleeCooldown = FLEE_COOLDOWN;
    }

    /** 在家半径内取一个新的巡游点（贴地 1–4 格、或某一顶菌伞附近）。 */
    private void pickTarget() {
        Vec3 pos = this.position();
        if (this.home == null || this.home.distanceToSqr(pos) > 32.0D * 32.0D) {
            this.home = pos;
        }
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 5.0D + this.random.nextDouble() * (HOME_RADIUS - 5.0D);
        double x = this.home.x + Math.cos(angle) * radius;
        double z = this.home.z + Math.sin(angle) * radius;
        int surface = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(x), Mth.floor(z));
        double y = Math.max(surface + 1.0D, this.home.y)
                + this.random.nextDouble() * 3.0D - 1.0D;
        this.target = new Vec3(x, y, z);
        // 30% 概率走到点后悬停 1–3 秒，读起来像「绕着菌伞打转」
        this.hoverTicks = this.random.nextInt(10) < 3 ? 20 + this.random.nextInt(40) : 0;
    }

    /** 别沉到地表以下（洞穴/悬崖）：低于地表 1 格就往上抬。 */
    private void keepAboveGround() {
        int surface = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(this.getX()), Mth.floor(this.getZ()));
        if (this.getY() < surface + 0.5D) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0D, 0.045D, 0.0D));
            if (this.getY() < surface - 6.0D) {
                // 掉进深坑：直接抬回地表上方，避免卡死
                this.moveTo(this.getX(), surface + 2.0D, this.getZ(), this.getYRot(), this.getXRot());
            }
        }
    }

    /** 腹末抖孢子：几粒青绿光点，纯表现。 */
    private void puffSpores(ServerLevel level) {
        Vec3 back = this.position()
                .add(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(-0.32D))
                .add(0.0D, 0.28D, 0.0D);
        level.sendParticles(
                TechParticleOptions.spark(0xBFEF55, 0x4E8C12, 0.16F, 0.55F, 14, 0.012F),
                back.x, back.y, back.z, 2 + this.random.nextInt(3),
                0.12D, 0.10D, 0.12D, 0.012D);
    }

    /** 把身体和头一起转向某点（模型面向 -Z，所以 yaw 要 -90；每 tick 最多 6°）。 */
    private void faceTowards(Vec3 point) {
        double dx = point.x - this.getX();
        double dz = point.z - this.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return;
        }
        float wanted = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float delta = Mth.wrapDegrees(wanted - this.getYRot());
        float yaw = this.getYRot() + Mth.clamp(delta, -6.0F, 6.0F);
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYHeadRot(yaw);
        this.yHeadRotO = yaw;
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
    }

    /**
     * 找一顶可以落的菌伞：9×7×9 内随机采样，要求顶面朝天（上面两格是空气）。
     *
     * @return 落点（菌伞顶面中心上方 0.2 格）或 {@code null}
     */
    @Nullable
    private Vec3 findPerch(ServerLevel level) {
        BlockPos origin = this.blockPosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int attempt = 0; attempt < 48; attempt++) {
            BlockPos probe = origin.offset(this.random.nextInt(19) - 9,
                    this.random.nextInt(7) - 3,
                    this.random.nextInt(19) - 9);
            if (!level.getBlockState(probe).is(ModTags.Blocks.FUNGUS)) {
                continue;
            }
            BlockPos above = probe.above();
            if (!level.getBlockState(above).isAir() || !level.getBlockState(above.above()).isAir()) {
                continue;
            }
            double dist = probe.distSqr(origin);
            if (dist < bestDist) {
                bestDist = dist;
                best = above;
            }
        }
        if (best == null) {
            return null;
        }
        return new Vec3(best.getX() + 0.5D, best.getY() + 0.2D, best.getZ() + 0.5D);
    }

    // ================================================================== 受击 / 死亡 / 掉落

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setState(STATE_HURT, HURT_TICKS);
            // 被打下伞：先逃，别继续停在原地挨打
            this.perchSpot = null;
            this.target = null;
            this.hoverTicks = 0;
            this.fleeCooldown = 0;
            this.tickFlee(8.0D);
        }
        return hurt;
    }

    @Override
    public boolean isPickable() {
        return super.isPickable();
    }

    /** 翅膀比判定箱宽：准星余量让玩家能点到翅与伞盖。 */
    @Override
    public float getPickRadius() {
        return 0.35F;
    }

    /** 翅展约 1.13 格、判定箱只有 0.7：剔除盒必须外扩，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.45D, 0.2D, 0.45D);
    }

    /** 悬浮生物被玩家推着走会很怪。 */
    @Override
    public boolean isPushable() {
        return false;
    }

    /** 活着时无重力；死亡后交还重力，让尸体落下去。 */
    @Override
    public boolean isNoGravity() {
        return !this.isDeadOrDying();
    }

    /** 永远不还手：菌伞蛾是纯观赏 + 素材生物。 */
    @Override
    public boolean canAttackType(EntityType<?> type) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BEE_LOOP;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.45F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEE_DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        this.spawnAtLocation(new ItemStack(ModItems.PHOSPHOR_DUST.get(), 1 + this.random.nextInt(2)));
    }

    @Override
    protected int getBaseExperienceReward() {
        return 1 + this.random.nextInt(3);
    }

    // ================================================================== 存档

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.home != null) {
            tag.putDouble("HomeX", this.home.x);
            tag.putDouble("HomeY", this.home.y);
            tag.putDouble("HomeZ", this.home.z);
        }
        if (this.perchSpot != null) {
            tag.putDouble("PerchX", this.perchSpot.x);
            tag.putDouble("PerchY", this.perchSpot.y);
            tag.putDouble("PerchZ", this.perchSpot.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomeX")) {
            this.home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
        }
        if (tag.contains("PerchX")) {
            this.perchSpot = new Vec3(tag.getDouble("PerchX"), tag.getDouble("PerchY"),
                    tag.getDouble("PerchZ"));
        }
    }

    // ================================================================== 生成

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        this.home = this.position();
        this.hoverTicks = 20 + this.random.nextInt(40);
        return super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
    }

    /**
     * 自然生成条件：金星维度 + 夜里 + 菌伞附近的开阔空域。
     *
     * <p>刷怪蛋 / 指令 / 结构一律放行，否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<MushroomMothEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        if (pos.getY() < 40 || pos.getY() > 200) {
            return false;
        }
        // 悬浮生物：自身与上方两格必须都是空气
        if (!level.getBlockState(pos).isAir()
                || !level.getBlockState(pos.above()).isAir()
                || !level.getBlockState(pos.above(2)).isAir()) {
            return false;
        }
        // 原版自然生成点最高只到「地表 + 1 格」（NaturalSpawner#getRandomPosWithin），
        // 这里只排除地下/洞穴，刷出后由本类自己维持在贴地 1–4 格。
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        if (pos.getY() < surface - 1) {
            return false;
        }
        // 夜行：白天（局部亮度 > 7）不刷
        if (level.getMaxLocalRawBrightness(pos) > 7) {
            return false;
        }
        // 菌伞附近才有理由出现：12 格内采样 24 个点找菌类方块
        return hasFungusNearby(level, pos, random);
    }

    /** 在 12 格球内随机采样 24 次，找 {@code #northstar_planet_addon:fungus}。 */
    private static boolean hasFungusNearby(ServerLevelAccessor level, BlockPos pos, RandomSource random) {
        for (int i = 0; i < 24; i++) {
            int dx = random.nextInt(25) - 12;
            int dy = random.nextInt(9) - 4;
            int dz = random.nextInt(25) - 12;
            BlockPos probe = pos.offset(dx, dy, dz);
            if (level.getBlockState(probe).is(ModTags.Blocks.FUNGUS)) {
                return true;
            }
        }
        return false;
    }
}
