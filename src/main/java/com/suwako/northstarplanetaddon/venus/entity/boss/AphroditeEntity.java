package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.combat.WeakPoint;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 阿佛洛狄忒，硫之女王（设计草案 4.4 节）：熔管层 · 终局。
 *
 * <table>
 *   <tr><th>项</th><th>值</th></tr>
 *   <tr><td>本体 HP</td><td>1000</td></tr>
 *   <tr><td>护甲板</td><td>4 × 200</td></tr>
 *   <tr><td>形态</td><td>100–66% 酸潮 / 66–33% 茧 / 33–0% 女王（限时 4 分钟）</td></tr>
 *   <tr><td>弱点</td><td>胸口硫晶核（常驻，半径 1.5）+ 背部双酸囊（P3，半径 1.2）</td></tr>
 * </table>
 *
 * <h2>三形态机制</h2>
 * <ul>
 *   <li><b>P1 酸潮</b>：每 15s 开窗 5s；酸浪、酸针、召唤 2 只酸潮水母；</li>
 *   <li><b>P2 茧</b>：结茧期间完全免疫，<b>但打茧会消耗茧护壁</b>（{@link #onImmuneHit}），
 *       护壁清空可提前破茧；酸位每秒上升，站低处会持续掉血；最迟 20s 自动破茧 + 开窗 8s；</li>
 *   <li><b>P3 女王</b>：体型×2、限时 4 分钟；硫火环 + 高压冲击波，每 20s 开窗 6s；
 *       超时触发全场 999 点酸爆。</li>
 * </ul>
 */
public class AphroditeEntity extends AbstractBossEntity implements GeoEntity {

    // ------------------------------------------------------------------ 紫绿酸液主题配色
    /** 高饱和荧光酸绿（酸液高光与主液滴）。 */
    public static final int COLOR_ACID_LIME = 0x9CFF2E;
    /** 毒翠绿（酸潮中层与腐蚀过渡）。 */
    public static final int COLOR_ACID_EMERALD = 0x32E86C;
    /** 硫磺黄绿（硫晶核与硫火高热酸核）。 */
    public static final int COLOR_SULFUR_CHARTREUSE = 0xD8FF4A;
    /** 剧毒紫罗兰（女王冠冕与酸潮主紫韵）。 */
    public static final int COLOR_VENOM_VIOLET = 0xA64DFF;
    /** 亮紫晶（法阵星芒与脉冲高光）。 */
    public static final int COLOR_ROYAL_AMETHYST = 0xC978FF;
    /** 深渊暗紫（酸潮深层与毒雾底色）。 */
    public static final int COLOR_ABYSS_PURPLE = 0x5E1FA8;
    /** 半透明酸雾绿（蒸腾毒雾）。 */
    public static final int COLOR_TOXIC_MIST = 0x68D678;
    /** 白热硫核（弱点开窗与过载核心高光）。 */
    public static final int COLOR_SULFUR_WHITE = 0xF4FFD6;

    // ---------------------------------------------------------------- 数值
    private static final int ACID_WAVE_CD = 140;
    private static final int ACID_WAVE_WINDUP = 16;
    private static final float ACID_WAVE_DAMAGE = 12.0F;
    private static final int ACID_WAVE_CORROSION = 20;
    private static final double ACID_WAVE_REACH = 8.0D;

    private static final int ACID_NEEDLE_CD = 100;
    private static final int ACID_NEEDLE_WINDUP = 10;
    private static final float ACID_NEEDLE_DAMAGE = 6.0F;
    private static final int ACID_NEEDLE_SHOTS = 3;
    /** 酸针的逐发间隔（tick）：必须 > 原版 10 tick 受击无敌帧，否则后几发全被吞。 */
    private static final int ACID_NEEDLE_INTERVAL = 12;

    private static final int FIRE_RING_CD = 240;
    private static final int FIRE_RING_WINDUP = 30;
    private static final float FIRE_RING_DAMAGE = 8.0F;
    private static final double FIRE_RING_RADIUS = 10.0D;

    private static final int SHOCKWAVE_CD = 500;
    private static final int SHOCKWAVE_WINDUP = 50;
    private static final float SHOCKWAVE_DAMAGE = 20.0F;
    private static final double SHOCKWAVE_RADIUS = 15.0D;

    private static final int SUMMON_CD = 300;
    /** 召唤前摇 0.6 s：抬手 + 仰头，水母在前摇结束时出现。 */
    private static final int SUMMON_WINDUP = 12;
    /** 茧护壁总血量：4 根硫晶柱 × 3 次重击 ≈ 240。 */
    private static final float COCOON_HEALTH = 240.0F;
    private static final int COCOON_MAX_TICKS = 400;
    private static final int COCOON_BREAK_WINDOW = 160;
    /** P3 限时 4 分钟。 */
    private static final int ENRAGE_TICKS = 4800;
    /** 酸位上升：每 20 tick 上升 0.5 格（= 0.5 格/秒）。 */
    private static final double ACID_RISE_PER_SECOND = 0.5D;

    // ------------------------------------------------------------------ 动画（GeckoLib）
    public static final int ACTION_NONE = 0;
    public static final int ACTION_WAVE = 1;
    public static final int ACTION_NEEDLE = 2;
    public static final int ACTION_RING = 3;
    public static final int ACTION_SHOCK = 4;
    public static final int ACTION_COCOON_IN = 5;
    public static final int ACTION_COCOON_BREAK = 6;
    public static final int ACTION_PHASE = 7;
    public static final int ACTION_SUMMON = 8;
    public static final int ACTION_PLATE = 9;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLOAT = RawAnimation.begin().thenLoop("float");
    private static final RawAnimation ANIM_WAVE =
            RawAnimation.begin().then("acid_wave", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_NEEDLE =
            RawAnimation.begin().then("acid_needle", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_RING =
            RawAnimation.begin().then("fire_ring", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_SHOCK =
            RawAnimation.begin().then("shockwave", Animation.LoopType.PLAY_ONCE);
    /** 召唤酸潮水母：双臂外展上抬 + 仰头，水母在收势时出现。 */
    private static final RawAnimation ANIM_SUMMON =
            RawAnimation.begin().then("summon", Animation.LoopType.PLAY_ONCE);
    /** 碎甲：一记后仰顿挫 + 对应肩甲外翻。 */
    private static final RawAnimation ANIM_PLATE =
            RawAnimation.begin().then("plate_break", Animation.LoopType.PLAY_ONCE);
    /** 结茧：停在最后一帧，破茧前一直保持茧内姿态。 */
    private static final RawAnimation ANIM_COCOON_IN =
            RawAnimation.begin().then("cocoon_in", Animation.LoopType.HOLD_ON_LAST_FRAME);
    private static final RawAnimation ANIM_COCOON_BREAK =
            RawAnimation.begin().then("cocoon_break", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_PHASE =
            RawAnimation.begin().then("phase_transition", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.INT);
    /** 结茧状态同步位：客户端渲染层靠它决定要不要画茧壳。 */
    private static final EntityDataAccessor<Boolean> DATA_COCOONED =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.BOOLEAN);
    /** 茧护壁剩余值同步位：客户端用它算壳的染色（绿 → 黄 → 红）。 */
    private static final EntityDataAccessor<Float> DATA_COCOON_HP =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.FLOAT);
    /** 已打碎护甲板的位掩码（bit i = plate_{i+1}），供渲染器隐藏对应护甲骨。 */
    private static final EntityDataAccessor<Integer> DATA_PLATE_MASK =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.INT);
    /** 是否处于招式前摇蓄力中（客户端驱动骨骼聚能特效）。 */
    private static final EntityDataAccessor<Boolean> DATA_WINDUP =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.BOOLEAN);
    /** P2 结茧期间酸位上升高度（相对脚底，客户端绘制沸腾酸面）。 */
    private static final EntityDataAccessor<Float> DATA_ACID_LEVEL =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.FLOAT);
    /** P3 狂暴倒计时危急标志（剩余 <= 30s），强化女王客户端周身狂暴酸雾。 */
    private static final EntityDataAccessor<Boolean> DATA_ENRAGE_CRITICAL =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    /** 一次性动作剩余 tick；<=0 表示「一直保持」（结茧）。 */
    private int actionTicks;

    private int acidWaveTicks = ACID_WAVE_CD;
    private int needleTicks = ACID_NEEDLE_CD;
    private int fireRingTicks = FIRE_RING_CD;
    private int shockwaveTicks = SHOCKWAVE_CD;
    private int summonTicks = SUMMON_CD;
    private int windupTicks;
    private int windupMove;

    private float cocoonHealth;
    private int cocoonTicks;
    private boolean cocooned;
    private double acidLevel;
    private double acidBaseY;
    private int enrageTicks = ENRAGE_TICKS;
    private int windowTimerTicks = 300;
    /** 酸针连射：剩余发数与计时（WP-6.3：改成跨 tick 逐发结算）。 */
    private int needleShotsLeft;
    private int needleCooldownTicks;
    /** 结茧受击波纹节流时间戳，防止高频武器连发网络包。 */
    private long lastCocoonHitVfxTick = Long.MIN_VALUE;

    public AphroditeEntity(EntityType<? extends AphroditeEntity> type, Level level) {
        super(type, level, 4, 200.0F, BossEvent.BossBarColor.PURPLE);
        // 腰核上移到裸腹：模型宝石中心 y=51 单位（≈3.19 格）、z=−8.8 单位，判定球跟着对齐
        this.addWeakPoint("sulfur_core", new Vec3(0.0D, 3.2D, -0.55D), 1.5D, WeakPoint.ALWAYS);
        // 双酸囊对齐模型 (±14, 36, 10) 单位 → (±0.875, 2.25, 0.625)
        this.addWeakPoint("acid_sac_left", new Vec3(-0.9D, 2.25D, 0.65D), 1.2D, WeakPoint.PHASE_3);
        this.addWeakPoint("acid_sac_right", new Vec3(0.9D, 2.25D, 0.65D), 1.2D, WeakPoint.PHASE_3);
    }

    // ------------------------------------------------------------------ GeckoLib 动画接线
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_COCOONED, false);
        builder.define(DATA_COCOON_HP, COCOON_HEALTH);
        builder.define(DATA_PLATE_MASK, 0);
        builder.define(DATA_WINDUP, false);
        builder.define(DATA_ACID_LEVEL, 0.0F);
        builder.define(DATA_ENRAGE_CRITICAL, false);
    }

    // ------------------------------------------------------------------ 同步状态（给渲染层与客户端特效）
    /** 当前正在播放的一次性动作 ID（客户端可读）。 */
    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    /** 已打碎的护甲板位掩码（bit i = plate_{i+1}）。 */
    public int getPlateMask() {
        return this.entityData.get(DATA_PLATE_MASK);
    }

    /** 客户端可读的招式前摇蓄力状态。 */
    public boolean isWindingUp() {
        return this.entityData.get(DATA_WINDUP);
    }

    /** 客户端可读的结茧上升酸位高度（格，相对实体脚底）。 */
    public float getSyncedAcidLevel() {
        return this.entityData.get(DATA_ACID_LEVEL);
    }

    /** 客户端可读的 P3 狂暴倒计时危急状态。 */
    public boolean isEnrageCriticalSynced() {
        return this.entityData.get(DATA_ENRAGE_CRITICAL);
    }

    private void syncPlateMask() {
        int mask = 0;
        for (int i = 0; i < this.getPlateCount(); i++) {
            if (this.getPlateHp(i) <= 1.0E-4F) {
                mask |= (1 << i);
            }
        }
        this.entityData.set(DATA_PLATE_MASK, mask);
    }

    /** 将模型局部坐标（格，含 P3 巨大化缩放）按身体朝向转换为世界坐标。 */
    private Vec3 localToWorld(Vec3 local) {
        double scale = this.weakPointScale();
        double yaw = Math.toRadians(this.yBodyRot);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double lx = local.x * scale;
        double ly = local.y * scale;
        double lz = local.z * scale;
        return this.position().add(
                lx * cos + lz * sin,
                ly,
                -lx * sin + lz * cos);
    }

    // ------------------------------------------------------------------ 结茧状态（给渲染层）
    /** 是否正在结茧（客户端可用：走同步位）。 */
    public boolean isCocooned() {
        return this.entityData.get(DATA_COCOONED);
    }

    /** 茧护壁剩余比例：1 = 满，0 = 即将破茧。客户端可用。 */
    public float getCocoonHealthRatio() {
        if (!this.isCocooned()) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, this.entityData.get(DATA_COCOON_HP) / COCOON_HEALTH));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器（多控制器会抢骨骼，见 minecraft-geckolib-animation-delivery §3）
        controllers.add(new AnimationController<>(this, "main", 4, this::mainController));
    }

    /** 优先级：死亡 > 一次性动作 > 结茧保持 > 移动/待机。 */
    private PlayState mainController(AnimationState<AphroditeEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        RawAnimation action = switch (this.entityData.get(DATA_ACTION)) {
            case ACTION_WAVE -> ANIM_WAVE;
            case ACTION_NEEDLE -> ANIM_NEEDLE;
            case ACTION_RING -> ANIM_RING;
            case ACTION_SHOCK -> ANIM_SHOCK;
            case ACTION_COCOON_IN -> ANIM_COCOON_IN;
            case ACTION_COCOON_BREAK -> ANIM_COCOON_BREAK;
            case ACTION_PHASE -> ANIM_PHASE;
            case ACTION_SUMMON -> ANIM_SUMMON;
            case ACTION_PLATE -> ANIM_PLATE;
            default -> null;
        };
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D
                || (this.getTarget() != null && this.distanceToSqr(this.getTarget()) > 9.0D);
        state.getController().setAnimationSpeed(1.0D)
                .setAnimation(moving ? ANIM_FLOAT : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作：只走服务端，实体数据自动同步到客户端。ticks<=0 表示保持到下一次切换。 */
    private void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.actionTicks = ticks;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                // WP-6.3：ARMOR 归 0，减伤只由 BossDamagePipeline 的固定 20% 负责（避免双重减免）
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    private boolean isGiant() {
        return this.getPhase() >= 3;
    }

    /** WP-6.3：P3 体型翻倍，弱点偏移必须同步缩放，否则判定球会飘在身体外面。 */
    @Override
    protected double weakPointScale() {
        return this.isGiant() ? 2.0D : 1.0D;
    }

    /** P1/P2 体型 6×9×6，P3 巨大化 12×18×12（数据放大约 2 倍以便命中判定）。 */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return this.isGiant()
                ? EntityDimensions.scalable(8.0F, 12.0F)
                : EntityDimensions.scalable(4.0F, 6.0F);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 48.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 阶段
    @Override
    protected void onPhaseChanged(int from, int to) {
        super.onPhaseChanged(from, to);
        this.windupTicks = 0;
        this.entityData.set(DATA_WINDUP, false);
        if (to == 2) {
            this.enterCocoon();
        }
        if (to == 3) {
            this.cocooned = false;
            // WP-6.3：结茧同步位必须一起清，否则 P3 的客户端还在画茧壳
            this.entityData.set(DATA_COCOONED, false);
            this.entityData.set(DATA_COCOON_HP, 0.0F);
            this.entityData.set(DATA_ACID_LEVEL, 0.0F);
            this.entityData.set(DATA_ENRAGE_CRITICAL, false);
            this.actionTicks = 0;
            this.acidLevel = 0.0D;
            this.refreshDimensions();
            this.enrageTicks = ENRAGE_TICKS;
            this.openWindow(120);
            this.playAction(ACTION_PHASE, 30);
            if (this.level() instanceof ServerLevel serverLevel) {
                double cx = this.getX();
                double cy = this.getY() + 0.12D;
                double cz = this.getZ();
                // P3 硫之女王巨大化觉醒：紫绿巨型酸爆 + 双层冲击波 + 毒雾与沸腾酸泡风暴
                VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                        12.5F, 16.0F, 44, COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.95F, 56.0F);
                VfxNetwork.shockwave(serverLevel, cx, cy, cz,
                        1.8F, 14.5F, 2.2F, 24, COLOR_VENOM_VIOLET, COLOR_SULFUR_CHARTREUSE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.55F, 0.10F, 30, 0.035F),
                        cx, this.getY() + 5.0D, cz, 48, 3.6D, 3.4D, 3.6D, 0.24D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_ROYAL_AMETHYST, COLOR_ACID_LIME, 0.42F, 0.92F, 34, -0.018F),
                        cx, this.getY() + 3.5D, cz, 36, 4.2D, 2.8D, 4.2D, 0.14D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 0.95F, 2.40F, 36, -0.012F),
                        cx, this.getY() + 2.5D, cz, 28, 3.8D, 1.8D, 3.8D, 0.10D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.arc(COLOR_SULFUR_WHITE, COLOR_VENOM_VIOLET, 1.35F, 8),
                        cx, this.getY() + 6.0D, cz, 16, 3.8D, 3.2D, 3.8D, 0.04D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE,
                        3.0F, 0.7F);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE,
                        2.6F, 0.55F);
            }
        }
    }

    @Override
    protected void onOverloadTriggered() {
        super.onOverloadTriggered();
        if (this.level() instanceof ServerLevel serverLevel) {
            double scale = this.weakPointScale();
            double cx = this.getX();
            double cy = this.getY() + 3.0D * scale;
            double cz = this.getZ();
            VfxNetwork.acidBurst(serverLevel, cx, this.getY() + 0.12D, cz,
                    (float) (5.8D * scale), (float) (5.2D * scale), 26,
                    COLOR_SULFUR_WHITE, COLOR_ACID_LIME, 0.42F, 38.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_SULFUR_WHITE, COLOR_ACID_LIME, 0.36F, 0.78F, 24, -0.016F),
                    cx, cy, cz, 26, 2.2D * scale, 1.5D * scale, 2.2D * scale, 0.12D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.arc(COLOR_SULFUR_WHITE, COLOR_ROYAL_AMETHYST, 1.05F, 7),
                    cx, cy, cz, 14, 1.8D * scale, 1.4D * scale, 1.8D * scale, 0.04D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE,
                    2.4F, 1.2F);
        }
    }

    private void enterCocoon() {
        this.cocooned = true;
        this.cocoonHealth = COCOON_HEALTH;
        this.cocoonTicks = 0;
        this.acidBaseY = this.getY();
        this.acidLevel = 0.0D;
        this.refreshDimensions();
        this.playAction(ACTION_COCOON_IN, 0);
        this.entityData.set(DATA_COCOONED, true);
        this.entityData.set(DATA_COCOON_HP, COCOON_HEALTH);
        this.entityData.set(DATA_ACID_LEVEL, 0.0F);
        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY();
            double cz = this.getZ();
            // 结茧仪式：紫绿毒莲蚀阵 + 酸膜螺旋升腾 + 沸腾毒雾包覆
            VfxNetwork.acidSigil(serverLevel, cx, cy + 0.08D, cz,
                    5.6F, 7.2F, 36, COLOR_ACID_LIME, COLOR_VENOM_VIOLET);
            VfxNetwork.shockwave(serverLevel, cx, cy + 0.12D, cz,
                    5.5F, 1.4F, 1.8F, 20, COLOR_VENOM_VIOLET, COLOR_ACID_LIME, 0.32F, 28.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.38F, 0.85F, 28, -0.015F),
                    cx, cy + 2.4D, cz, 32, 2.2D, 2.0D, 2.2D, 0.08D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 0.80F, 1.85F, 30, -0.012F),
                    cx, cy + 2.2D, cz, 26, 2.0D, 1.8D, 2.0D, 0.04D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.HOSTILE,
                    2.0F, 0.5F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                    SoundSource.HOSTILE, 2.2F, 0.65F);
        }
    }

    /** 茧期间免疫；伤害走 onImmuneHit 消耗茧护壁。 */
    @Override
    public boolean isDamageImmune() {
        return super.isDamageImmune() || this.cocooned;
    }

    @Override
    public void onImmuneHit(DamageSource source, float amount) {
        if (!this.cocooned) {
            return;
        }
        // 重击更有价值：近战/爆炸按原值，其它按 50%
        float factor = com.suwako.northstarplanetaddon.venus.combat.DamageClassifier.classify(source)
                == com.suwako.northstarplanetaddon.venus.combat.DamageKind.MELEE ? 1.0F : 0.5F;
        this.cocoonHealth -= Math.max(1.0F, amount * factor);
        this.entityData.set(DATA_COCOON_HP, Math.max(0.0F, this.cocoonHealth));
        if (this.level() instanceof ServerLevel serverLevel) {
            long now = serverLevel.getGameTime();
            if (now - this.lastCocoonHitVfxTick >= 3L) {
                this.lastCocoonHitVfxTick = now;
                float ratio = this.getCocoonHealthRatio();
                int primary = ratio > 0.5F ? COLOR_ACID_LIME : (ratio > 0.25F ? COLOR_SULFUR_CHARTREUSE : COLOR_ROYAL_AMETHYST);
                int secondary = ratio > 0.25F ? COLOR_VENOM_VIOLET : 0xFF42B8;
                double cy = this.getY() + 2.6D;
                VfxNetwork.shieldRipple(serverLevel, this.getX(), cy, this.getZ(),
                        3.2F, 12, primary, secondary);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidDroplet(primary, secondary, 0.30F, 0.06F, 14, 0.045F),
                        this.getX(), cy, this.getZ(), 10, 1.5D, 1.4D, 1.5D, 0.16D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_SULFUR_WHITE, primary, 0.22F, 0.04F, 10, 0.02F),
                        this.getX(), cy, this.getZ(), 8, 1.4D, 1.2D, 1.4D, 0.14D);
            }
        }
        if (this.cocoonHealth <= 0.0F) {
            this.breakCocoon("damage");
        }
    }

    private void breakCocoon(String reason) {
        this.cocooned = false;
        this.entityData.set(DATA_COCOONED, false);
        this.entityData.set(DATA_COCOON_HP, 0.0F);
        this.entityData.set(DATA_ACID_LEVEL, 0.0F);
        this.cocoonHealth = 0.0F;
        this.openWindow(COCOON_BREAK_WINDOW);
        this.acidLevel = 0.0D;
        this.playAction(ACTION_COCOON_BREAK, 40);
        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY() + 0.12D;
            double cz = this.getZ();
            // 破茧炸裂：飞溅紫绿酸液王冠 + 冲击波 + 酸滴与发光气泡暴雨
            VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                    8.5F, 9.2F, 32, COLOR_ACID_LIME, COLOR_ROYAL_AMETHYST, 0.68F, 44.0F);
            VfxNetwork.shockwave(serverLevel, cx, cy, cz,
                    1.2F, 9.5F, 1.4F, 18, COLOR_ACID_LIME, COLOR_SULFUR_WHITE, 0.0F, 0.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidDroplet(COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.48F, 0.08F, 26, 0.045F),
                    cx, this.getY() + 2.8D, cz, 40, 2.2D, 2.2D, 2.2D, 0.24D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_ROYAL_AMETHYST, 0.38F, 0.85F, 28, -0.016F),
                    cx, this.getY() + 2.4D, cz, 28, 2.6D, 2.0D, 2.6D, 0.14D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.spark(COLOR_SULFUR_WHITE, COLOR_ACID_LIME, 0.30F, 0.04F, 18, 0.025F),
                    cx, this.getY() + 2.8D, cz, 22, 2.0D, 1.8D, 2.0D, 0.20D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE,
                    2.0F, 0.6F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE,
                    2.4F, 0.55F);
            serverLevel.players().forEach(player -> {
                if (player.distanceToSqr(this) < 32.0D * 32.0D) {
                    // WP-9（9.2.3）：reason 原来是裸英文单词 "damage"/"timeout" 直接塞进 %s，
                    // 中文客户端看到「茧破开了（damage）」。改成翻译键，渲染时才本地化。
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable(
                                            "message.northstar_planet_addon.aphrodite_cocoon_broken",
                                            net.minecraft.network.chat.Component.translatable(
                                                    "message.northstar_planet_addon.aphrodite_cocoon_reason." + reason))
                                    .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), true);
                }
            });
        }
    }

    // ================================================================== AI
    @Override
    protected void tickBossAi() {
        // 一次性动作计时（结茧用 0 表示保持，不在这里清）
        if (!this.level().isClientSide && this.actionTicks > 0 && --this.actionTicks == 0) {
            this.entityData.set(DATA_ACTION, ACTION_NONE);
        }
        LivingEntity target = this.getTarget();

        if (this.cocooned) {
            this.tickCocoon();
            return;
        }
        // 酸针是跨 tick 连射：不在前摇里也要继续把剩下的针打完
        this.tickAcidNeedles();
        if (this.getPhase() >= 3) {
            this.tickEnrage();
        }
        if (target == null || !target.isAlive()) {
            if (this.windupTicks > 0) {
                this.windupTicks = 0;
                this.entityData.set(DATA_WINDUP, false);
            }
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        // 常规开窗节奏：P1 每 15s 开 5s；P3 每 20s 开 6s
        if (--this.windowTimerTicks <= 0) {
            this.windowTimerTicks = this.getPhase() >= 3 ? 400 : 300;
            this.openWindow(this.getPhase() >= 3 ? 120 : 100);
        }

        if (this.windupTicks > 0) {
            this.windupTicks--;
            this.tickWindupFx();
            if (this.windupTicks == 0) {
                this.entityData.set(DATA_WINDUP, false);
                this.executeWindup(target);
            }
            return;
        }

        double distance = this.distanceTo(target);
        if (distance > 3.0D && distance < 24.0D) {
            this.getNavigation().moveTo(target, 1.0D);
        }

        if (--this.acidWaveTicks <= 0 && distance <= ACID_WAVE_REACH) {
            this.acidWaveTicks = ACID_WAVE_CD;
            this.startWindup(ACID_WAVE_WINDUP, 0);
            return;
        }
        if (--this.needleTicks <= 0) {
            this.needleTicks = ACID_NEEDLE_CD;
            this.startWindup(ACID_NEEDLE_WINDUP, 1);
            return;
        }
        if (this.getPhase() >= 3 && --this.fireRingTicks <= 0) {
            this.fireRingTicks = FIRE_RING_CD;
            this.startWindup(FIRE_RING_WINDUP, 2);
            return;
        }
        if (this.getPhase() >= 3 && --this.shockwaveTicks <= 0) {
            this.shockwaveTicks = SHOCKWAVE_CD;
            this.startWindup(SHOCKWAVE_WINDUP, 3);
            return;
        }
        if (this.getPhase() == 1 && --this.summonTicks <= 0) {
            this.summonTicks = SUMMON_CD;
            // 召唤也要有前摇：0.6 s 抬手，玩家能提前走位
            this.startWindup(SUMMON_WINDUP, 4);
            return;
        }
    }

    private void tickCocoon() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.cocoonTicks++;
        // 酸位每秒 +0.5 格：站得比酸面低就持续掉血
        this.acidLevel += ACID_RISE_PER_SECOND / 20.0D;
        this.entityData.set(DATA_ACID_LEVEL, (float) this.acidLevel);
        double acidY = this.acidBaseY + this.acidLevel;
        if (this.cocoonTicks % 10 == 0) {
            // 沸腾紫绿酸面：让玩家清晰辨识不断上升的致死酸位高度
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.36F, 0.80F, 24, -0.012F),
                    this.getX(), acidY, this.getZ(), 24, 11.0D, 0.18D, 11.0D, 0.02D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 0.72F, 1.55F, 26, -0.008F),
                    this.getX(), acidY + 0.15D, this.getZ(), 14, 10.5D, 0.15D, 10.5D, 0.01D);
        }
        if (this.cocoonTicks % 20 == 0) {
            for (Player player : serverLevel.getPlayers(p -> p.isAlive() && !p.isSpectator()
                    && p.distanceToSqr(this) < 32.0D * 32.0D)) {
                if (player.getY() < acidY) {
                    // WP-6.3：酸位伤害也走酸蚀类型，抗酸套装与腐蚀体系才对得上
                    player.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(serverLevel, null),
                            2.0F);
                    player.addEffect(new MobEffectInstance(ModEffects.CORROSION, 100, 1));
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.28F, 0.05F, 14, 0.04F),
                            player.getX(), player.getY() + 0.8D, player.getZ(), 8, 0.5D, 0.5D, 0.5D, 0.10D);
                }
            }
            // 在当前酸液高度平面投射一圈宽幅 3D 毒酸波纹，直觉标示危险水位线
            VfxNetwork.acidSigil(serverLevel, this.getX(), acidY, this.getZ(),
                    11.5F, 0.0F, 22, COLOR_ACID_LIME, COLOR_VENOM_VIOLET);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidDroplet(COLOR_SULFUR_CHARTREUSE, COLOR_ACID_EMERALD, 0.30F, 0.06F, 18, 0.035F),
                    this.getX(), acidY + 0.1D, this.getZ(), 18, 10.0D, 0.25D, 10.0D, 0.06D);
        }
        if (this.cocoonTicks >= COCOON_MAX_TICKS) {
            this.breakCocoon("timeout");
        }
    }

    private void tickEnrage() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (--this.enrageTicks > 0) {
            this.entityData.set(DATA_ENRAGE_CRITICAL, this.enrageTicks <= 600);
            // WP-6.3：狂暴前 60/30/10 秒各给一次动作条倒计时，玩家才知道要抢输出
            int remaining = this.enrageTicks;
            if (remaining == 1200 || remaining == 600 || remaining == 200) {
                Component warning = net.minecraft.network.chat.Component.translatable(
                                "message.northstar_planet_addon.aphrodite_enrage_warning", remaining / 20)
                        .withStyle(net.minecraft.ChatFormatting.RED);
                for (Player player : serverLevel.getPlayers(p -> p.isAlive()
                        && p.distanceToSqr(this) < 48.0D * 48.0D)) {
                    player.displayClientMessage(warning, true);
                }
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                        2.5F, remaining == 200 ? 22.0F : 15.0F, 2.4F, 22,
                        COLOR_VENOM_VIOLET, COLOR_ACID_LIME, remaining == 200 ? 0.55F : 0.28F, 48.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_ROYAL_AMETHYST, COLOR_ACID_LIME, 0.45F, 1.05F, 26, -0.02F),
                        this.getX(), this.getY() + 5.0D, this.getZ(), 24, 4.0D, 3.0D, 4.0D, 0.12D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WITHER_AMBIENT,
                        SoundSource.HOSTILE, 2.0F, 0.7F);
            }
            return;
        }
        // 4 分钟超时：全场 999 酸爆
        this.enrageTicks = ENRAGE_TICKS;
        this.entityData.set(DATA_ENRAGE_CRITICAL, false);
        AABB area = this.getBoundingBox().inflate(32.0D);
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, area, Player::isAlive)) {
            player.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(serverLevel, this),
                    999.0F);
        }
        VfxNetwork.acidBurst(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                24.0F, 22.0F, 50, COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 1.4F, 64.0F);
        VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.3D, this.getZ(),
                2.0F, 30.0F, 3.6F, 30, COLOR_VENOM_VIOLET, COLOR_SULFUR_WHITE, 0.0F, 0.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.70F, 0.14F, 36, 0.04F),
                this.getX(), this.getY() + 6.0D, this.getZ(), 70, 12.0D, 5.0D, 12.0D, 0.32D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 1.40F, 3.20F, 40, -0.015F),
                this.getX(), this.getY() + 4.0D, this.getZ(), 42, 11.0D, 3.5D, 11.0D, 0.18D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 5.0F, 0.4F);
    }

    /** 开窗粒子用酸绿（HAPPY_VILLAGER 的小绿星），和她的酸液配色一致。 */
    @Override
    protected net.minecraft.core.particles.SimpleParticleType windowParticleType() {
        return ParticleTypes.HAPPY_VILLAGER;
    }

    /**
     * 护甲板被打碎：播 `plate_break` 顿挫动作，并在对应甲片位置炸一簇碎屑 + 玻璃破碎音。
     *
     * <p>板序号与模型骨的对应：0/1 = 胸甲上/下段（正面 z −6），2/3 = 左/右肩甲（x ∓12）。</p>
     */
    @Override
    protected void onPlateBroken(int index) {
        super.onPlateBroken(index);
        this.syncPlateMask();
        this.playAction(ACTION_PLATE, 12);
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        double localX = switch (index) {
            case 2 -> -12.0D;
            case 3 -> 12.0D;
            default -> 0.0D;
        };
        double localY = switch (index) {
            case 0 -> 58.0D;
            case 1 -> 50.0D;
            default -> 66.0D;
        };
        double localZ = index < 2 ? -6.0D : 0.0D;
        // WP-6.3：模型单位 → 方块单位除 16，并乘 weakPointScale() 对齐 P3 巨大化体型
        Vec3 pos = this.localToWorld(new Vec3(localX / 16.0D, localY / 16.0D, localZ / 16.0D));
        float scale = (float) this.weakPointScale();
        VfxNetwork.acidBurst(serverLevel, pos.x, pos.y, pos.z,
                2.6F * scale, 1.8F * scale, 18, COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.28F, 28.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.34F, 0.06F, 20, 0.045F),
                pos.x, pos.y, pos.z, 22, 0.9D * scale, 0.8D * scale, 0.9D * scale, 0.18D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.spark(COLOR_SULFUR_WHITE, COLOR_ROYAL_AMETHYST, 0.26F, 0.04F, 16, 0.03F),
                pos.x, pos.y, pos.z, 16, 0.7D * scale, 0.7D * scale, 0.7D * scale, 0.22D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 0.55F, 1.35F, 20, -0.014F),
                pos.x, pos.y, pos.z, 10, 0.7D * scale, 0.5D * scale, 0.7D * scale, 0.06D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.6F, 0.8F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE,
                1.8F, 1.05F);
    }

    private void startWindup(int ticks, int move) {
        this.windupTicks = ticks;
        this.windupMove = move;
        this.entityData.set(DATA_WINDUP, true);
        // 前摇动画时长按招式给足（>= 代码前摇），动作播完再回到 idle/float
        int action = switch (move) {
            case 0 -> ACTION_WAVE;
            case 1 -> ACTION_NEEDLE;
            case 2 -> ACTION_RING;
            case 4 -> ACTION_SUMMON;
            default -> ACTION_SHOCK;
        };
        int animTicks = switch (move) {
            case 0 -> 24;
            case 1 -> 16;
            case 2 -> 40;
            case 4 -> 24;
            default -> 60;
        };
        this.playAction(action, animTicks);
        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY() + 0.08D;
            double cz = this.getZ();
            float scale = (float) this.weakPointScale();
            switch (move) {
                case 0 -> {
                    // 酸浪前摇：脚下亮起小型紫绿酸阵 + 前方毒雾蓄势
                    VfxNetwork.acidSigil(serverLevel, cx, cy, cz,
                            3.2F * scale, 0.0F, ticks + 2, COLOR_ACID_LIME, COLOR_VENOM_VIOLET);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE,
                            1.8F, 0.65F);
                }
                case 1 -> {
                    // 酸针前摇：紧凑高亮紫绿锁定蚀阵 + 锐利蓄音
                    VfxNetwork.acidSigil(serverLevel, cx, cy, cz,
                            2.4F * scale, 0.0F, ticks + 2, COLOR_ROYAL_AMETHYST, COLOR_ACID_LIME);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.HOSTILE, 1.5F, 1.45F);
                }
                case 2 -> {
                    // P3 硫火环前摇：严格贴合 10 格伤害半径的毒莲酸火预警阵
                    VfxNetwork.acidSigil(serverLevel, cx, cy, cz,
                            (float) FIRE_RING_RADIUS, 4.2F, ticks + 2,
                            COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BLAZE_AMBIENT, SoundSource.HOSTILE,
                            2.4F, 0.72F);
                }
                case 3 -> {
                    // P3 高压冲击波前摇：15 格全覆盖巨型毒酸蚀阵 + 高耸紫绿毒雾垂幕
                    VfxNetwork.acidSigil(serverLevel, cx, cy, cz,
                            (float) SHOCKWAVE_RADIUS, 9.5F, ticks + 2,
                            COLOR_VENOM_VIOLET, COLOR_ACID_LIME);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE,
                            SoundSource.HOSTILE, 2.4F, 0.62F);
                }
                case 4 -> {
                    // 召唤水母前摇：柔和紫绿气泡召唤蚀阵
                    VfxNetwork.acidSigil(serverLevel, cx, cy, cz,
                            4.2F, 3.6F, ticks + 4, COLOR_ROYAL_AMETHYST, COLOR_ACID_EMERALD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                            SoundSource.HOSTILE, 2.0F, 1.15F);
                }
                default -> {
                }
            }
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.30F, 0.68F, 16, -0.012F),
                    cx, this.getY() + 2.4D * scale, cz, 12, 1.2D * scale, 1.0D * scale, 1.2D * scale, 0.05D);
        }
    }

    private void tickWindupFx() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        double cx = this.getX();
        double cy = this.getY();
        double cz = this.getZ();
        if (this.windupMove == 2 && this.windupTicks % 6 == 0) {
            // 硫火环蓄力：沿 10 格环带升起硫绿火舌与毒泡
            SkillFx.ring(serverLevel,
                    TechParticleOptions.flame(COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.36F, 0.08F, 14, -0.02F),
                    cx, cy + 0.25D, cz, FIRE_RING_RADIUS, 18, 0.03D);
            SkillFx.ring(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_ROYAL_AMETHYST, 0.32F, 0.68F, 16, -0.015F),
                    cx, cy + 0.35D, cz, FIRE_RING_RADIUS * 0.55D, 12, 0.02D);
        } else if (this.windupMove == 3 && this.windupTicks % 6 == 0) {
            // 高压冲击波蓄力：向 Boss 收缩的高压紫绿蚀环 + 生物电弧
            double progress = 1.0D - (this.windupTicks / (double) SHOCKWAVE_WINDUP);
            double ringR = Math.max(2.0D, SHOCKWAVE_RADIUS * (1.0D - progress * 0.72D));
            SkillFx.ring(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_VENOM_VIOLET, COLOR_ACID_LIME, 0.42F, 0.88F, 16, -0.014F),
                    cx, cy + 0.35D, cz, ringR, 20, 0.03D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.arc(COLOR_SULFUR_WHITE, COLOR_VENOM_VIOLET, 1.15F, 6),
                    cx, cy + 5.2D, cz, 5, 2.8D, 2.2D, 2.8D, 0.02D);
        } else if (this.windupMove == 0 && this.windupTicks % 4 == 0) {
            Vec3 ahead = this.position().add(this.getLookAngle().scale(2.4D * this.weakPointScale()));
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_VENOM_VIOLET, 0.50F, 1.10F, 14, -0.008F),
                    ahead.x, cy + 1.4D, ahead.z, 5, 1.2D, 0.5D, 1.2D, 0.04D);
        }
    }

    private void executeWindup(LivingEntity target) {
        switch (this.windupMove) {
            case 0 -> this.acidWave(target);
            case 1 -> this.acidNeedles(target);
            case 2 -> this.fireRing();
            case 3 -> this.shockwave();
            case 4 -> this.summonJellies();
            default -> {
            }
        }
    }

    /** 酸浪：前方 8 格、12 伤害 + 腐蚀 20s。 */
    private void acidWave(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 look = this.getLookAngle().scale(3.0D);
        AABB area = this.getBoundingBox().inflate(ACID_WAVE_REACH * 0.6D).move(look.x, 0.0D, look.z);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity)
                        && this.isInFront(entity, ACID_WAVE_REACH))) {
            victim.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(serverLevel, this),
                    ACID_WAVE_DAMAGE);
            victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, ACID_WAVE_CORROSION * 20, 2));
        }
        // 3D 剧毒紫绿酸潮浪弧 + 沿朝向推进的酸滴/毒泡/毒雾扇形波
        Vec3 waveDir = this.getLookAngle();
        double dirX = waveDir.x;
        double dirZ = waveDir.z;
        if (dirX == 0.0D && dirZ == 0.0D) {
            dirX = 1.0D; // 竖直朝向时退化到 +X，避免 atan2(0,0)
        }
        float waveYaw = (float) (Mth.atan2(-dirX, dirZ) * Mth.RAD_TO_DEG);
        VfxNetwork.acidWaveArc(serverLevel, this.getX(), this.getY() + 0.08D, this.getZ(),
                waveYaw, (float) ACID_WAVE_REACH, 110.0F, 14,
                COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.30F);
        SkillFx.waveArc(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.42F, 0.08F, 16, 0.038F),
                this.getX(), this.getY() + 0.9D, this.getZ(),
                ACID_WAVE_REACH, dirX, dirZ, 110.0D, 10, 9);
        SkillFx.waveArc(serverLevel,
                TechParticleOptions.acidBubble(COLOR_ROYAL_AMETHYST, COLOR_SULFUR_CHARTREUSE, 0.34F, 0.72F, 18, -0.012F),
                this.getX(), this.getY() + 1.2D, this.getZ(),
                ACID_WAVE_REACH * 0.92D, dirX, dirZ, 95.0D, 10, 5);
        SkillFx.waveArc(serverLevel,
                TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 0.65F, 1.45F, 18, -0.008F),
                this.getX(), this.getY() + 0.6D, this.getZ(),
                ACID_WAVE_REACH * 0.85D, dirX, dirZ, 100.0D, 8, 4);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE,
                2.2F, 0.65F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE,
                1.8F, 0.85F);
    }

    private boolean isInFront(LivingEntity entity, double reach) {
        Vec3 toEntity = entity.position().subtract(this.position()).normalize();
        return this.getLookAngle().dot(toEntity) > 0.3D && this.distanceTo(entity) <= reach;
    }

    /**
     * 酸针：跨 tick 逐发结算（WP-6.3）。
     *
     * <p>原来在一个 tick 里连着 {@code target.hurt()} 3 次 —— 后两发必然撞上 10 tick 的
     * 受击无敌帧，实际只吃到 1 发的伤害。现在改成每 {@value #ACID_NEEDLE_INTERVAL} tick 发一支，
     * 每支都重新校验距离与视线，玩家走位/躲柱子可以真的躲掉。</p>
     */
    private void acidNeedles(LivingEntity target) {
        this.needleShotsLeft = ACID_NEEDLE_SHOTS;
        this.needleCooldownTicks = 0;
    }

    private void tickAcidNeedles() {
        if (this.needleShotsLeft <= 0) {
            return;
        }
        if (++this.needleCooldownTicks < ACID_NEEDLE_INTERVAL) {
            return;
        }
        this.needleCooldownTicks = 0;
        this.needleShotsLeft--;
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()
                || this.distanceTo(target) > 24.0D || !this.hasLineOfSight(target)) {
            this.needleShotsLeft = 0;
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        target.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(serverLevel, this),
                ACID_NEEDLE_DAMAGE);
        // 左右手交替射出 3D 剧毒紫绿酸针射线，直连目标并爆溅腐蚀酸滴
        boolean leftHand = (this.needleShotsLeft % 2 == 0);
        Vec3 start = this.localToWorld(new Vec3(leftHand ? 1.15D : -1.15D, 2.45D, -0.35D));
        Vec3 end = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
        VfxNetwork.acidNeedleRay(serverLevel,
                start.x, start.y, start.z,
                end.x, end.y, end.z,
                10, COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.16F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.32F, 0.06F, 16, 0.045F),
                end.x, end.y, end.z, 16, 0.45D, 0.55D, 0.45D, 0.16D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.spark(COLOR_SULFUR_WHITE, COLOR_ACID_LIME, 0.24F, 0.04F, 11, 0.02F),
                end.x, end.y, end.z, 10, 0.35D, 0.45D, 0.35D, 0.18D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.ring(COLOR_VENOM_VIOLET, COLOR_ACID_LIME, 0.35F, 1.35F, 9),
                end.x, end.y, end.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
        serverLevel.playSound(null, target.blockPosition(), SoundEvents.ARROW_HIT, SoundSource.HOSTILE,
                1.0F, 1.4F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE,
                1.2F, 1.35F);
    }

    /** 硫火环：以 Boss 为圆心的环带伤害。 */
    private void fireRing() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(FIRE_RING_RADIUS),
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity))) {
            double distance = Math.sqrt(victim.distanceToSqr(this));
            if (distance < 2.0D || distance > FIRE_RING_RADIUS) {
                continue;
            }
            victim.hurt(serverLevel.damageSources().onFire(), FIRE_RING_DAMAGE);
            victim.igniteForSeconds(3.0F);
        }
        double cx = this.getX();
        double cy = this.getY() + 0.10D;
        double cz = this.getZ();
        // 硫火酸环：紫绿硫火酸爆 + 贴地高速硫火冲击环 + 多层紫绿硫焰与沸腾毒泡圆环
        VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                (float) FIRE_RING_RADIUS, 4.2F, 26,
                COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.44F, 36.0F);
        VfxNetwork.shockwave(serverLevel, cx, cy + 0.06D, cz,
                2.0F, (float) FIRE_RING_RADIUS, 1.75F, 18,
                COLOR_SULFUR_CHARTREUSE, COLOR_ROYAL_AMETHYST, 0.0F, 0.0F);
        for (int radius = 2; radius <= (int) FIRE_RING_RADIUS; radius += 2) {
            int pts = 16 + radius;
            SkillFx.ring(serverLevel,
                    TechParticleOptions.flame(COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.48F, 0.10F, 20, -0.025F),
                    cx, this.getY() + 0.45D, cz, radius, pts, 0.04D);
            if (radius % 4 == 0) {
                SkillFx.ring(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_ROYAL_AMETHYST, 0.36F, 0.80F, 22, -0.015F),
                        cx, this.getY() + 0.65D, cz, radius, 14, 0.03D);
            }
        }
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_SULFUR_CHARTREUSE, COLOR_VENOM_VIOLET, 0.40F, 0.08F, 20, 0.04F),
                cx, this.getY() + 1.2D, cz, 26, 6.0D, 0.8D, 6.0D, 0.16D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE,
                2.6F, 0.65F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE,
                2.2F, 0.72F);
    }

    /** 高压冲击波：半径 15、20 伤害。 */
    private void shockwave() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(SHOCKWAVE_RADIUS),
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity))) {
            victim.hurt(serverLevel.damageSources().mobAttack(this), SHOCKWAVE_DAMAGE);
            victim.push(0.0D, 1.2D, 0.0D);
        }
        double cx = this.getX();
        double cy = this.getY() + 0.12D;
        double cz = this.getZ();
        // 高压酸潮冲击波：半径 15 巨型紫绿酸爆 + 双重贴地高压波墙 + 剧毒酸滴/毒雾/生物电弧风暴
        VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                (float) SHOCKWAVE_RADIUS, 11.5F, 36,
                COLOR_VENOM_VIOLET, COLOR_ACID_LIME, 0.85F, 48.0F);
        VfxNetwork.shockwave(serverLevel, cx, cy + 0.08D, cz,
                1.5F, (float) SHOCKWAVE_RADIUS, 2.4F, 22,
                COLOR_ACID_LIME, COLOR_SULFUR_WHITE, 0.0F, 0.0F);
        VfxNetwork.shockwave(serverLevel, cx, cy + 0.20D, cz,
                0.8F, (float) SHOCKWAVE_RADIUS * 0.88F, 3.0F, 26,
                COLOR_VENOM_VIOLET, COLOR_ROYAL_AMETHYST, 0.0F, 0.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_VENOM_VIOLET, 0.56F, 0.10F, 28, 0.042F),
                cx, this.getY() + 1.8D, cz, 48, SHOCKWAVE_RADIUS * 0.52D, 1.4D, SHOCKWAVE_RADIUS * 0.52D, 0.24D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.acidBubble(COLOR_ROYAL_AMETHYST, COLOR_ACID_LIME, 0.44F, 0.98F, 30, -0.018F),
                cx, this.getY() + 1.4D, cz, 36, SHOCKWAVE_RADIUS * 0.56D, 1.2D, SHOCKWAVE_RADIUS * 0.56D, 0.14D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_ABYSS_PURPLE, 1.15F, 2.65F, 32, -0.010F),
                cx, this.getY() + 1.0D, cz, 28, SHOCKWAVE_RADIUS * 0.50D, 0.9D, SHOCKWAVE_RADIUS * 0.50D, 0.12D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.arc(COLOR_SULFUR_WHITE, COLOR_VENOM_VIOLET, 1.35F, 8),
                cx, this.getY() + 2.5D, cz, 18, SHOCKWAVE_RADIUS * 0.45D, 1.6D, SHOCKWAVE_RADIUS * 0.45D, 0.04D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 3.5F, 0.5F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.HOSTILE, 2.2F, 0.65F);
    }

    private void summonJellies() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        // WP-6.3：召唤上限 + 免掉落标记（防止拖时间把场地填满、也防止刷酸囊）
        this.summons.removeIf(id -> {
            net.minecraft.world.entity.Entity entity = serverLevel.getEntity(id);
            return entity == null || !entity.isAlive();
        });
        if (this.summons.size() >= MAX_SUMMONS) {
            return;
        }
        int count = Math.min(2, MAX_SUMMONS - this.summons.size());
        for (int i = 0; i < count; i++) {
            var jelly = ModEntities.ACID_JELLY.get().create(serverLevel);
            if (jelly == null) {
                continue;
            }
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double jx = this.getX() + Math.cos(angle) * 3.0D;
            double jy = this.getY() + 1.0D;
            double jz = this.getZ() + Math.sin(angle) * 3.0D;
            jelly.moveTo(jx, jy, jz, this.random.nextFloat() * 360.0F, 0.0F);
            jelly.addTag(SUMMON_TAG);
            serverLevel.addFreshEntity(jelly);
            this.summons.add(jelly.getUUID());
            // 每只酸潮水母破水浮现的紫绿酸液绽放
            VfxNetwork.acidBurst(serverLevel, jx, this.getY() + 0.1D, jz,
                    2.2F, 3.2F, 20, COLOR_ACID_EMERALD, COLOR_ROYAL_AMETHYST, 0.12F, 22.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.acidBubble(COLOR_ROYAL_AMETHYST, COLOR_ACID_LIME, 0.34F, 0.72F, 22, -0.015F),
                    jx, jy + 0.4D, jz, 14, 0.8D, 0.8D, 0.8D, 0.08D);
        }
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.HOSTILE,
                2.2F, 0.75F);
    }

    /** 同时存在的召唤物上限。 */
    private static final int MAX_SUMMONS = 4;
    /** 本场战斗召唤出来的水母 UUID。 */
    private final java.util.List<java.util.UUID> summons = new java.util.ArrayList<>();

    // ================================================================== 掉落
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        // 第 4.4 节：硫心未注册 → 用硫晶块代替；启明星战甲蓝图未注册 → 用启明星核代替
        this.spawnAtLocation(new ItemStack(com.suwako.northstarplanetaddon.venus.registry.ModBlocks.SULFUR_CRYSTAL_BLOCK.get().asItem(), 1));
        this.spawnAtLocation(new ItemStack(ModItems.APHRODITE_TEAR.get(), 1 + this.random.nextInt(2)));
        this.spawnAtLocation(new ItemStack(ModItems.PRE_CIVILIZATION_ALLOY.get(), 4 + this.random.nextInt(3)));
        this.spawnAtLocation(new ItemStack(ModItems.SULFUR_CRYSTAL.get(), 2 + this.random.nextInt(3)));
        // WP-6.3：首杀 100% 掉启明星核（原来只有 35% 概率，而 phosphoros_* 终局护甲全靠它，
        // 单人玩家可能要刷三次才凑得齐一套）。首杀标记落盘在 VenusWorldState。
        com.suwako.northstarplanetaddon.venus.world.VenusWorldState state =
                com.suwako.northstarplanetaddon.venus.world.VenusWorldState.get(level);
        boolean firstKill = !state.isAphroditeFirstKillDone();
        if (firstKill) {
            state.setAphroditeFirstKillDone(true);
        }
        if (firstKill || this.random.nextFloat() < 0.35F) {
            this.spawnAtLocation(new ItemStack(ModItems.PHOSPHOROS_CORE.get(), 1));
        }
    }

    // ================================================================== 持久化（WP-6.3）
    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("AphroditeCocooned", this.cocooned);
        tag.putFloat("AphroditeCocoonHealth", this.cocoonHealth);
        tag.putDouble("AphroditeAcidBaseY", this.acidBaseY);
        tag.putDouble("AphroditeAcidLevel", this.acidLevel);
        tag.putInt("AphroditeEnrageTicks", this.enrageTicks);
        tag.putInt("AphroditeCocoonTicks", this.cocoonTicks);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.cocooned = tag.getBoolean("AphroditeCocooned");
        this.cocoonHealth = tag.getFloat("AphroditeCocoonHealth");
        this.acidBaseY = tag.getDouble("AphroditeAcidBaseY");
        this.acidLevel = tag.getDouble("AphroditeAcidLevel");
        this.enrageTicks = tag.contains("AphroditeEnrageTicks")
                ? tag.getInt("AphroditeEnrageTicks") : ENRAGE_TICKS;
        this.cocoonTicks = tag.getInt("AphroditeCocoonTicks");
        // P3 不可能还在茧里：读档时一致性修正
        if (this.getPhase() >= 3) {
            this.cocooned = false;
            this.cocoonHealth = 0.0F;
        }
        this.entityData.set(DATA_COCOONED, this.cocooned);
        this.entityData.set(DATA_COCOON_HP, Math.max(0.0F, this.cocoonHealth));
        this.entityData.set(DATA_ACID_LEVEL, this.cocooned ? (float) this.acidLevel : 0.0F);
        this.entityData.set(DATA_ENRAGE_CRITICAL, this.getPhase() >= 3 && this.enrageTicks <= 600);
        this.syncPlateMask();
        this.refreshDimensions();
    }

    @Override
    public String debugLines() {
        return super.debugLines() + " aphrodite cocoon=" + this.cocooned
                + " cocoonHp=" + String.format("%.1f", this.cocoonHealth)
                + " acidLevel=" + String.format("%.2f", this.acidLevel)
                + " enrage=" + this.enrageTicks;
    }
}
