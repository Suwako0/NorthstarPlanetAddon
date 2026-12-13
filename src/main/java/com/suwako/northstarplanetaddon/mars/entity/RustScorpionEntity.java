package com.suwako.northstarplanetaddon.mars.entity;

import com.suwako.northstarplanetaddon.mars.registry.ModEffects;
import com.suwako.northstarplanetaddon.mars.world.Sandstorm;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;

/**
 * 赤锈巨蝎 / Rust Scorpion —— 火星赤色荒原的地面威胁。
 *
 * <h2>定位</h2>
 * <p>「地面版恶魔蛾」：同样用 {@code corrosion}（腐蚀）施压，但压力从空中挪到地面，并且绑定沙尘暴。
 * 常态<b>中立</b>——不主动攻击，只有被打才还手（{@link HurtByTargetGoal}，没有
 * {@code NearestAttackableTargetGoal}）；沙尘暴一起就变成主动猎手，索敌半径 24 → 48 格，
 * 并顺着风向冲刺。白天贴地晒甲、几乎不动、缓慢回血；夜里才活跃。
 * 于是玩家有一个明确的选择：<b>要尾刺，就挑一个没风暴的白天去打</b>。</p>
 *
 * <h2>两种攻击（动画与判定帧一一对应）</h2>
 * <ul>
 *   <li><b>尾刺</b>：≤ {@value #STING_RANGE} 格、冷却 {@value #STING_COOLDOWN} tick。
 *       动画 {@code sting} 长 0.9 s（18 tick），第 {@value #STING_HIT_TICK} tick 结算：
 *       5.0 点伤害（生物攻击属性）＋ 腐蚀 I 100 tick。</li>
 *   <li><b>双螯</b>：≤ {@value #CLAW_RANGE} 格、冷却 {@value #CLAW_COOLDOWN} tick。
 *       动画 {@code claw_snap} 长 0.55 s（11 tick），第 {@value #CLAW_HIT_TICK} tick 结算：
 *       3.0 点伤害 ＋ 0.6 击退 —— 这是把人「推离尾刺射程」的动作，不是杀人动作。</li>
 * </ul>
 *
 * <h2>模型 / 动画</h2>
 * <p>{@code geo/entity/rust_scorpion.geo.json}（40 骨骼 / 193 立方体 / 128×256 贴图，
 * 体长 43 px ≈ 2.7 格、宽 28 px ≈ 1.75 格、尾钩抬到 18.6 px ≈ 1.16 格）与
 * {@code animations/entity/rust_scorpion.animation.json}（{@code idle} / {@code walk} /
 * {@code sting} / {@code claw_snap}）。甲缝与眼睛另有 {@code rust_scorpion_glowmask.png}，
 * 由 {@code AutoGlowingGeoLayer} 在夜里点亮。</p>
 *
 * <p><b>动画必须走单控制器</b>：{@code walk} / {@code sting} / {@code claw_snap} 抢的是同一批骨骼
 * （躯干＋六节尾＋双螯），拆成两个控制器会互相覆盖（表现是攻击时腿不动、或者尾巴只动一半）。</p>
 */
public class RustScorpionEntity extends Monster implements GeoEntity {

    // ---------------------------------------------------------------- 战斗参数
    /** 尾刺动画长度（tick）：0.9 s。 */
    private static final int STING_TICKS = 18;
    /** 尾刺判定帧（动画 0.45 s 处，尾钩砸到地面的那一帧）。 */
    private static final int STING_HIT_TICK = 9;
    private static final int STING_COOLDOWN = 60;
    /** 尾刺射程：尾钩从背甲上方甩到身前约 2.2 格，给 0.4 格容差。 */
    private static final double STING_RANGE = 2.6D;

    /** 双螯动画长度（tick）：0.55 s。 */
    private static final int CLAW_TICKS = 11;
    /** 双螯判定帧（动画 0.28 s 处，螯合拢那一帧）。 */
    private static final int CLAW_HIT_TICK = 6;
    private static final int CLAW_COOLDOWN = 40;
    private static final double CLAW_RANGE = 2.2D;
    /** 双螯伤害与击退：推人，不是杀人。 */
    private static final float CLAW_DAMAGE = 3.0F;
    private static final double CLAW_KNOCKBACK = 0.6D;

    /** 腐蚀时长（tick）：5 秒，每 20 tick 掉 1 点血。与恶魔蛾同源效果，耐腐蚀护甲同样有效。 */
    private static final int CORROSION_TICKS = 100;

    // ---------------------------------------------------------------- 沙尘暴 / 昼夜
    /** 沙尘暴期间索敌半径（格）。 */
    private static final double STORM_TARGET_RANGE = 48.0D;
    /** 常态索敌半径：只有「被打」这一条路，但追随半径写进属性，保持 24。 */
    private static final float BASK_HEAL_PERIOD = 100.0F;
    private static final int BASK_MIN_TICKS = 240;
    private static final int BASK_MAX_TICKS = 600;
    /** 风暴顺风冲刺的间隔（tick）。 */
    private static final int DASH_INTERVAL = 50;
    /** 顺风冲刺速度（格 / tick 的冲量）。 */
    private static final double DASH_POWER = 0.9D;

    private static final byte ACTION_NONE = 0;
    private static final byte ACTION_STING = 1;
    private static final byte ACTION_CLAW = 2;

    private static final EntityDataAccessor<Byte> DATA_ACTION =
            SynchedEntityData.defineId(RustScorpionEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_BASKING =
            SynchedEntityData.defineId(RustScorpionEntity.class, EntityDataSerializers.BOOLEAN);

    private static final String TAG_STING_COOLDOWN = "StingCooldown";
    private static final String TAG_CLAW_COOLDOWN = "ClawCooldown";
    private static final String TAG_ACTION_TICKS = "ActionTicks";
    private static final String TAG_BASK_TICKS = "BaskTicks";

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_STING =
            RawAnimation.begin().then("sting", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_CLAW =
            RawAnimation.begin().then("claw_snap", Animation.LoopType.PLAY_ONCE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 仅服务端：当前攻击动作剩余 tick。 */
    private int actionTicks;
    private int stingCooldown;
    private int clawCooldown;
    /** 仅服务端：晒甲剩余 tick。 */
    private int baskTicks;
    /** 下一次允许顺风冲刺的 tick。 */
    private int nextDashTick;
    /** 抬手那一刻锁定的目标：出手结算打「当初瞄的人」，中途换目标也不会打歪。 */
    private @Nullable LivingEntity swingTarget;

    public RustScorpionEntity(EntityType<? extends RustScorpionEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        // 它靠腿走路：火烧地带与水面都不是它的路。
        this.setPathfindingMalus(PathType.DANGER_FIRE, 8.0F);
        this.setPathfindingMalus(PathType.WATER, -1.0F);
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.nextDashTick = level.random.nextInt(DASH_INTERVAL);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 26.0D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ARMOR, 5.0D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D)
                .add(Attributes.STEP_HEIGHT, 0.6D);
    }

    // ---------------------------------------------------------------- 同步数据

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_BASKING, false);
    }

    public byte getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    public boolean isBasking() {
        return this.entityData.get(DATA_BASKING);
    }

    private void setAction(byte action) {
        this.entityData.set(DATA_ACTION, action);
    }

    private void setBasking(boolean basking) {
        this.entityData.set(DATA_BASKING, basking);
    }

    // ---------------------------------------------------------------- GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / walk / sting / claw_snap 抢同一批骨骼（躯干 + 六节尾 + 双螯），
        // 拆开就会互相覆盖。transitionLength 2 tick：出手要脆，不能有一秒的过渡。
        controllers.add(new AnimationController<>(this, "main", 2, this::mainController));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }

    private PlayState mainController(AnimationState<RustScorpionEntity> state) {
        switch (this.getAction()) {
            case ACTION_STING:
                state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_STING);
                return PlayState.CONTINUE;
            case ACTION_CLAW:
                state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_CLAW);
                return PlayState.CONTINUE;
            default:
                break;
        }
        if (this.isBasking()) {
            // 晒甲：慢半拍的待机，脚不动。
            state.getController().setAnimationSpeed(0.6D).setAnimation(ANIM_IDLE);
            return PlayState.CONTINUE;
        }
        if (state.isMoving()) {
            double speed = 1.0D + Math.min(1.4D, Math.abs(state.getLimbSwingAmount()) * 3.0D);
            state.getController().setAnimationSpeed(speed).setAnimation(ANIM_WALK);
        } else {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_IDLE);
        }
        return PlayState.CONTINUE;
    }

    // ---------------------------------------------------------------- AI

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        // 中立：唯一的主动目标来源是「被谁打了」。没有 NearestAttackableTargetGoal。
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.isDeadOrDying()) {
            this.cancelAction();
            return;
        }
        boolean storm = Sandstorm.isActive(serverLevel);

        this.updateBasking(serverLevel, storm);
        if (this.isBasking()) {
            this.getNavigation().stop();
            if (this.tickCount % (int) BASK_HEAL_PERIOD == 0 && this.getHealth() < this.getMaxHealth()) {
                this.heal(1.0F);
            }
            return;
        }

        this.acquireStormTarget(serverLevel, storm);
        this.maybeDash(serverLevel, storm);
        this.tickCombat(serverLevel, storm);
    }

    /**
     * 白天晒甲：不移动、目标清空、每 5 秒回 1 点血。
     *
     * <p>风暴里不晒（整体节奏是「夜里/风暴才活跃」）；有目标、被打过也不晒 —— 否则一只刚被砍的蝎子
     * 会站在原地回血，读起来像卡死。</p>
     */
    private void updateBasking(ServerLevel level, boolean storm) {
        boolean canBask = level.isDay() && !storm && this.getTarget() == null && this.actionTicks == 0;
        if (this.baskTicks > 0) {
            this.baskTicks--;
            if (!canBask) {
                this.baskTicks = 0;
                this.setBasking(false);
            }
            return;
        }
        if (this.isBasking()) {
            this.setBasking(false);
            return;
        }
        if (!canBask) {
            return;
        }
        // 每 5 秒掷一次：白天大部分时间它是在晒甲的，但不是 100%。
        if (this.tickCount % 100 == 0 && this.random.nextInt(3) != 0) {
            this.baskTicks = Mth.nextInt(this.random, BASK_MIN_TICKS, BASK_MAX_TICKS);
            this.setBasking(true);
        }
    }

    /** 风暴里的主动索敌：48 格内最近的生存玩家。风暴结束立刻停止续目标。 */
    private void acquireStormTarget(ServerLevel level, boolean storm) {
        if (!storm) {
            return;
        }
        if (this.tickCount % 40 != 0) {
            return;
        }
        LivingEntity current = this.getTarget();
        if (current != null && current.isAlive()) {
            return;
        }
        Player player = level.getNearestPlayer(this, STORM_TARGET_RANGE);
        if (player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
            this.setTarget(player);
        }
    }

    /**
     * 顺风冲刺：风暴一起，每隔 {@value #DASH_INTERVAL} tick 沿风向推自己一把。
     *
     * <p>用 {@code push} + {@code hurtMarked} 而不是直接写 {@code setDeltaMovement}：生物每 tick 的
     * {@code travel} 会覆写速度，只有 push 走的是「受击位移」通道，服务端还会补发速度同步包，
     * 客户端才看得见这一下冲出去（只写 deltaMovement 会出现「本地动了、别人看不见」）。</p>
     */
    private void maybeDash(ServerLevel level, boolean storm) {
        if (!storm || this.getTarget() == null) {
            return;
        }
        if (this.tickCount < this.nextDashTick) {
            return;
        }
        this.nextDashTick = this.tickCount + DASH_INTERVAL;
        double radians = Math.toRadians(Sandstorm.windDegrees());
        // 风向按「吹向」理解：0° 指向北（-Z），90° 指向东（+X）。
        double dx = Math.sin(radians);
        double dz = -Math.cos(radians);
        this.push(dx * DASH_POWER, 0.06D, dz * DASH_POWER);
        this.hurtMarked = true;
        if (this.tickCount % (DASH_INTERVAL * 2) == 0) {
            level.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_STEP,
                    SoundSource.HOSTILE, 0.7F, 0.75F);
        }
    }

    /** 战斗：抬手 → 判定帧 → 收回。计时器只在服务端数，动画状态靠同步字段驱动。 */
    private void tickCombat(ServerLevel level, boolean storm) {
        if (this.stingCooldown > 0) {
            this.stingCooldown--;
        }
        if (this.clawCooldown > 0) {
            this.clawCooldown--;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            this.cancelAction();
            return;
        }

        if (this.actionTicks > 0) {
            this.actionTicks--;
            this.getNavigation().stop();
            LivingEntity aimed = this.swingTarget != null && this.swingTarget.isAlive() ? this.swingTarget : target;
            this.getLookControl().setLookAt(aimed, 40.0F, 30.0F);
            if (this.getAction() == ACTION_STING && this.actionTicks == STING_TICKS - STING_HIT_TICK) {
                this.resolveSting(aimed);
            }
            if (this.getAction() == ACTION_CLAW && this.actionTicks == CLAW_TICKS - CLAW_HIT_TICK) {
                this.resolveClaw(aimed);
            }
            if (this.actionTicks == 0) {
                this.setAction(ACTION_NONE);
                this.swingTarget = null;
            }
            return;
        }

        double distance = this.distanceTo(target);
        if (distance <= STING_RANGE && this.stingCooldown == 0) {
            this.actionTicks = STING_TICKS;
            this.stingCooldown = STING_COOLDOWN;
            this.swingTarget = target;
            this.setAction(ACTION_STING);
            level.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP,
                    SoundSource.HOSTILE, 0.8F, 1.35F);
            return;
        }
        if (distance <= CLAW_RANGE && this.clawCooldown == 0) {
            this.actionTicks = CLAW_TICKS;
            this.clawCooldown = CLAW_COOLDOWN;
            this.swingTarget = target;
            this.setAction(ACTION_CLAW);
            level.playSound(null, this.blockPosition(), SoundEvents.TURTLE_HURT,
                    SoundSource.HOSTILE, 0.7F, 1.6F);
            return;
        }
        // 沙尘暴里跑得快 ×1.5（0.85 → 1.30 的导航速度系数）。
        this.getNavigation().moveTo(target, storm ? 1.30D : 0.85D);
    }

    private void resolveSting(LivingEntity target) {
        if (this.distanceTo(target) > STING_RANGE + 0.8D || !this.hasLineOfSight(target)) {
            return;
        }
        if (this.doHurtTarget(target)) {
            if (!target.hasEffect(ModEffects.CORROSION_RESISTANCE)) {
                target.addEffect(new MobEffectInstance(ModEffects.CORROSION, CORROSION_TICKS, 0), this);
            }
            this.playSound(SoundEvents.SPIDER_HURT, 0.9F, 0.7F);
        }
    }

    private void resolveClaw(LivingEntity target) {
        if (this.distanceTo(target) > CLAW_RANGE + 0.6D || !this.hasLineOfSight(target)) {
            return;
        }
        if (target.hurt(this.damageSources().mobAttack(this), CLAW_DAMAGE)) {
            Vec3 knockback = target.position().subtract(this.position()).normalize();
            target.push(knockback.x * CLAW_KNOCKBACK, 0.12D, knockback.z * CLAW_KNOCKBACK);
            target.hurtMarked = true;
            this.playSound(SoundEvents.TURTLE_HURT, 0.8F, 0.85F);
        }
    }

    private void cancelAction() {
        if (this.actionTicks != 0 || this.getAction() != ACTION_NONE) {
            this.actionTicks = 0;
            this.setAction(ACTION_NONE);
        }
        this.swingTarget = null;
    }

    /** 体长 2.7 格、判定盒只有 1.5×1.1：给准星一点余量，不然照着螯或尾尖打会打空。 */
    @Override
    public float getPickRadius() {
        return 1.4F;
    }

    // ---------------------------------------------------------------- 存档

    /**
     * 冷却与动作计时器是服务端自己数的 tick，必须落盘：区块卸载再读档否则会把「刚出手的蝎子」
     * 恢复成「冷却归零、随时可以再刺」。
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_STING_COOLDOWN, this.stingCooldown);
        tag.putInt(TAG_CLAW_COOLDOWN, this.clawCooldown);
        tag.putInt(TAG_ACTION_TICKS, this.actionTicks);
        tag.putInt(TAG_BASK_TICKS, this.baskTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.stingCooldown = Math.max(0, Math.min(STING_COOLDOWN, tag.getInt(TAG_STING_COOLDOWN)));
        this.clawCooldown = Math.max(0, Math.min(CLAW_COOLDOWN, tag.getInt(TAG_CLAW_COOLDOWN)));
        this.actionTicks = Math.max(0, Math.min(STING_TICKS, tag.getInt(TAG_ACTION_TICKS)));
        this.baskTicks = Math.max(0, tag.getInt(TAG_BASK_TICKS));
        if (this.actionTicks == 0) {
            this.setAction(ACTION_NONE);
        }
    }

    // ---------------------------------------------------------------- 音效

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.SPIDER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SPIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SPIDER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.SPIDER_STEP, 0.15F, 1.0F);
    }

    /** 火星没有它的天敌，也不怕自己主场的环境：摔落与阳光不造成伤害（腐蚀照样吃）。 */
    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }
}
