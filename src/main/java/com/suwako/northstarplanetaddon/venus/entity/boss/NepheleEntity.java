package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import com.suwako.northstarplanetaddon.BossActionController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 涅斐勒，云鲸（设计草案 4.2 节）。
 *
 * <table>
 *   <tr><th>项</th><th>值</th></tr>
 *   <tr><td>本体 HP</td><td>520</td></tr>
 *   <tr><td>护甲板</td><td>4 × 120</td></tr>
 *   <tr><td>阶段</td><td>100–60% 巡航 / 60–25% 雷云 / 25–0% 力竭</td></tr>
 *   <tr><td>弱点</td><td>背部 2 个气囊（P3 暴露）+ 尾部散热口（常驻）</td></tr>
 * </table>
 *
 * <p>招式：云爆弹（8 伤害 / 4 格圆）、尾扫（12 / 8 tick 前摇后大范围云浪扫击）、
 * 穿云俯冲（16 / 10 tick 连续滑翔穿云 20 格）、召唤云帆鳐（3 只）。
 * 全招式接入公共奇幻云朵 3D 特效与粒子体系，配合同步动作与前摇演出。</p>
 */
public class NepheleEntity extends AbstractBossEntity implements GeoEntity, BossActionController.Timed {

    // ------------------------------------------------------------------ 奇幻云朵主题配色
    public static final int COLOR_CLOUD_WHITE = 0xF5FAFF;
    public static final int COLOR_SKY_MIST = 0xCBEBFF;
    public static final int COLOR_AZURE_HALO = 0x7ED4FF;
    public static final int COLOR_AURORA_LAVENDER = 0xC6B8FF;
    public static final int COLOR_PEARL_PINK = 0xFFD9F2;
    public static final int COLOR_STAR_GOLD = 0xFFE59E;
    public static final int COLOR_STORM_INDIGO = 0x8E9EFF;
    public static final int COLOR_STORM_ARC = 0xFFF3C4;

    /** 云爆弹：8 伤害、4 格圆、冷却 5s、前摇 1.0s。 */
    private static final int CLOUD_BOMB_CD = 100;
    private static final int CLOUD_BOMB_WINDUP = 20;
    private static final double CLOUD_BOMB_RADIUS = 4.0D;
    private static final float CLOUD_BOMB_DAMAGE = 8.0F;

    /** 尾扫：12 伤害、8 tick 前摇蓄力后扫击、冷却 10s。 */
    private static final int TAIL_SWEEP_CD = 200;
    private static final int TAIL_SWEEP_WINDUP = 8;
    private static final float TAIL_SWEEP_DAMAGE = 12.0F;

    /** 召唤云帆鳐：3 只、冷却 20s。 */
    private static final int SUMMON_CD = 400;

    /** 俯冲：16 伤害、10 tick 连续穿云滑翔 20 格、冷却 30s、前摇 1.5s（仅 P2 之后）。 */
    private static final int DIVE_CD = 600;
    private static final int DIVE_WINDUP = 30;
    private static final int DIVE_SWOOP_TICKS = 10;
    private static final double DIVE_STEP_PER_TICK = 2.0D;
    private static final float DIVE_DAMAGE = 16.0F;

    /** 前摇招式类型。 */
    private static final int MOVE_BOMB = 0;
    private static final int MOVE_DIVE = 1;
    private static final int MOVE_SWEEP = 2;

    /** 4 块背甲在模型局部空间中的偏移（格，1 格 = 16 模型单位），用于碎甲定位特效。 */
    private static final Vec3[] PLATE_OFFSETS = {
            new Vec3(1.35D, 4.15D, -1.1D),
            new Vec3(-1.35D, 4.15D, -1.1D),
            new Vec3(1.3D, 4.0D, 0.4D),
            new Vec3(-1.3D, 4.0D, 0.4D)
    };

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_DORMANT = RawAnimation.begin().thenLoop("dormant");
    private static final RawAnimation ANIM_VULNERABLE = RawAnimation.begin().thenLoop("vulnerable");
    private static final RawAnimation ANIM_RECOVERING = RawAnimation.begin().thenLoop("recovering");
    private static final RawAnimation ANIM_NOVA = RawAnimation.begin().then("nova", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation ANIM_BOMB =
            RawAnimation.begin().then("cloud_burst", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DIVE =
            RawAnimation.begin().then("dive", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_SWEEP =
            RawAnimation.begin().then("tail_sweep", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_SUMMON =
            RawAnimation.begin().then("summon", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_PHASE =
            RawAnimation.begin().then("phase_transition", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_PLATE =
            RawAnimation.begin().then("plate_break", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 当前正在播放的一次性动作（同步给客户端，驱动动画控制器与骨骼特效）。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_BOMB = 1;
    public static final int ACTION_DIVE = 2;
    public static final int ACTION_SWEEP = 3;
    public static final int ACTION_SUMMON = 4;
    public static final int ACTION_PHASE = 5;
    public static final int ACTION_PLATE = 6;
    public static final int ACTION_AWAKEN = 7;
    public static final int ACTION_NOVA = 8;

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PLATE_MASK =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_WINDUP =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_DIVING =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private static final EntityDataAccessor<Long> ACTION_START =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> ACTION_LENGTH =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.INT);

    @Override
    public long actionStart() {
        return this.entityData.get(ACTION_START);
    }

    @Override
    public int actionDuration() {
        return getAction() == ACTION_NONE ? 0 : this.entityData.get(ACTION_LENGTH);
    }

    private static final RawAnimation ANIM_AWAKEN = RawAnimation.begin().thenPlay("awaken");

    private int cloudBombTicks = CLOUD_BOMB_CD;
    private int tailSweepTicks = TAIL_SWEEP_CD;
    private int summonTicks = SUMMON_CD;
    private int diveTicks = DIVE_CD;
    private int windupTicks;
    private int windupMove;
    private Vec3 diveDirection = Vec3.ZERO;
    /** 连续穿云俯冲剩余 tick（>0 时逐 tick 滑翔推进而非单帧瞬移）。 */
    private int diveActiveTicks;
    private Vec3 diveWakeAnchor = Vec3.ZERO;
    private final Set<UUID> diveHitIds = new HashSet<>();
    /** 云爆弹锁定的落点：在蓄力开始那一刻定格，玩家看着预警云阵还有机会走开（WP-6.3）。 */
    private Vec3 bombTarget = Vec3.ZERO;
    /** 召唤上场的云帆鳐（用于计算同时存在数）。 */
    private final List<UUID> summons = new ArrayList<>();
    /** 同时存在的召唤物上限。 */
    private static final int MAX_SUMMONS = 4;

    public NepheleEntity(EntityType<? extends NepheleEntity> type, Level level) {
        super(type, level, 0, 0.0F, BossEvent.BossBarColor.PURPLE);
        this.setNoGravity(true);
        this.moveControl = new FlyingMoveControl(this, 20, true);
    }

    @Override
    public boolean usesOrbitalCycle() {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(ACTION_START, 0L);
        builder.define(ACTION_LENGTH, 0);
        builder.define(DATA_PLATE_MASK, 0);
        builder.define(DATA_WINDUP, false);
        builder.define(DATA_DIVING, false);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.syncPlateMask();
    }

    /** 当前正在播放的一次性动作 ID（客户端可读）。 */
    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    /** 已打碎的护甲板位掩码（bit i = plate_{i+1}）。 */
    public int getPlateMask() {
        return this.entityData.get(DATA_PLATE_MASK);
    }

    /** 客户端可读的前摇蓄力状态。 */
    public boolean isWindingUp() {
        return this.entityData.get(DATA_WINDUP);
    }

    /** 客户端可读的穿云俯冲滑翔状态。 */
    public boolean isDivingSynced() {
        return this.entityData.get(DATA_DIVING);
    }

    // Orbital bosses bypass the old armor HP pool. Shed the two pairs as visual phase cues.
    private static int phaseMask(int phase) {
        return phase >= 3 ? 15 : phase == 2 ? 3 : 0;
    }

    private void syncPlateMask() {
        int mask = phaseMask(getPhase());
        for (int i = 0; i < this.getPlateCount(); i++) {
            if (this.getPlateHp(i) <= 1.0E-4F) {
                mask |= (1 << i);
            }
        }
        this.entityData.set(DATA_PLATE_MASK, mask);
    }

    // ------------------------------------------------------------------ GeckoLib 动画接线
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器（多控制器会抢骨骼，见 minecraft-geckolib-animation-delivery §3）
        controllers.add(new BossActionController<>(this, this::mainController));
    }

    /** 优先级：死亡 > 一次性动作 > 阶段循环（P1 用 idle，P2 起用 fly）。 */
    private PlayState mainController(AnimationState<NepheleEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        if (isDormant()) {
            state.getController().setAnimationSpeed(1).setAnimation(ANIM_DORMANT);
            return PlayState.CONTINUE;
        }
        RawAnimation action = switch (this.entityData.get(DATA_ACTION)) {
            case ACTION_AWAKEN -> ANIM_AWAKEN;
            case ACTION_BOMB -> ANIM_BOMB;
            case ACTION_DIVE -> ANIM_DIVE;
            case ACTION_SWEEP -> ANIM_SWEEP;
            case ACTION_SUMMON -> ANIM_SUMMON;
            case ACTION_PHASE -> ANIM_PHASE;
            case ACTION_PLATE -> ANIM_PLATE;
            case ACTION_NOVA -> ANIM_NOVA;
            default -> null;
        };
        if (getOrbitalCycleState() == OrbitalCycleState.RECOVERING) {
            action = ANIM_RECOVERING;
        } else if (getOrbitalCycleState() == OrbitalCycleState.VULNERABLE && action == null) {
            action = ANIM_VULNERABLE;
        }
        if (getOrbitalCycleState() == OrbitalCycleState.NOVA_CAST) action = ANIM_NOVA;
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        boolean flying = walkAnimation.speed(state.getPartialTick()) > 0.04F
                || position().distanceToSqr(xo, yo, zo) > 0.0004;
        state.getController().setAnimationSpeed(1.0D).setAnimation(flying ? ANIM_FLY : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作：只走服务端，实体数据自动同步到客户端。 */
    private void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.entityData.set(ACTION_START, level().getGameTime());
            this.entityData.set(ACTION_LENGTH, ticks);
        }
    }

    @Override
    public void wakeUp(Player player) {
        boolean waking = isDormant();
        super.wakeUp(player);
        if (waking && !isDormant()) beginEmergence();
    }

    public void beginEmergence() {
        if (level() instanceof ServerLevel server) {
            playAction(ACTION_AWAKEN, 46);
            VfxNetwork.cloudSigil(server, getX(), getY() + 0.1, getZ(), 7, 8, 29,
                    COLOR_SKY_MIST, COLOR_AZURE_HALO);
        }
    }

    @Override
    protected void onPhaseChanged(int from, int to) {
        super.onPhaseChanged(from, to);
        // 打断未完成的俯冲，避免换阶段无敌期仍往前冲
        this.diveActiveTicks = 0;
        this.entityData.set(DATA_DIVING, false);
        this.windupTicks = 0;
        this.entityData.set(DATA_WINDUP, false);
        // 换阶段 30 tick 无敌演出 = 光环分裂（P2 雷云）/ 气囊外露（P3 力竭）
        this.playAction(ACTION_PHASE, 30);
        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY() + 2.4D;
            double cz = this.getZ();
            boolean toStorm = (to == 2);
            int primary = toStorm ? COLOR_STORM_INDIGO : COLOR_AURORA_LAVENDER;
            int accent = toStorm ? COLOR_STORM_ARC : COLOR_PEARL_PINK;
            VfxNetwork.cloudBurst(serverLevel, cx, cy, cz,
                    toStorm ? 8.5F : 9.2F, toStorm ? 9.0F : 8.5F,
                    toStorm ? 34 : 38, primary, accent, 0.62F, 48.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, primary, 0.95F, 2.25F, 32, -0.014F),
                    cx, cy, cz, 42, 3.2D, 1.8D, 3.2D, 0.14D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STAR_GOLD, accent, 0.36F, 0.05F, 28, -0.008F),
                    cx, cy + 0.8D, cz, 32, 3.6D, 2.2D, 3.6D, 0.12D);
            if (toStorm) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.arc(COLOR_STORM_ARC, COLOR_STORM_INDIGO, 1.25F, 8),
                        cx, cy + 0.6D, cz, 16, 3.4D, 1.6D, 3.4D, 0.04D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                        SoundSource.HOSTILE, 2.2F, 1.15F);
            } else {
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.HOSTILE, 2.8F, 0.72F);
            }
        }
    }

    @Override
    protected void onOverloadTriggered() {
        super.onOverloadTriggered();
        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY() + 2.4D;
            double cz = this.getZ();
            VfxNetwork.cloudBurst(serverLevel, cx, cy, cz,
                    5.8F, 4.2F, 24, COLOR_AZURE_HALO, COLOR_STAR_GOLD, 0.36F, 36.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(0xFFFFFF, COLOR_STAR_GOLD, 0.34F, 0.05F, 24, -0.008F),
                    cx, cy, cz, 26, 2.8D, 1.6D, 2.8D, 0.12D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_AZURE_HALO, 0.72F, 1.65F, 24, -0.015F),
                    cx, cy, cz, 22, 2.6D, 1.4D, 2.6D, 0.10D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.HOSTILE, 2.4F, 1.25F);
        }
    }

    @Override
    protected void onPlateBroken(int index) {
        super.onPlateBroken(index);
        this.syncPlateMask();
        // 单块云晶背甲碎裂：受击后仰 + 对应 plate 骨隐藏 + 云晶爆散
        this.playAction(ACTION_PLATE, 12);
        emitPlateBreak(index);
    }

    private void emitPlateBreak(int index) {
        if (this.level() instanceof ServerLevel serverLevel) {
            Vec3 local = (index >= 0 && index < PLATE_OFFSETS.length)
                    ? PLATE_OFFSETS[index] : new Vec3(0.0D, 3.8D, 0.0D);
            Vec3 pos = this.localToWorld(local);
            VfxNetwork.cloudBurst(serverLevel, pos.x, pos.y, pos.z,
                    2.8F, 1.8F, 18, COLOR_SKY_MIST, COLOR_CLOUD_WHITE, 0.28F, 28.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.snowflake(0xFFFFFF, COLOR_AZURE_HALO, 0.32F, 0.05F, 22, 0.02F),
                    pos.x, pos.y, pos.z, 24, 1.4D, 0.8D, 1.4D, 0.14D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_SKY_MIST, 0.58F, 1.35F, 22, -0.012F),
                    pos.x, pos.y, pos.z, 16, 1.2D, 0.6D, 1.2D, 0.10D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STAR_GOLD, COLOR_AZURE_HALO, 0.26F, 0.04F, 18, 0.0F),
                    pos.x, pos.y, pos.z, 12, 1.1D, 0.7D, 1.1D, 0.12D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE,
                    2.2F, 0.78F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE,
                    2.0F, 1.1F);
        }
    }

    private Vec3 localToWorld(Vec3 local) {
        double yaw = Math.toRadians(this.yBodyRot);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        return this.position().add(
                -local.x * cos + local.z * sin,
                local.y,
                -local.x * sin - local.z * cos);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes()
                .add(Attributes.MAX_HEALTH, 520.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.FLYING_SPEED, 0.35D)
                // WP-6.3：ARMOR 归 0，减伤只由 BossDamagePipeline 的固定 20% 负责（消除双重减免）
                .add(Attributes.ARMOR, 0.0D);
    }

    @Override
    protected float[] phaseThresholds() {
        // 60% / 25%（4.2 节阶段表）
        return new float[]{0.60F, 0.25F};
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomFlyingGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 48.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 轨道四态循环（规格书 §3.2）
    @Override
    protected void onEnterRecoveringState() {
        this.diveActiveTicks = 0;
        this.entityData.set(DATA_DIVING, false);
        this.windupTicks = 0;
        this.entityData.set(DATA_WINDUP, false);
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.cloudSigil(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                    6.0F, 5.5F, 60, COLOR_SKY_MIST, COLOR_AZURE_HALO);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.HOSTILE, 2.4F, 0.85F);
        }
    }

    @Override
    protected void tickRecoveringState() {
        this.getNavigation().stop();
        // 主动降落至目标上方 1~2 格高度悬停吸云回血（规格书 §3.2）
        LivingEntity target = this.getTarget();
        double desiredY;
        if (target != null && target.isAlive()) {
            desiredY = target.getY() + 1.5D;
        } else {
            desiredY = this.findSurfaceY(this.getX(), this.getY(), this.getZ()) + 1.5D;
        }
        double dy = desiredY - this.getY();
        double vy = Math.abs(dy) > 0.15D ? Mth.clamp(dy * 0.22D, -0.42D, 0.42D) : 0.0D;
        this.setDeltaMovement(0.0D, vy, 0.0D);

        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 12 == 0) {
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_AZURE_HALO, 0.72F, 1.55F, 22, -0.014F),
                    this.getX(), this.getY() + 1.8D, this.getZ(), 14, 2.8D, 1.2D, 2.8D, 0.06D);
        }
    }

    @Override
    protected void tickVulnerableState() {
        this.getNavigation().stop();
        this.setDeltaMovement(this.getDeltaMovement().scale(0.8D));
    }

    @Override
    protected void onOrbitalInterrupted(@javax.annotation.Nullable OrbitalPiercerEntity piercer, boolean byOrbitalPiercer) {
        this.diveActiveTicks = 0;
        this.entityData.set(DATA_DIVING, false);
        this.windupTicks = 0;
        this.entityData.set(DATA_WINDUP, false);
        this.playAction(ACTION_PLATE, 12);
    }

    @Override
    protected void onEnterNovaCastState() {
        this.diveActiveTicks = 0;
        this.entityData.set(DATA_DIVING, false);
        this.windupTicks = 0;
        this.entityData.set(DATA_WINDUP, false);
        int windup = PhosphorosConfig.ORBITAL_NOVA_WINDUP_TICKS.get();
        this.playAction(ACTION_NOVA, windup);
        if (this.level() instanceof ServerLevel serverLevel) {
            // 《雷云音爆》3s 蓄力预警
            VfxNetwork.cloudSigil(serverLevel, this.getX(), this.getY() + 0.12D, this.getZ(),
                    18.0F, 10.0F, windup, COLOR_STORM_INDIGO, COLOR_STORM_ARC);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.HOSTILE, 3.0F, 0.85F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE,
                    SoundSource.HOSTILE, 2.6F, 0.90F);
        }
    }

    @Override
    protected void tickNovaCastState() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 6 == 0) {
            SkillFx.ring(serverLevel,
                    TechParticleOptions.arc(COLOR_STORM_ARC, COLOR_STORM_INDIGO, 1.10F, 8),
                    this.getX(), this.getY() + 1.6D, this.getZ(), 12.0D, 20, 0.03D);
        }
    }

    @Override
    protected float getOrbitalNovaDamage() {
        return 22.0F;
    }

    @Override
    protected void onOrbitalNovaDetonate(ServerLevel serverLevel) {
        double cx = this.getX();
        double cy = this.getY() + 1.8D;
        double cz = this.getZ();
        // 《雷云音爆》全向紫蓝雷暴气浪
        VfxNetwork.cloudBurst(serverLevel, cx, cy, cz,
                22.0F, 14.0F, 40, COLOR_STORM_INDIGO, COLOR_STORM_ARC, 1.05F, 56.0F);
        VfxNetwork.shockwave(serverLevel, cx, this.getY() + 0.2D, cz,
                1.5F, (float) NOVA_DAMAGE_RADIUS, 3.0F, 26,
                COLOR_STORM_INDIGO, COLOR_CLOUD_WHITE, 0.0F, 0.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.arc(COLOR_STORM_ARC, COLOR_AURORA_LAVENDER, 1.35F, 10),
                cx, cy, cz, 36, 8.0D, 3.0D, 8.0D, 0.06D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.HOSTILE, 4.0F, 0.72F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.HOSTILE, 3.4F, 0.85F);
    }

    private double findSurfaceY(double x, double startY, double z) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(startY), Mth.floor(z));
        int minY = this.level().getMinBuildHeight();
        for (int dy = 0; dy < 24 && cursor.getY() > minY; dy++) {
            if (!this.level().getBlockState(cursor).getCollisionShape(this.level(), cursor).isEmpty()) {
                return cursor.getY() + 1.0D;
            }
            cursor.move(0, -1, 0);
        }
        return Math.max(minY + 4.0D, startY - 4.0D);
    }

    @Override
    protected void tickBossAi() {
        if (getAction() == ACTION_AWAKEN) {
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            if (level() instanceof ServerLevel server && server.getGameTime() - actionStart() == 29) {
                VfxNetwork.cloudBurst(server, getX(), getY() + 2, getZ(), 8, 7, 28,
                        COLOR_AZURE_HALO, COLOR_CLOUD_WHITE, 0.45F, 36);
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2.5F, 0.6F);
            }
            return;
        }
        // 正在连续穿云俯冲中：优先推进滑翔轨迹
        if (this.diveActiveTicks > 0) {
            this.tickActiveDive();
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            if (this.windupTicks > 0) {
                this.windupTicks = 0;
                this.entityData.set(DATA_WINDUP, false);
            }
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        // -------------------------------------------------- 前摇中：悬停蓄力
        if (this.windupTicks > 0) {
            this.windupTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.8D));
            this.tickWindupFx();
            if (this.windupTicks == 0) {
                this.entityData.set(DATA_WINDUP, false);
                this.executeWindup(target);
            }
            return;
        }

        // -------------------------------------------------- 巡航：悬停在目标上方 5 格
        Vec3 desired = target.position().add(0.0D, 5.0D, 0.0D);
        Vec3 delta = desired.subtract(this.position());
        if (delta.lengthSqr() > 9.0D) {
            this.setDeltaMovement(this.getDeltaMovement().add(delta.normalize().scale(0.06D)));
        }
        this.setDeltaMovement(this.getDeltaMovement().scale(0.94D));

        if (this.cloudBombTicks > 0) {
            this.cloudBombTicks--;
        }
        if (this.diveTicks > 0) {
            this.diveTicks--;
        }
        if (this.tailSweepTicks > 0) {
            this.tailSweepTicks--;
        }
        if (this.summonTicks > 0) {
            this.summonTicks--;
        }

        // Let a strike's recoil finish before selecting another attack.
        if (getAction() == ACTION_SUMMON && level().getGameTime() - actionStart() == 14) {
            summonRays();
        }
        if (getAction() != ACTION_NONE) return;
        if (this.cloudBombTicks <= 0) {
            this.cloudBombTicks = CLOUD_BOMB_CD;
            this.startWindup(target, CLOUD_BOMB_WINDUP, MOVE_BOMB);
        } else if (this.diveTicks <= 0 && this.getPhase() >= 2) {
            this.diveTicks = DIVE_CD;
            Vec3 toTarget = target.position().add(0.0D, 1.0D, 0.0D).subtract(this.position());
            this.diveDirection = toTarget.lengthSqr() > 1.0E-4D ? toTarget.normalize() : this.getLookAngle();
            this.startWindup(target, DIVE_WINDUP, MOVE_DIVE);
        } else if (this.tailSweepTicks <= 0 && this.distanceToSqr(target) < 225.0D) {
            this.tailSweepTicks = TAIL_SWEEP_CD;
            this.startWindup(target, TAIL_SWEEP_WINDUP, MOVE_SWEEP);
        } else if (this.summonTicks <= 0) {
            this.summonTicks = SUMMON_CD;
            this.playAction(ACTION_SUMMON, 22);
        }
    }

    private void tickWindupFx() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        // 云爆弹蓄力期间每 5 tick 在锁定落点升起轻盈云团与闪烁星尘（主 3D 云阵已由 startWindup 派发）
        if (this.windupMove == MOVE_BOMB && this.windupTicks % 5 == 0) {
            double progress = 1.0D - (this.windupTicks / (double) CLOUD_BOMB_WINDUP);
            double ringR = Math.max(0.8D, CLOUD_BOMB_RADIUS * (1.0D - progress * 0.65D));
            SkillFx.ring(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_SKY_MIST, 0.48F, 0.92F, 14, -0.012F),
                    this.bombTarget.x, this.bombTarget.y + 0.15D, this.bombTarget.z,
                    ringR, 14, 0.02D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STAR_GOLD, COLOR_AZURE_HALO, 0.24F, 0.04F, 14, -0.01F),
                    this.bombTarget.x, this.bombTarget.y + 0.35D, this.bombTarget.z,
                    5, ringR * 0.45D, 0.25D, ringR * 0.45D, 0.03D);
        } else if (this.windupMove == MOVE_DIVE && this.windupTicks % 6 == 0) {
            // 穿云俯冲前摇：在航向前方凝聚星云气流微粒
            Vec3 ahead = this.position().add(0.0D, 2.2D, 0.0D).add(this.diveDirection.scale(4.5D));
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE,
                            this.getPhase() >= 2 ? COLOR_STORM_INDIGO : COLOR_AZURE_HALO,
                            0.55F, 1.15F, 14, -0.008F),
                    ahead.x, ahead.y, ahead.z, 6, 1.2D, 0.9D, 1.2D, 0.05D);
        }
    }

    private void startWindup(LivingEntity target, int ticks, int move) {
        this.windupTicks = ticks;
        this.windupMove = move;
        this.entityData.set(DATA_WINDUP, true);

        int actionId;
        int animTicks;
        if (move == MOVE_BOMB) {
            // 蓄力一开始就把落点定死：预警云阵画在哪里，云爆弹就落在哪里
            this.bombTarget = target.position();
            actionId = ACTION_BOMB;
            animTicks = CLOUD_BOMB_WINDUP + 6; // 26 tick = 1.3s 完整播完吸气+喷爆+回弹
        } else if (move == MOVE_DIVE) {
            actionId = ACTION_DIVE;
            animTicks = DIVE_WINDUP + DIVE_SWOOP_TICKS + 4; // 44 tick = 2.2s 完整播完抬首+穿云俯冲+拉起
        } else {
            actionId = ACTION_SWEEP;
            animTicks = 18; // 0.9s 完整播完蓄尾+大甩尾+回位
        }
        this.playAction(actionId, animTicks);

        if (this.level() instanceof ServerLevel serverLevel) {
            boolean storm = this.getPhase() >= 2;
            if (move == MOVE_BOMB) {
                VfxNetwork.cloudSigil(serverLevel,
                        this.bombTarget.x, this.bombTarget.y + 0.05D, this.bombTarget.z,
                        (float) CLOUD_BOMB_RADIUS, 5.2F, CLOUD_BOMB_WINDUP + 2,
                        storm ? COLOR_AURORA_LAVENDER : COLOR_SKY_MIST,
                        storm ? COLOR_STORM_ARC : COLOR_AZURE_HALO);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE,
                        2.0F, 0.72F);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE,
                        1.6F, 1.15F);
            } else if (move == MOVE_DIVE) {
                Vec3 beaconPos = this.position().add(0.0D, 2.2D, 0.0D).add(this.diveDirection.scale(4.0D));
                VfxNetwork.cloudSigil(serverLevel,
                        beaconPos.x, beaconPos.y, beaconPos.z,
                        3.6F, 0.0F, DIVE_WINDUP,
                        COLOR_STORM_INDIGO, COLOR_STORM_ARC);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE,
                        2.6F, 0.56F);
            } else {
                // 尾扫前摇：尾部卷起一团云雾与轻风啸音
                Vec3 tailPos = this.localToWorld(new Vec3(0.0D, 1.9D, 4.2D));
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_AZURE_HALO, 0.55F, 1.15F, 12, 0.0F),
                        tailPos.x, tailPos.y, tailPos.z, 10, 1.1D, 0.6D, 1.1D, 0.06D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE,
                        2.2F, 0.68F);
            }
        }
    }

    private void executeWindup(LivingEntity target) {
        if (this.windupMove == MOVE_BOMB) {
            this.cloudBomb(target);
        } else if (this.windupMove == MOVE_DIVE) {
            this.beginDiveSwoop();
        } else {
            this.executeTailSweep(target);
        }
    }

    /** 云爆弹：落点 4 格圆内 8 点伤害。落点是蓄力开始那一刻锁定的 {@link #bombTarget}。 */
    private void cloudBomb(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 center = this.bombTarget;
        AABB area = new AABB(center.add(-CLOUD_BOMB_RADIUS, -2.0D, -CLOUD_BOMB_RADIUS),
                center.add(CLOUD_BOMB_RADIUS, 2.5D, CLOUD_BOMB_RADIUS));
        List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                entity -> !(entity instanceof AbstractBossEntity));
        for (LivingEntity victim : victims) {
            victim.hurt(serverLevel.damageSources().mobAttack(this), CLOUD_BOMB_DAMAGE);
        }

        boolean storm = this.getPhase() >= 2;
        int primary = storm ? COLOR_AURORA_LAVENDER : COLOR_SKY_MIST;
        int accent = storm ? COLOR_STORM_ARC : COLOR_AZURE_HALO;

        // 3D 奇幻积云绽放 + 镜头震动
        VfxNetwork.cloudBurst(serverLevel, center.x, center.y + 0.08D, center.z,
                (float) CLOUD_BOMB_RADIUS * 1.15F, 5.2F, 26, primary, accent, 0.42F, 34.0F);
        // 蓬松奇幻云团与闪烁星辉在落点翻涌扩散
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.cloud(COLOR_CLOUD_WHITE, primary, 0.85F, 2.10F, 26, -0.014F),
                center.x, center.y + 0.6D, center.z, 34, 2.2D, 1.1D, 2.2D, 0.14D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.star(COLOR_STAR_GOLD, accent, 0.30F, 0.04F, 22, -0.008F),
                center.x, center.y + 0.8D, center.z, 22, 2.4D, 1.4D, 2.4D, 0.12D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.snowflake(0xFFFFFF, COLOR_SKY_MIST, 0.24F, 0.04F, 22, 0.006F),
                center.x, center.y + 0.5D, center.z, 16, 2.0D, 0.9D, 2.0D, 0.08D);
        if (storm) {
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.arc(COLOR_STORM_ARC, COLOR_STORM_INDIGO, 0.95F, 7),
                    center.x, center.y + 1.0D, center.z, 10, 2.0D, 1.2D, 2.0D, 0.03D);
        }

        serverLevel.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.6F, 1.12F);
        serverLevel.playSound(null, center.x, center.y, center.z,
                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 2.8F, 0.78F);
    }

    /** 尾扫结算：8 tick 蓄力后挥尾掀起大片奇幻云浪与星辉风暴。 */
    private void executeTailSweep(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 behind = this.localToWorld(new Vec3(0, 0, 3));
        AABB sweepBox = new AABB(behind.add(-6.5D, -3.5D, -6.5D), behind.add(6.5D, 4.0D, 6.5D));
        List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, sweepBox,
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity));
        for (LivingEntity victim : victims) {
            if (victim.position().distanceToSqr(behind) < 64.0D) {
                victim.hurt(serverLevel.damageSources().mobAttack(this), TAIL_SWEEP_DAMAGE);
                Vec3 push = victim.position().subtract(this.position());
                Vec3 horiz = new Vec3(push.x, 0.0D, push.z);
                Vec3 dir = horiz.lengthSqr() > 1.0E-4D ? horiz.normalize() : this.getLookAngle().scale(-1.0D);
                victim.push(dir.x * 1.45D, 0.45D, dir.z * 1.45D);
            }
        }

        // 在鲸尾位置释放 165° 宽幅奇幻云浪弧光
        Vec3 arcOrigin = this.position().add(0.0D, 2.0D, 0.0D);
        float sweepYaw = Mth.wrapDegrees(this.yBodyRot + 180.0F);
        boolean storm = this.getPhase() >= 2;
        VfxNetwork.cloudGaleArc(serverLevel, arcOrigin.x, arcOrigin.y, arcOrigin.z,
                sweepYaw, 6.8F, 165.0F, 16,
                storm ? COLOR_AURORA_LAVENDER : COLOR_CLOUD_WHITE,
                storm ? COLOR_STORM_ARC : COLOR_AZURE_HALO,
                0.34F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_SKY_MIST, 0.72F, 1.75F, 20, -0.010F),
                behind.x, behind.y + 1.8D, behind.z, 24, 3.2D, 1.1D, 3.2D, 0.16D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.star(COLOR_STAR_GOLD, COLOR_AZURE_HALO, 0.28F, 0.04F, 18, 0.0F),
                behind.x, behind.y + 1.9D, behind.z, 16, 3.0D, 1.0D, 3.0D, 0.14D);

        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.HOSTILE, 2.6F, 0.65F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE,
                1.8F, 0.72F);
    }

    /**
     * 启动穿云俯冲（连续 10 tick 高速滑翔，取代旧版 1 帧瞬移 20 格）。
     */
    private void beginDiveSwoop() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.diveDirection.lengthSqr() <= 1.0E-4D) {
            this.diveDirection = this.getLookAngle().normalize();
        } else {
            this.diveDirection = this.diveDirection.normalize();
        }
        this.diveActiveTicks = DIVE_SWOOP_TICKS;
        this.diveWakeAnchor = this.position().add(0.0D, 2.2D, 0.0D);
        this.diveHitIds.clear();
        this.entityData.set(DATA_DIVING, true);

        // 起冲瞬间的云爆破浪
        VfxNetwork.cloudBurst(serverLevel, this.getX(), this.getY() + 2.2D, this.getZ(),
                4.2F, 2.6F, 18, COLOR_STORM_INDIGO, COLOR_CLOUD_WHITE, 0.30F, 30.0F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP, SoundSource.HOSTILE,
                3.0F, 0.62F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.HOSTILE, 2.4F, 0.72F);
    }

    /**
     * 穿云俯冲逐 tick 推进：按 0.5 格步进做防穿墙碰撞检测，沿滑翔路径结算一次性伤害，
     * 并周期性铺开 3D 穿云流光云轨与音爆云环。
     */
    private void tickActiveDive() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 start = this.position();
        Vec3 end = start;
        boolean blocked = false;
        int subSteps = 4; // 4 × 0.5 = 2.0 格/tick
        double stepLen = DIVE_STEP_PER_TICK / subSteps;
        for (int s = 0; s < subSteps; s++) {
            Vec3 candidate = end.add(this.diveDirection.scale(stepLen));
            if (candidate.y <= serverLevel.getMinBuildHeight() + 3.0D
                    || candidate.y >= serverLevel.getMaxBuildHeight() - 3.0D) {
                blocked = true;
                break;
            }
            AABB box = this.getBoundingBox().move(candidate.subtract(start));
            if (!serverLevel.noCollision(this, box)) {
                blocked = true;
                break;
            }
            end = candidate;
        }

        // 沿本 tick 扫过体积结算一次性穿云撞击伤害
        AABB path = this.getBoundingBox()
                .expandTowards(end.subtract(start))
                .inflate(2.0D);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, path,
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity))) {
            if (this.diveHitIds.add(victim.getUUID())) {
                victim.hurt(serverLevel.damageSources().mobAttack(this), DIVE_DAMAGE);
                victim.push(this.diveDirection.x * 1.1D, 0.52D, this.diveDirection.z * 1.1D);
            }
        }

        this.setPos(end.x, end.y, end.z);
        this.setDeltaMovement(Vec3.ZERO);
        this.diveActiveTicks--;

        // 每 2 tick 或结束帧铺设一段 3D 穿云云轨 + 翻涌云团
        Vec3 centerNow = end.add(0.0D, 2.2D, 0.0D);
        if (this.diveActiveTicks % 2 == 0 || blocked || this.diveActiveTicks <= 0) {
            if (centerNow.distanceToSqr(this.diveWakeAnchor) > 0.25D) {
                VfxNetwork.cloudWake(serverLevel,
                        this.diveWakeAnchor.x, this.diveWakeAnchor.y, this.diveWakeAnchor.z,
                        centerNow.x, centerNow.y, centerNow.z,
                        18, COLOR_CLOUD_WHITE, COLOR_AURORA_LAVENDER);
                this.diveWakeAnchor = centerNow;
            }
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_SKY_MIST, 0.80F, 1.85F, 22, -0.010F),
                    centerNow.x, centerNow.y, centerNow.z, 10, 1.6D, 1.1D, 1.6D, 0.08D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STORM_ARC, COLOR_AZURE_HALO, 0.28F, 0.04F, 18, 0.0F),
                    centerNow.x, centerNow.y, centerNow.z, 8, 1.8D, 1.2D, 1.8D, 0.10D);
        }

        if (blocked || this.diveActiveTicks <= 0) {
            this.diveActiveTicks = 0;
            this.entityData.set(DATA_DIVING, false);
            // 俯冲收尾：绽放一大朵穿云水花云爆 + 震屏
            VfxNetwork.cloudBurst(serverLevel, centerNow.x, centerNow.y - 0.6D, centerNow.z,
                    4.8F, 3.6F, 22, COLOR_SKY_MIST, COLOR_AURORA_LAVENDER, 0.46F, 36.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_AURORA_LAVENDER, 0.90F, 2.20F, 26, -0.012F),
                    centerNow.x, centerNow.y, centerNow.z, 26, 2.4D, 1.4D, 2.4D, 0.14D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                    SoundSource.HOSTILE, 2.8F, 0.62F);
        }
    }

    /** 召唤 3 只云帆鳐（第 2.4 节「枪械清场」职责的靶子），带同时存在数上限。 */
    private void summonRays() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        int alive = 0;
        for (UUID id : this.summons) {
            Entity entity = serverLevel.getEntity(id);
            if (entity != null && entity.isAlive()) {
                alive++;
            }
        }
        this.summons.removeIf(id -> {
            Entity entity = serverLevel.getEntity(id);
            return entity == null || !entity.isAlive();
        });
        if (alive >= MAX_SUMMONS) {
            return;
        }
        int count = Math.min(3, MAX_SUMMONS - alive);
        double baseAngle = this.random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < count; i++) {
            var ray = ModEntities.CLOUD_RAY.get().create(serverLevel);
            if (ray == null) {
                continue;
            }
            double angle = baseAngle + i * (Math.PI * 2.0D / Math.max(1, count));
            double rx = this.getX() + Math.cos(angle) * 4.2D;
            double ry = this.getY() - 0.6D;
            double rz = this.getZ() + Math.sin(angle) * 4.2D;
            ray.moveTo(rx, ry, rz, this.random.nextFloat() * 360.0F, 0.0F);
            // 召唤物打不死也刷不完：标记为「召唤」，死亡不掉落（见 CloudRayEntity#shouldDropLoot）
            ray.addTag(SUMMON_TAG);
            serverLevel.addFreshEntity(ray);
            this.summons.add(ray.getUUID());

            // 每只云帆鳐的召唤云门法阵与星云粒子
            VfxNetwork.cloudSigil(serverLevel, rx, ry - 0.3D, rz,
                    2.2F, 3.0F, 24, COLOR_SKY_MIST, COLOR_PEARL_PINK);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_AURORA_LAVENDER, 0.62F, 1.45F, 22, -0.012F),
                    rx, ry, rz, 12, 0.9D, 0.5D, 0.9D, 0.06D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STAR_GOLD, COLOR_PEARL_PINK, 0.24F, 0.04F, 20, -0.008F),
                    rx, ry + 0.3D, rz, 10, 1.0D, 0.7D, 1.0D, 0.06D);
        }

        // 云鲸本体周身释放吟唱云环
        VfxNetwork.cloudBurst(serverLevel, this.getX(), this.getY() + 2.8D, this.getZ(),
                4.6F, 2.4F, 22, COLOR_CLOUD_WHITE, COLOR_PEARL_PINK, 0.16F, 28.0F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE,
                2.6F, 0.92F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE,
                2.0F, 1.15F);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        // 第 4.2 节掉落表（首杀特殊掉落由 M4 的进度 / 纪事系统接上）
        this.spawnAtLocation(new ItemStack(ModItems.WHALE_BONE.get(), 2 + this.random.nextInt(3)));
        this.spawnAtLocation(new ItemStack(ModItems.CLOUD_SAIL_MEMBRANE.get(), 2 + this.random.nextInt(2)));
        this.spawnAtLocation(new ItemStack(ModItems.CLOUD_MAP_FRAGMENT.get(), 1));
        if (this.random.nextFloat() < 0.25F) {
            this.spawnAtLocation(new ItemStack(ModItems.AEROSTAT_CORE.get(), 1));
        }
        this.spawnAtLocation(new ItemStack(
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_CLOUD_WHALE_SOUL.get(), 1));
    }

    /**
     * 击杀涅斐勒 = 解锁「穿云下潜到金星地表」的权限（WP-6.4）。
     *
     * <p>标记落在 {@link VenusWorldState}
     * （主世界 SavedData），跨重启保留；没有它，玩家一重启就会被云海重新截留，等于进度清零。</p>
     */
    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
            this.diveActiveTicks = 0;
            this.entityData.set(DATA_DIVING, false);
            this.entityData.set(DATA_WINDUP, false);

            // 化作漫天奇幻星云消散的终幕演出
            double cx = this.getX();
            double cy = this.getY() + 2.4D;
            double cz = this.getZ();
            VfxNetwork.cloudBurst(serverLevel, cx, cy, cz,
                    10.5F, 11.0F, 48, COLOR_CLOUD_WHITE, COLOR_AURORA_LAVENDER, 0.65F, 56.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.cloud(COLOR_CLOUD_WHITE, COLOR_SKY_MIST, 1.15F, 2.65F, 44, -0.018F),
                    cx, cy, cz, 56, 3.8D, 2.2D, 3.8D, 0.16D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(COLOR_STAR_GOLD, COLOR_PEARL_PINK, 0.42F, 0.06F, 40, -0.012F),
                    cx, cy + 0.6D, cz, 44, 4.2D, 2.6D, 4.2D, 0.14D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.HOSTILE, 3.0F, 0.65F);

            VenusWorldState state = VenusWorldState.get(serverLevel);
            if (!state.isNepheleDefeated()) {
                state.setNepheleDefeated(true);
                serverLevel.players().forEach(player -> player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                        "message.northstar_planet_addon.venus_surface_unlocked")
                                .withStyle(net.minecraft.ChatFormatting.AQUA), false));
            }
        }
        super.die(source);
    }

    @Override
    protected float getSoundVolume() {
        return 3.0F;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    /** 云海生物不该掉进虚空（第 5 章生成规则补充）。 */
    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide) {
            if (getAction() == ACTION_PHASE && level().getGameTime() - actionStart() == 16) {
                int before = getPlateMask();
                syncPlateMask();
                int shattered = getPlateMask() & ~before;
                for (int i = 0; i < PLATE_OFFSETS.length; i++) {
                    if ((shattered & (1 << i)) != 0) emitPlateBreak(i);
                }
            } else if (getPhase() == 1 && getPlateMask() != 0) {
                syncPlateMask();
            }
            // 一次性动作播完就回落到循环动画
            if (getAction() != ACTION_NONE && level().getGameTime() - actionStart() >= actionDuration()) {
                this.entityData.set(DATA_ACTION, ACTION_NONE);
            }
            if (this.getY() < this.level().getMinBuildHeight()) {
                this.setPos(this.getX(), 200.0D, this.getZ());
            }
        }
    }
}
