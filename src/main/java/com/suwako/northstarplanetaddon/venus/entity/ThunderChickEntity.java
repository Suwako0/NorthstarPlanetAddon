package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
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
import java.util.Comparator;
import java.util.List;

/**
 * 雷羽雏鸟 · {@code thunder_chick}（金星 · 云海群岛 / 金属霜原高地）。
 *
 * <p>一只圆胖的群居飞行幼鸟：16 点血、无甲，靠「连锁电击」吃饭——每 3 秒对范围内最近的
 * 最多 3 个玩家里放一次电弧，每个吃 7 点闪电伤害 + 2 秒缓慢。设计数值见
 * {@code docs/北极星行星附属-小怪图鉴.md} §5.6。</p>
 *
 * <h2>为什么不再继承 {@code Bat}</h2>
 * <p>旧版直接 {@code extends Bat} 复用原版蝙蝠渲染器，代价是三件事一起烂掉：</p>
 * <ul>
 *   <li>蝙蝠的 AI 全部建立在原版寻路 + 倒挂作息上，本类为了让它白天也活动，
 *       只能把 {@code isResting()/setResting()} 打成空实现——一半的蝙蝠行为是死的；</li>
 *   <li>蝙蝠是 0.5 格宽的贴地小盒，飞行完全由 {@code Bat#customServerAiStep} 里的
 *       随机漫步决定，**不能**做「巡游 / 追赶 / 贴地维持 / 群居」这种可控飞行；</li>
 *   <li>模型与贴图借用原版蝙蝠，外观与「带三根长雷羽的圆胖小鸟」毫无关系。</li>
 * </ul>
 * <p>现在改为 {@link Mob} + {@link GeoEntity}，完全照 {@link MushroomMothEntity} 的范式：
 * 位移自己算（不吃原版寻路，见 {@link #tickFlight}），动画走单控制器，
 * 状态位由 {@code SynchedEntityData} 同步给客户端。</p>
 *
 * <h2>客户端表现</h2>
 * <ul>
 *   <li>模型 {@code geo/entity/thunder_chick.geo.json}、贴图 {@code textures/entity/thunder_chick.png}；</li>
 *   <li>动画 {@code animations/entity/thunder_chick.animation.json}，四段短名：
 *       {@code idle}（悬停扇翅）、{@code fly}（赶路快扇）、{@code zap}（振翅 + 头前倾，PLAY_ONCE）、
 *       {@code hurt}（0.4 s 受击）。</li>
 * </ul>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>巡游</b>：以出生点为家，在 6–12 格半径内取点飞过去；到点在原地悬停 1–3 秒再走；</li>
 *   <li><b>群居</b>：每 8 tick 取 10 格内最多 6 只同类做「分离 + 轻度聚拢」，
 *       所以 2–4 只（群系表权重）会自然编成一小群，而不是各飞各的；</li>
 *   <li><b>敌对但不死追</b>：玩家进入 {@link #AGGRO_RANGE}（8 格）且视线通畅就靠近并放电；
 *       拉开到 {@link #LEASH_RANGE}（16 格）以上立刻脱战回家巡游；</li>
 *   <li><b>残血回避</b>：血量低于 1/3 后不再追人，改为朝反方向拉开距离并抬升——
 *       16 血无甲的群居小鸟被一口气清场就不好玩了；</li>
 *   <li><b>连锁电击</b>：见 {@link #attemptZap}，每 60 tick 一次、最多 3 个目标；
 *       <b>没有目标就不放</b>（旧版是无差别电空气，既费性能也误导玩家以为周围有人）；</li>
 *   <li><b>掉落</b>：雷羽 1–3（{@link ModItems#THUNDER_FEATHER}），另 30% 再 +1。</li>
 * </ul>
 *
 * <h2>生成条件（{@link #checkSpawnRules}）</h2>
 * <ul>
 *   <li>只在金星维度（{@link AcidMonsoonManager#isVenusDimension}）；</li>
 *   <li>y 40–200，自身与上方两格是空气；</li>
 *   <li>不低于地表（{@code MOTION_BLOCKING_NO_LEAVES} 高度图），排除地底洞穴；</li>
 *   <li><b>能看到天空</b>——它是雷暴带的鸟，不会在岩层下刷；</li>
 *   <li>刷怪蛋 / 指令 / 结构等非 {@link MobSpawnType#NATURAL} 来源一律放行。</li>
 * </ul>
 * <p>群系侧的权重已经存在，<b>不要动</b>：{@code cloud_archipelago.json} 与
 * {@code metal_frost_highlands.json} 的 {@code spawners.ambient} 桶各有
 * {@code thunder_chick} 12 权重 / 2–4 只。这也是本类保持
 * {@link net.minecraft.world.entity.MobCategory#AMBIENT} 的原因——换成别的分类，
 * 群系表那一桶就再也命中不了。</p>
 */
public class ThunderChickEntity extends Mob implements GeoEntity {

    // ------------------------------------------------------------------ 状态位
    /** 悬停（原地慢扇翅）。 */
    public static final byte STATE_HOVER = 0;
    /** 赶路（巡游 / 追人 / 逃跑）。 */
    public static final byte STATE_FLY = 1;
    /** 放电（zap，PLAY_ONCE）。 */
    public static final byte STATE_ZAP = 2;
    /** 受击（hurt，0.4 s）。 */
    public static final byte STATE_HURT = 3;

    /**
     * zap 动画演出时长：动画文件里 {@code zap} 是 0.9 s = 18 tick（PLAY_ONCE）。
     * 期间不得被 idle / fly 顶掉（见 {@link #tick}）；播完由 stateTicks 归零回到 fly / idle。
     */
    private static final int ZAP_TICKS = 18;
    /** hurt 动画 0.4 s = 8 tick。 */
    private static final int HURT_TICKS = 8;

    // ------------------------------------------------------------------ 电击数值
    /** 放电间隔（3 秒）。 */
    private static final int ZAP_COOLDOWN = 60;
    /** 没有目标时的快速重试间隔：只做一次实体检索，不必等满 60 tick。 */
    private static final int ZAP_IDLE_RETRY = 10;
    /** 单目标伤害（设计值 7.0，闪电伤害类型）。 */
    private static final float ZAP_DAMAGE = 7.0F;
    /** 连锁目标上限。 */
    private static final int CHAIN_TARGETS = 3;
    /** 搜索半径（包围盒膨胀 6 格）。 */
    private static final double ZAP_RADIUS = 6.0D;
    /** 麻痹时长与等级（原版「缓慢」）；等级 1 = 缓慢 II。 */
    private static final int ZAP_SLOW_TICKS = 40;
    private static final int ZAP_SLOW_AMPLIFIER = 1;

    // ------------------------------------------------------------------ 移动参数
    /** 水平最大速度（格/tick）。设计值 0.35 是属性，实际飞行上限按 0.30 限幅。 */
    private static final double MAX_SPEED = 0.30D;
    /** 转向加速度。 */
    private static final double STEER = 0.055D;
    /** 追赶时略微加大转向，才追得上跑动的玩家。 */
    private static final double CHASE_STEER = 0.070D;
    /** 残血逃跑时的转身力度。 */
    private static final double FLEE_STEER = 0.080D;
    /** 家半径。 */
    private static final double HOME_RADIUS = 12.0D;
    /** 巡游点到达判定。 */
    private static final double ARRIVE_SQR = 2.25D;

    // ------------------------------------------------------------------ 敌对半径
    /** 玩家进入这个距离开始靠近。 */
    private static final double AGGRO_RANGE = 8.0D;
    /** 拉开到这个距离脱战回家。 */
    private static final double LEASH_RANGE = 16.0D;
    /** 残血回避的触发比例。 */
    private static final float PANIC_HEALTH_RATIO = 1.0F / 3.0F;

    // ------------------------------------------------------------------ 群居参数
    /** 群居扫描间隔。 */
    private static final int FLOCK_INTERVAL = 8;
    /** 最多参考几只同类（设计 4–6 只一群）。 */
    private static final int FLOCK_SIZE = 6;
    /** 群居扫描半径。 */
    private static final double FLOCK_RADIUS = 10.0D;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation ANIM_ZAP =
            RawAnimation.begin().then("zap", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT =
            RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);

    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(ThunderChickEntity.class, EntityDataSerializers.BYTE);
    /**
     * 是否在推进（写进同步位）。
     *
     * <p>直驱位移是直接写 {@code deltaMovement} 的，客户端读到的速度会被 {@code travel()} 的
     * 阻尼抹掉，动画控制器不能靠它选 idle / fly——必须由服务端算完再同步一个布尔位过来。</p>
     */
    private static final EntityDataAccessor<Boolean> DATA_MOVING =
            SynchedEntityData.defineId(ThunderChickEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 家（出生点）。 */
    @Nullable
    private Vec3 home;
    /** 当前巡游目标。 */
    @Nullable
    private Vec3 cruiseTarget;
    /** 当前的追击目标；超过 {@link #LEASH_RANGE} 或死亡/旁观/创造就清空。 */
    @Nullable
    private Player chaseTarget;
    /** 群居转向分量，每 {@link #FLOCK_INTERVAL} tick 重算一次。 */
    private Vec3 flockSteer = Vec3.ZERO;

    private int stateTicks;
    private int hoverTicks;
    private int zapCooldown;
    private int flockTicks;

    public ThunderChickEntity(EntityType<? extends ThunderChickEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.zapCooldown = ZAP_COOLDOWN;
        // 群居小怪不设 setPersistenceRequired：否则永不自然消失，雷暴带越打越多，
        // 还会永久占住刷怪上限（WP-9 / 9.2.3 的老坑，保留原注释意图）。
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 16.0D)
                .add(Attributes.ATTACK_DAMAGE, (double) ZAP_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.FLYING_SPEED, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                // 悬浮生物落地要免伤：它偶尔会贴到地表，摔死一只 16 血的小鸟很难看。
                .add(Attributes.SAFE_FALL_DISTANCE, 999.0D);
    }

    // ================================================================== 动画

    @Override
    protected void registerGoals() {
        // 位移全部由本类自己算（见 tickFlight）：原版寻路对悬停生物只会一直报 no route。
        // 也不挂 NearestAttackableTargetGoal —— 目标选择统一在 updateChaseTarget 里做，
        // 那里的判据与「8 格开战 / 16 格脱战 / 残血回避」是一套，交给 goal 会两套标准打架。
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
        // 单控制器：idle / fly / zap / hurt 抢的是同一批骨骼（body + 双翅 + 头 + 雷羽），
        // 拆成两个控制器会互相覆盖，实测表现是「只有翅尖动一下、身体完全不动」。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<ThunderChickEntity> state) {
        byte mode = this.getState();
        switch (mode) {
            case STATE_ZAP -> {
                // 放电演出优先：振翅 + 头前倾，放完由 tick() 的 stateTicks 回落
                state.getController().setAnimationSpeed(1.15D).setAnimation(ANIM_ZAP);
                return PlayState.CONTINUE;
            }
            case STATE_HURT -> {
                state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
                return PlayState.CONTINUE;
            }
            default -> {
                // 赶路时扇翅快一点，悬停时慢一点（同一段动画，只改播放速度）
                double speed = Boolean.TRUE.equals(this.entityData.get(DATA_MOVING)) ? 1.4D : 1.0D;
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
        if (this.zapCooldown > 0) {
            this.zapCooldown--;
        }
        if (this.isDeadOrDying()) {
            return;
        }
        // 演出中的硬直：zap / hurt 期间只跑位移，绝不写 DATA_STATE ——
        // 否则动画会被下一帧的 idle / fly 顶掉，表现就是「闪电出来但鸟没动作」。
        byte mode = this.getState();
        if (mode == STATE_ZAP || mode == STATE_HURT) {
            this.tickFlight(false);
            return;
        }
        this.updateChaseTarget(serverLevel);
        this.tickFlight(true);
        this.attemptZap(serverLevel);
    }

    /** 目标选择：8 格开战、16 格脱战、残血不追。 */
    private void updateChaseTarget(ServerLevel level) {
        // 残血：立刻放弃追击，改由 tickFlight 的回避分支接管
        if (this.isPanicking()) {
            this.chaseTarget = null;
            return;
        }
        // 已有目标：只在「还能打」时保留
        if (this.chaseTarget != null) {
            boolean keep = this.chaseTarget.isAlive()
                    && !this.chaseTarget.isCreative()
                    && !this.chaseTarget.isSpectator()
                    && this.distanceToSqr(this.chaseTarget) <= LEASH_RANGE * LEASH_RANGE;
            if (!keep) {
                this.chaseTarget = null;
            }
        }
        if (this.chaseTarget == null) {
            Player nearest = level.getNearestPlayer(this, AGGRO_RANGE);
            if (nearest != null && isHostileTarget(nearest) && this.hasLineOfSight(nearest)) {
                this.chaseTarget = nearest;
            }
        }
    }

    /** 创造 / 旁观 / 死亡都不该被当成目标（也避免它们把这只鸟一路拽走）。 */
    private static boolean isHostileTarget(Player player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /** 血量低于 1/3 就转入回避。 */
    private boolean isPanicking() {
        return this.getHealth() < this.getMaxHealth() * PANIC_HEALTH_RATIO;
    }

    /**
     * 自主飞行：巡游 / 悬停 / 追人 / 残血回避 / 群居 / 贴地维持，全部自己算速度。
     *
     * <p>不吃原版寻路，原因同 {@link MushroomMothEntity}：悬停生物的寻路结果永远是 no route。</p>
     *
     * @param writeState 是否允许改状态位（演出期间传 {@code false}）
     */
    private void tickFlight(boolean writeState) {
        Vec3 pos = this.position();
        if (this.home == null) {
            this.home = pos;
        }
        Vec3 steering = Vec3.ZERO;

        Player fleeFrom = this.isPanicking() ? this.nearestPlayerWithin(LEASH_RANGE) : null;
        if (fleeFrom != null) {
            // ---- 残血回避：朝反方向拉开并抬升，避免被一次性清场
            Vec3 away = pos.subtract(fleeFrom.position());
            away = new Vec3(away.x, 0.0D, away.z);
            if (away.lengthSqr() < 1.0E-4D) {
                double angle = this.random.nextDouble() * Math.PI * 2.0D;
                away = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
            }
            steering = steering.add(away.normalize().scale(FLEE_STEER));
            steering = steering.add(0.0D, Mth.clamp((fleeFrom.getY() + 3.0D - pos.y) * 0.08D, -0.06D, 0.06D), 0.0D);
            if (writeState) {
                this.entityData.set(DATA_STATE, STATE_FLY);
            }
        } else if (this.chaseTarget != null) {
            // ---- 追赶：瞄玩家头顶偏上 1.2 格，读起来像「悬在头上啄」
            Vec3 aim = this.chaseTarget.position().add(0.0D, 1.2D, 0.0D);
            Vec3 flat = new Vec3(aim.x - pos.x, 0.0D, aim.z - pos.z);
            if (flat.length() > 0.6D) {
                steering = steering.add(flat.normalize().scale(CHASE_STEER));
            }
            steering = steering.add(0.0D, Mth.clamp((aim.y - pos.y) * 0.09D, -0.06D, 0.06D), 0.0D);
            if (writeState) {
                this.entityData.set(DATA_STATE, STATE_FLY);
            }
        } else {
            // ---- 巡游 / 悬停
            if (this.cruiseTarget != null && pos.distanceToSqr(this.cruiseTarget) < ARRIVE_SQR) {
                // 到点：悬停 1–3 秒再取下一个点
                this.hoverTicks = 20 + this.random.nextInt(40);
                this.cruiseTarget = null;
            }
            if (this.hoverTicks > 0) {
                this.hoverTicks--;
            } else if (this.cruiseTarget == null) {
                this.pickCruiseTarget();
            }
            if (this.cruiseTarget != null) {
                Vec3 aim = this.cruiseTarget;
                Vec3 flat = new Vec3(aim.x - pos.x, 0.0D, aim.z - pos.z);
                if (flat.length() > 0.35D) {
                    steering = steering.add(flat.normalize().scale(STEER));
                }
                steering = steering.add(0.0D, Mth.clamp((aim.y - pos.y) * 0.09D, -0.07D, 0.07D), 0.0D);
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
        }

        // ---- 群居：分离 + 轻度聚拢，别把一窝小鸟叠成一坨
        if (++this.flockTicks >= FLOCK_INTERVAL) {
            this.flockTicks = 0;
            this.flockSteer = this.computeFlockSteer();
        }
        steering = steering.add(this.flockSteer);

        // ---- 撞墙：换点并抬高，别沿着墙面磨
        if (this.horizontalCollision) {
            this.cruiseTarget = null;
            this.hoverTicks = 0;
            steering = steering.add(0.0D, 0.06D, 0.0D);
        }

        Vec3 movement = this.getDeltaMovement().scale(0.88D).add(steering);
        Vec3 flatMove = new Vec3(movement.x, 0.0D, movement.z);
        if (flatMove.length() > MAX_SPEED) {
            flatMove = flatMove.normalize().scale(MAX_SPEED);
            movement = new Vec3(flatMove.x, movement.y, flatMove.z);
        }
        // 垂直速度单独限幅：爬升 / 下压最多 0.12 格/tick，避免「电梯」式升降
        movement = new Vec3(movement.x, Mth.clamp(movement.y, -0.12D, 0.12D), movement.z);
        this.setDeltaMovement(movement);

        boolean moving = movement.horizontalDistanceSqr() > 0.004D;
        this.entityData.set(DATA_MOVING, moving);
        if (moving) {
            this.faceTowards(pos.add(movement.x * 24.0D, 0.0D, movement.z * 24.0D));
        }
        this.keepAboveGround();
    }

    /** 取范围内最近的、可攻击的玩家；没有就返回 {@code null}。 */
    @Nullable
    private Player nearestPlayerWithin(double range) {
        Player nearest = this.level().getNearestPlayer(this, range);
        return nearest != null && isHostileTarget(nearest) ? nearest : null;
    }

    /** 同类分离 + 轻度聚拢（不超过 {@link #FLOCK_SIZE} 只，够 4–6 只成群即可）。 */
    private Vec3 computeFlockSteer() {
        List<ThunderChickEntity> mates = this.level().getEntitiesOfClass(ThunderChickEntity.class,
                this.getBoundingBox().inflate(FLOCK_RADIUS), mate -> mate != this && mate.isAlive());
        Vec3 separation = Vec3.ZERO;
        Vec3 centroid = Vec3.ZERO;
        int count = 0;
        for (ThunderChickEntity mate : mates) {
            Vec3 delta = this.position().subtract(mate.position());
            double dist = delta.length();
            if (dist > 1.0E-3D && dist < 2.6D) {
                separation = separation.add(delta.normalize().scale((2.6D - dist) / 2.6D));
            }
            centroid = centroid.add(mate.position());
            if (++count >= FLOCK_SIZE) {
                break;
            }
        }
        if (count == 0) {
            return Vec3.ZERO;
        }
        centroid = centroid.scale(1.0D / count);
        Vec3 cohesion = centroid.subtract(this.position());
        Vec3 pull = Vec3.ZERO;
        if (cohesion.length() > 4.0D) {
            pull = new Vec3(cohesion.x, 0.0D, cohesion.z).normalize().scale(0.02D);
        }
        return separation.scale(0.02D).add(pull);
    }

    /** 在家半径内取一个新的巡游点（贴着地表 2–5 格）。 */
    private void pickCruiseTarget() {
        Vec3 pos = this.position();
        if (this.home == null || this.home.distanceToSqr(pos) > 32.0D * 32.0D) {
            // 飞太远了：把家挪过来，免得一直往回赶
            this.home = pos;
        }
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 6.0D + this.random.nextDouble() * (HOME_RADIUS - 6.0D);
        double x = this.home.x + Math.cos(angle) * radius;
        double z = this.home.z + Math.sin(angle) * radius;
        int surface = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(x), Mth.floor(z));
        double y = Math.max(surface + 2.0D, this.home.y) + this.random.nextDouble() * 3.0D;
        this.cruiseTarget = new Vec3(x, y, z);
        this.hoverTicks = 0;
    }

    /** 别沉到地表以下（洞穴 / 悬崖 / 云岛背面）：低于地表 1 格就往上抬。 */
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

    // ================================================================== 连锁电击

    /**
     * 连锁电击：包围盒膨胀 6 格内、活着的非创造/旁观玩家，按距离排序，对最近的最多 3 个
     * 各造成 7.0 点闪电伤害 + 40 tick 缓慢 II，并播 {@code zap} 动画与电火花。
     *
     * <p>伤害类型坚持用 {@code damageSources().lightningBolt()}：云行者套装的「雷击 −50%」
     * 只在雷击来源上生效，改成 {@code mobAttack} 会让套装减伤完全不触发（旧版踩过的坑）。</p>
     *
     * <p><b>没有目标就不放</b>：旧版无差别电空气，玩家看到闪电却没有人被打，只会困惑。</p>
     */
    private void attemptZap(ServerLevel level) {
        if (this.zapCooldown > 0) {
            return;
        }
        List<Player> candidates = level.getEntitiesOfClass(Player.class,
                this.getBoundingBox().inflate(ZAP_RADIUS),
                player -> isHostileTarget(player) && this.hasLineOfSight(player));
        if (candidates.isEmpty()) {
            // 没人：很快再查一次，别让鸟每 3 秒才动一次脑子
            this.zapCooldown = ZAP_IDLE_RETRY;
            return;
        }
        candidates.sort(Comparator.comparingDouble(this::distanceToSqr));
        this.zapCooldown = ZAP_COOLDOWN;
        this.setState(STATE_ZAP, ZAP_TICKS);
        this.playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.55F, 1.55F);

        int hit = 0;
        for (Player target : candidates) {
            if (hit >= CHAIN_TARGETS) {
                break;
            }
            target.hurt(this.zapDamageSource(), ZAP_DAMAGE);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ZAP_SLOW_TICKS, ZAP_SLOW_AMPLIFIER));
            this.spawnChainSpark(level, target);
            hit++;
        }
    }

    /**
     * 连锁电击的伤害源。
     *
     * <p>伤害类型仍然是 {@code LIGHTNING_BOLT}（云行者套装的雷击减伤按类型标签判定，必须保留），
     * 但把<b>造成者归因到雏鸟本身</b>：原版 {@code damageSources().lightningBolt()} 不带任何实体，
     * 受害者（玩家）的 {@code getLastHurtByMob()} 会是空的 —— 这样击杀归属、仇恨记忆，以及
     * 魂灵召唤的友方恶魔蛾「优先攻击正在打主人的实体」都会找不到这只鸟。</p>
     */
    public DamageSource zapDamageSource() {
        return this.damageSources().source(DamageTypes.LIGHTNING_BOLT, this);
    }

    /** 从自己身上到目标之间撒一串电火花：让「连锁」在自己的位置上读得出来。 */
    private void spawnChainSpark(ServerLevel level, Player target) {
        Vec3 from = this.position().add(0.0D, this.getBbHeight() * 0.6D, 0.0D);
        Vec3 to = target.getEyePosition();
        double length = from.distanceTo(to);
        int steps = Mth.clamp((int) (length / 0.45D), 2, 24);
        for (int i = 1; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
                    1, 0.03D, 0.03D, 0.03D, 0.0D);
        }
        // 自身周围补一圈，读起来像「鸟先把电攒在翅上」
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                8, 0.28D, 0.18D, 0.28D, 0.02D);
    }

    // ================================================================== 受击 / 死亡 / 掉落

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setState(STATE_HURT, HURT_TICKS);
            // 挨打就散：清掉追击目标与巡游点，下一帧自己挑一个远离伤害来源的新点。
            this.chaseTarget = null;
            this.cruiseTarget = null;
            this.hoverTicks = 0;
            Entity attacker = source.getEntity();
            // 无来源伤害（雷击 / 摔落 / 药水）就随机选个方向，总比原地不动强
            Vec3 away = attacker != null
                    ? this.position().subtract(attacker.position())
                    : new Vec3(this.random.nextDouble() - 0.5D, 0.0D, this.random.nextDouble() - 0.5D);
            away = new Vec3(away.x, 0.0D, away.z);
            if (away.lengthSqr() > 1.0E-4D) {
                this.cruiseTarget = this.position().add(away.normalize().scale(6.0D));
            }
        }
        return hurt;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        // 雷羽 1–3，另 30% 再 +1（设计表 §5.6）
        this.spawnAtLocation(new ItemStack(ModItems.THUNDER_FEATHER.get(), 1 + this.random.nextInt(3)));
        if (this.random.nextFloat() < 0.3F) {
            this.spawnAtLocation(new ItemStack(ModItems.THUNDER_FEATHER.get(), 1));
        }
    }

    @Override
    protected int getBaseExperienceReward() {
        return 1 + this.random.nextInt(3);
    }

    /** 不触发绊线 / 压力板：它是飞着的，踩不到东西。 */
    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    /** 翅展约 1.25 格、比 0.75 的判定箱宽：准星余量让玩家能点到翅与雷羽。 */
    @Override
    public float getPickRadius() {
        return 0.4F;
    }

    /**
     * 模型实际外廓 1.394（宽）× 0.906（高）× 1.188（深）格，判定箱只有 0.75×0.85：
     * 剔除盒必须外扩，否则贴脸时整只消失（翅与尾后三根雷羽都在判定箱外。
     * 外扩后 1.45 × 1.25 × 1.65，把 1.394 / 0.906 / 1.188 全部包住）。
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.35D, 0.2D, 0.45D);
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

    // ================================================================== 声音
    // 用原版鹦鹉的幼鸟嗓音：音高再抬一档，读起来就是"啾——"的一只小鸟。
    // （BAT_* 那套是吱吱声，用在雷鸟身上像昆虫。）

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PARROT_AMBIENT;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected float getSoundVolume() {
        return 0.5F;
    }

    @Override
    public float getVoicePitch() {
        return 1.6F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PARROT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PARROT_DEATH;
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomeX")) {
            this.home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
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
     * 自然生成条件：金星维度 + y 40–200 + 开阔空域（能看见天空）。
     *
     * <p>刷怪蛋 / 指令 / 结构一律放行，否则 {@code /summon} 在别的维度会静默失败。</p>
     *
     * <p>群系侧的 {@code spawners.ambient} 权重（云海群岛 12 / 2–4，金属霜原高地 12 / 2–4）
     * 已经存在，本方法不要再去改 JSON。</p>
     */
    public static boolean checkSpawnRules(EntityType<ThunderChickEntity> type, ServerLevelAccessor level,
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
        // 悬浮生物：自身与上方两格必须都是空气（模型高 0.9 格、飞行还要余量）
        if (!level.getBlockState(pos).isAir()
                || !level.getBlockState(pos.above()).isAir()
                || !level.getBlockState(pos.above(2)).isAir()) {
            return false;
        }
        // 原版自然生成点最高只到「地表 + 1 格」（NaturalSpawner#getRandomPosWithin），
        // 这里只排除地下 / 洞穴，刷出后由本类自己维持在贴地 2–5 格。
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        if (pos.getY() < surface - 1) {
            return false;
        }
        // 雷暴带的鸟：只在看得见天空的开阔空域刷（同 CloudRayEntity 的判据）。
        return level.canSeeSky(pos);
    }
}
