package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.BossActionController;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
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
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 启明星圣骸 · 阿佛洛狄忒（Phosphoros Sovereign）—— 金星终局飞行 Boss（规格书 §3.1）。
 *
 * <table>
 *   <tr><th>项</th><th>值</th></tr>
 *   <tr><td>本体 HP</td><td>1000（护甲板 0，启用轨道四态循环）</td></tr>
 *   <tr><td>统一碰撞箱</td><td>3.2 × 5.8（三阶段统一 6 格级神像体量，不再粗暴放大 ×2）</td></tr>
 *   <tr><td>阶段阈值</td><td>P1 蚀金星冕（100%~66%）/ P2 反应釜涨潮（66%~33%）/ P3 启明羽化星环（33%~0%）</td></tr>
 * </table>
 *
 * <p>严格遵守规格书约束：彻底移除旧护甲板、P2 结茧与酸位上升、P3 4 分钟秒杀狂暴及 P3 ×2 放大；
 * 战斗核心围绕「空中游击（COMBAT）→ 落地回血（RECOVERING）→ 轨道穿甲弹头打断破防（VULNERABLE）
 * → 全向大招与掩体柱阴影区规避（NOVA_CAST）」循环展开，且全招式零地形方块破坏。</p>
 */
public class AphroditeEntity extends AbstractBossEntity implements GeoEntity, BossActionController.Timed {

    // ------------------------------------------------------------------ 三阶段主题配色
    /** P1 蚀金酸绿（酸晶与蚀金高光）。 */
    public static final int COLOR_ACID_LIME = 0x9CFF2E;
    /** P1/P2 毒翠绿（酸液中层）。 */
    public static final int COLOR_ACID_EMERALD = 0x32E86C;
    /** P1/P2 硫磺黄绿（硫晶与沸腾反应釜核）。 */
    public static final int COLOR_SULFUR_CHARTREUSE = 0xD8FF4A;
    /** 蚀金古铜（P1/P2 装甲金饰）。 */
    public static final int COLOR_TARNISHED_GOLD = 0xD8A842;
    /** 剧毒紫罗兰（P1 蚀金酸暴衬色）。 */
    public static final int COLOR_VENOM_VIOLET = 0xA64DFF;
    /** 亮紫晶。 */
    public static final int COLOR_ROYAL_AMETHYST = 0xC978FF;
    /** 深渊暗紫。 */
    public static final int COLOR_ABYSS_PURPLE = 0x5E1FA8;
    /** 蒸腾毒雾绿。 */
    public static final int COLOR_TOXIC_MIST = 0x68D678;
    /** 白热硫核。 */
    public static final int COLOR_SULFUR_WHITE = 0xF4FFD6;
    /** P3 启明青白星辉。 */
    public static final int COLOR_PHOSPHOROS_CYAN = 0x7DF9FF;
    /** P3 启明耀金星环。 */
    public static final int COLOR_PHOSPHOROS_GOLD = 0xFFE580;
    /** P3 星辉纯白核心。 */
    public static final int COLOR_STAR_WHITE = 0xF4FFFF;

    // ------------------------------------------------------------------ 统一碰撞箱（6 格级神像）
    public static final float STATUE_WIDTH = 3.2F;
    public static final float STATUE_HEIGHT = 5.8F;

    // ------------------------------------------------------------------ 技能冷却与伤害参数
    // P1 蚀金星冕
    private static final int P1_NEEDLE_CD = 95;
    private static final int P1_NEEDLE_WINDUP = 10;
    private static final float P1_NEEDLE_DAMAGE = 7.0F;
    private static final int P1_NEEDLE_SHOTS = 3;
    private static final int P1_NEEDLE_INTERVAL = 10;

    private static final int P1_WAVE_CD = 130;
    private static final int P1_WAVE_WINDUP = 16;
    private static final float P1_WAVE_DAMAGE = 12.0F;
    private static final double P1_WAVE_REACH = 12.0D;

    private static final int P1_SUMMON_CD = 260;
    private static final int P1_SUMMON_WINDUP = 12;
    private static final int P1_MAX_SUMMONS = 2;

    // P2 反应釜涨潮
    private static final int P2_VENT_CD = 105;
    private static final int P2_VENT_WINDUP = 18;
    private static final double P2_VENT_REACH = AphroditeSkills.P2_VENT_REACH;

    private static final int P2_ORB_CD = 135;
    private static final int P2_ORB_WINDUP = 14;
    private static final float P2_ORB_DAMAGE = 9.0F;

    private static final int P2_POOL_CD = 155;
    private static final int P2_POOL_WINDUP = 16;
    private static final int P2_POOL_TELEGRAPH_TICKS = 24;
    private static final int P2_POOL_ACTIVE_TICKS = 100;
    private static final double P2_POOL_RADIUS = 3.5D;
    private static final float P2_POOL_DAMAGE = 4.0F;

    // P3 启明羽化星环
    private static final int P3_BEAM_CD = 105;
    private static final int P3_BEAM_WINDUP = 18;
    private static final float P3_BEAM_DAMAGE = 13.0F;
    private static final int P3_BEAM_SHOTS = 3;
    private static final int P3_BEAM_INTERVAL = 9;

    private static final int P3_BARRAGE_CD = 125;
    private static final int P3_BARRAGE_WINDUP = 16;

    private static final int P3_WARP_CD = 150;

    // ------------------------------------------------------------------ 招式内部 ID
    private static final int MOVE_P1_WAVE = 0;
    private static final int MOVE_P1_NEEDLE = 1;
    private static final int MOVE_P1_SUMMON = 2;
    private static final int MOVE_P2_TRIPLE_VENT = 3;
    private static final int MOVE_P2_SULFUR_ORBS = 4;
    private static final int MOVE_P2_ACID_POOL = 5;
    private static final int MOVE_P3_HALO_BEAM = 6;
    private static final int MOVE_P3_STAR_BARRAGE = 7;

    // ------------------------------------------------------------------ 动画（与 aphrodite.animation.json 14 段动作逐一对齐）
    public static final int ACTION_NONE = 0;
    public static final int ACTION_WAVE = 1;
    public static final int ACTION_NEEDLE = 2;
    public static final int ACTION_RING = 3;
    public static final int ACTION_SHOCK = 4;
    public static final int ACTION_PHASE = 5;
    public static final int ACTION_SUMMON = 6;
    public static final int ACTION_TRIPLE_VENT = 7;
    public static final int ACTION_HALO_BEAM = 8;
    public static final int ACTION_STAR_BARRAGE = 9;

    public static final int ACTION_AWAKEN = 10;
    public static final int ACTION_POOL = 11;
    public static final int ACTION_ASCEND = 12;
    public static final int ACTION_STAGGER = 13;
    public static final int ACTION_WARP = 14;
    public static final int ACTION_ECLIPSE = 15;
    public static final int WARP_TICK = 14;
    private static final int ECLIPSE_CD = 310;

    private static final RawAnimation ANIM_AWAKEN = RawAnimation.begin().thenPlay("awakening");
    private static final RawAnimation ANIM_POOL = RawAnimation.begin().thenPlay("acid_pool");
    private static final RawAnimation ANIM_ASCEND = RawAnimation.begin().thenPlay("ascension");
    private static final RawAnimation ANIM_STAGGER = RawAnimation.begin().thenPlay("stagger");
    private static final RawAnimation ANIM_WARP = RawAnimation.begin().thenPlay("star_warp");
    private static final RawAnimation ANIM_ECLIPSE = RawAnimation.begin().thenPlay("eclipse");
    private static final RawAnimation ANIM_DORMANT = RawAnimation.begin().thenLoop("dormant");
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLOAT = RawAnimation.begin().thenLoop("float");
    private static final RawAnimation ANIM_RECOVERING = RawAnimation.begin().thenLoop("recovering");
    private static final RawAnimation ANIM_VULNERABLE = RawAnimation.begin().thenLoop("vulnerable");
    private static final RawAnimation ANIM_WAVE =
            RawAnimation.begin().then("acid_wave", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_NEEDLE =
            RawAnimation.begin().then("acid_needle", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_RING =
            RawAnimation.begin().then("fire_ring", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_TRIPLE_VENT =
            RawAnimation.begin().then("triple_vent", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HALO_BEAM =
            RawAnimation.begin().then("halo_beam", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_STAR_BARRAGE =
            RawAnimation.begin().then("star_barrage", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_SHOCK =
            RawAnimation.begin().then("shockwave", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_SUMMON =
            RawAnimation.begin().then("summon", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_PHASE =
            RawAnimation.begin().then("phase_transition", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_WINDUP =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private static final EntityDataAccessor<Long> ACTION_START =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> ACTION_LENGTH =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> ECLIPSE_CENTER =
            SynchedEntityData.defineId(AphroditeEntity.class, EntityDataSerializers.BLOCK_POS);

    private int eclipseCd = 24;
    private Vec3 warpDestination = Vec3.ZERO;
    private Vec3 needleStart = Vec3.ZERO;
    private Vec3 needleEnd = Vec3.ZERO;
    private Vec3 beamOrigin = Vec3.ZERO;

    // 技能冷却计时
    private int primaryCd = 60;
    private int secondaryCd = 95;
    private int tertiaryCd = 160;
    private int warpCd = P3_WARP_CD;

    // 前摇状态（锁定朝向确保 3D 预警范围与实际判定区 100% 重合）
    private int windupTicks;
    private int windupMove = -1;
    private Vec3 lockedCastPos = Vec3.ZERO;
    private Vec3 lockedCastDir = new Vec3(0.0D, 0.0D, 1.0D);

    // P1 酸晶连射状态
    private int needleShotsLeft;
    private int needleIntervalTicks;

    // P3 星环扫射射线状态
    private int beamShotsLeft;
    private int beamIntervalTicks;
    private Vec3 beamBaseDir = new Vec3(0.0D, 0.0D, 1.0D);

    // P1 召唤酸潮水母（上限 2 只）
    private final List<UUID> summons = new ArrayList<>();

    // P2 追踪硫火球与定时沸腾酸池（无方块破坏、纯服务端逻辑驱动）
    private final List<HomingOrb> homingOrbs = new ArrayList<>();
    private final List<AcidPool> acidPools = new ArrayList<>();

    // P3 星芒散射弹幕
    private final AphroditeSkills skills = new AphroditeSkills();

    // 悬停绕行方向
    private int strafeDir = 1;

    public AphroditeEntity(EntityType<? extends AphroditeEntity> type, Level level) {
        super(type, level, 0, 0.0F, BossEvent.BossBarColor.PURPLE);
        this.setNoGravity(true);
        this.moveControl = new FlyingMoveControl(this, 20, true);
    }

    @Override
    public boolean usesOrbitalCycle() {
        return true;
    }

    /** 休眠在熔管城市中央竞技场的阿佛洛狄忒只认「硫心」这一把唤醒物。 */
    @Override
    protected boolean isWakeKey(ItemStack stack) {
        return stack.is(ModItems.SULFUR_HEART.get());
    }

    @Override
    protected Component wakeHint() {
        return Component.translatable("message.northstar_planet_addon.dormant.aphrodite_hint");
    }

    @Override
    protected int dormantTerrainClearRadius() {
        return 17;
    }

    @Override
    protected int dormantTerrainClearMaxYOffset() {
        return 22;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    protected boolean awakeNoGravity() {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_WINDUP, false);
        builder.define(ACTION_START, 0L);
        builder.define(ACTION_LENGTH, 0);
        builder.define(ECLIPSE_CENTER, BlockPos.ZERO);
    }

    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    public boolean isWindingUp() {
        return this.entityData.get(DATA_WINDUP);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.FLYING_SPEED, 0.36D)
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    /** 三阶段统一 6 格级神像碰撞箱（3.2×5.8），靠形态变化与翅膀/星环区分阶段（规格书 §3.1）。 */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.scalable(STATUE_WIDTH, STATUE_HEIGHT);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 48.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== GeckoLib 动画接线
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new BossActionController<>(this, this::mainController));
    }

    private PlayState mainController(AnimationState<AphroditeEntity> state) {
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
            case ACTION_POOL -> ANIM_POOL;
            case ACTION_ASCEND -> ANIM_ASCEND;
            case ACTION_STAGGER -> ANIM_STAGGER;
            case ACTION_WARP -> ANIM_WARP;
            case ACTION_ECLIPSE -> ANIM_ECLIPSE;
            case ACTION_WAVE -> ANIM_WAVE;
            case ACTION_NEEDLE -> ANIM_NEEDLE;
            case ACTION_RING -> ANIM_RING;
            case ACTION_TRIPLE_VENT -> ANIM_TRIPLE_VENT;
            case ACTION_HALO_BEAM -> ANIM_HALO_BEAM;
            case ACTION_STAR_BARRAGE -> ANIM_STAR_BARRAGE;
            case ACTION_SHOCK -> ANIM_SHOCK;
            case ACTION_PHASE -> ANIM_PHASE;
            case ACTION_SUMMON -> ANIM_SUMMON;
            default -> null;
        };
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        OrbitalCycleState orbital = this.getOrbitalCycleState();
        if (orbital == OrbitalCycleState.VULNERABLE) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_VULNERABLE);
            return PlayState.CONTINUE;
        }
        if (orbital == OrbitalCycleState.RECOVERING) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_RECOVERING);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().lengthSqr() > 4.0E-4D
                || this.position().distanceToSqr(this.xo, this.yo, this.zo) > 4.0E-4D
                || state.isMoving();
        state.getController().setAnimationSpeed(this.getPhase() >= 3 ? 1.15D : 1.0D)
                .setAnimation(moving ? ANIM_FLOAT : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public long actionStart() {
        return this.entityData.get(ACTION_START);
    }

    @Override
    public int actionDuration() {
        return getAction() == ACTION_NONE ? 0 : this.entityData.get(ACTION_LENGTH);
    }

    public Vec3 eclipseCenter() {
        return Vec3.atBottomCenterOf(this.entityData.get(ECLIPSE_CENTER));
    }

    @Override
    public void wakeUp(Player player) {
        if (!this.isDormant()) return;
        super.wakeUp(player);
        if (!level().isClientSide) {
            this.playAction(ACTION_AWAKEN, 56);
            this.primaryCd = 20;
            this.secondaryCd = 55;
            if (!player.isCreative() && !player.isSpectator()) this.setTarget(player);
        }
    }

    // Phase changes suspend customServerAiStep, but Geckolib keeps advancing.
    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;
        if (isDeadOrDying()) {
            if (deathTime == 15) {
                VfxNetwork.phosphorosNovaFlare(server, getX(), getY(), getZ(),
                        9, 20, 1.5F, 32, COLOR_STAR_WHITE, COLOR_PHOSPHOROS_GOLD, 0.68F, 35);
                server.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                        SoundSource.HOSTILE, 2.2F, 0.65F);
            }
            return;
        }
        int action = getAction();
        if (action == ACTION_NONE) return;
        int age = (int) (server.getGameTime() - actionStart());
        if (age >= actionDuration() || isDormant()) {
            playAction(ACTION_NONE, 0);
        } else if ((action == ACTION_AWAKEN && age == 36)
                || (action == ACTION_PHASE && age == 25) || (action == ACTION_ASCEND && age == 30)) {
            int color = action == ACTION_ASCEND ? COLOR_PHOSPHOROS_CYAN : COLOR_SULFUR_CHARTREUSE;
            VfxNetwork.phosphorosAstrolabeDomain(server, getX(), getY() + 0.15D, getZ(),
                    6, 10, 1, 22, color, COLOR_PHOSPHOROS_GOLD);
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.HOSTILE, 2.6F, action == ACTION_ASCEND ? 1.65F : 0.9F);
        }
    }

    private void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.entityData.set(ACTION_START, this.level().getGameTime());
            this.entityData.set(ACTION_LENGTH, ticks);
        }
    }

    // ================================================================== 阶段切换（P1 → P2 → P3）
    @Override
    protected void onPhaseChanged(int from, int to) {
        if (this.isDeadOrDying()) return;
        super.onPhaseChanged(from, to);
        this.cancelWindup();
        this.primaryCd = 40;
        this.secondaryCd = 70;
        this.tertiaryCd = 110;
        this.setDeltaMovement(Vec3.ZERO);
        this.homingOrbs.clear();
        this.acidPools.clear();
        this.skills.clear();
        if (to >= 3) {
            this.eclipseCd = 24;
            this.warpCd = 105;
            this.playAction(ACTION_ASCEND, 48);
        } else {
            this.playAction(ACTION_PHASE, 40);
        }

        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double cy = this.getY() + 2.8D;
            double cz = this.getZ();
            if (to == 2) {
                // P2 反应釜涨潮觉醒：炼金圣盘耀斑 + 沸腾酸爆
                VfxNetwork.phosphorosNovaFlare(serverLevel, cx, this.getY() + 0.15D, cz,
                        14.0F, 22.0F, 2.0F, 36, COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD, 0.80F, 52.0F);
                VfxNetwork.acidBurst(serverLevel, cx, this.getY() + 0.15D, cz,
                        9.5F, 10.0F, 30, COLOR_ACID_LIME, COLOR_TARNISHED_GOLD, 0.0F, 0.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_SULFUR_CHARTREUSE, COLOR_ACID_EMERALD,
                                0.42F, 0.95F, 30, -0.018F),
                        cx, cy, cz, 44, 3.0D, 2.4D, 3.0D, 0.15D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                        SoundSource.HOSTILE, 2.6F, 0.65F);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH,
                        SoundSource.HOSTILE, 2.4F, 0.72F);
            } else if (to >= 3) {
                // P3 启明羽化星环觉醒：启明星盘圣殿耀斑 + 贯天星辉光柱
                VfxNetwork.phosphorosNovaFlare(serverLevel, cx, this.getY() + 0.2D, cz,
                        18.0F, 30.0F, 3.0F, 44, COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD, 0.95F, 60.0F);
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, this.getY() + 0.15D, cz,
                        11.0F, 16.0F, 1.0F, 48, COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN, 0.48F, 0.06F, 34, -0.010F),
                        cx, cy, cz, 52, 3.4D, 2.8D, 3.4D, 0.20D);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN,
                        SoundSource.HOSTILE, 2.8F, 1.15F);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                        SoundSource.HOSTILE, 2.8F, 1.25F);
            }
        }
    }

    // ================================================================== 轨道四态循环钩子
    @Override
    protected void tickOrbitalHousekeeping() {
        if (this.level() instanceof ServerLevel serverLevel) {
            this.tickHomingOrbs(serverLevel);
            this.tickAcidPools(serverLevel);
            skills.tick(serverLevel, this, this::isValidCombatVictim);
        }
        if (this.getY() < this.level().getMinBuildHeight() + 2.0D) {
            this.setPos(this.getX(), this.level().getMinBuildHeight() + 6.0D, this.getZ());
        }
    }

    @Override
    protected void onEnterCombatState() {
        this.playAction(ACTION_NONE, 0);
        this.cancelWindup();
        this.strafeDir = this.random.nextBoolean() ? 1 : -1;
    }

    @Override
    protected void onEnterRecoveringState() {
        this.playAction(ACTION_NONE, 0);
        this.cancelWindup();
        if (this.level() instanceof ServerLevel serverLevel) {
            double gx = this.getX();
            double gy = this.findGroundY(gx, this.getY(), this.getZ()) + 0.08D;
            double gz = this.getZ();
            int phase = this.getPhase();
            if (phase >= 3) {
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, gx, gy, gz, 5.8F, 16.0F, 1.0F, 80,
                        COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
            } else if (phase == 2) {
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, gx, gy, gz, 5.4F, 10.0F, 0.0F, 80,
                        COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
            } else {
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, gx, gy, gz, 5.2F, 8.5F, 0.0F, 80,
                        COLOR_ACID_LIME, COLOR_TARNISHED_GOLD);
            }
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT,
                    SoundSource.HOSTILE, 2.2F, phase >= 3 ? 1.35F : 0.85F);
        }
    }

    @Override
    protected void tickRecoveringState() {
        this.getNavigation().stop();
        // 降落至地面 +0.5 格悬停固定（规格书 §3.1）
        double targetY = this.findGroundY(this.getX(), this.getY(), this.getZ()) + 0.5D;
        double dy = targetY - this.getY();
        double vy = Math.abs(dy) > 0.12D ? Mth.clamp(dy * 0.25D, -0.45D, 0.45D) : 0.0D;
        this.setDeltaMovement(0.0D, vy, 0.0D);

        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 16 == 0) {
            double gx = this.getX();
            double gy = this.getY() + 0.15D;
            double gz = this.getZ();
            int phase = this.getPhase();
            if (phase >= 3) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN, 0.34F, 0.05F, 22, -0.015F),
                        gx, gy + 2.5D, gz, 14, 1.8D, 2.0D, 1.8D, 0.04D);
            } else {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD,
                                0.32F, 0.72F, 20, -0.018F),
                        gx, gy + 1.8D, gz, 14, 1.9D, 1.4D, 1.9D, 0.04D);
            }
        }
    }

    @Override
    protected void tickVulnerableState() {
        this.getNavigation().stop();
        double targetY = this.findGroundY(this.getX(), this.getY(), this.getZ()) + 0.5D;
        double dy = targetY - this.getY();
        double vy = Math.abs(dy) > 0.15D ? Mth.clamp(dy * 0.20D, -0.30D, 0.30D) : 0.0D;
        this.setDeltaMovement(0.0D, vy, 0.0D);
    }

    @Override
    protected void onOrbitalInterrupted(@Nullable OrbitalPiercerEntity piercer, boolean byOrbitalPiercer) {
        this.cancelWindup();
        this.playAction(ACTION_STAGGER, Math.min(20, this.getOrbitalStateTicks()));
    }

    @Override
    protected void onEnterNovaCastState() {
        this.cancelWindup();
        this.playAction(ACTION_SHOCK, Math.max(1, this.getOrbitalStateTicks()));
        if (this.level() instanceof ServerLevel serverLevel) {
            int phase = this.getPhase();
            int windup = Math.max(1, this.getOrbitalStateTicks());
            double cx = this.getX();
            double cy = this.findGroundY(cx, this.getY(), this.getZ()) + 0.08D;
            double cz = this.getZ();
            // 精确匹配 NOVA_DAMAGE_RADIUS（36 格）的全向大招星盘圣域边界 + 3s 倒计时扩散环
            if (phase >= 3) {
                // P3 《启明耀斑》精准 36 格大招预警
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, cy, cz,
                        (float) NOVA_DAMAGE_RADIUS, 26.0F, 2.0F, windup,
                        COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE,
                        SoundSource.HOSTILE, 3.2F, 1.05F);
            } else if (phase == 2) {
                // P2 《高压釜爆》精准 36 格大招预警
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, cy, cz,
                        (float) NOVA_DAMAGE_RADIUS, 20.0F, 2.0F, windup,
                        COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE,
                        SoundSource.HOSTILE, 3.0F, 0.72F);
            } else {
                // P1 《蚀金酸暴》精准 36 格大招预警
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, cy, cz,
                        (float) NOVA_DAMAGE_RADIUS, 18.0F, 2.0F, windup,
                        COLOR_ACID_LIME, COLOR_TARNISHED_GOLD);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE,
                        SoundSource.HOSTILE, 2.8F, 0.65F);
            }
        }
    }

    @Override
    protected void tickNovaCastState() {
        // A phase change or a save/load can interrupt the animation while the orbital clock is paused.
        if (getAction() != ACTION_SHOCK) onEnterNovaCastState();
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 6 == 0) {
            int phase = this.getPhase();
            int c0 = phase >= 3 ? COLOR_STAR_WHITE : (phase == 2 ? COLOR_SULFUR_CHARTREUSE : COLOR_VENOM_VIOLET);
            int c1 = phase >= 3 ? COLOR_PHOSPHOROS_GOLD : (phase == 2 ? COLOR_TARNISHED_GOLD : COLOR_ACID_LIME);
            SkillFx.ring(serverLevel, TechParticleOptions.glow(c0, c1, 0.36F, 0.08F, 12, -0.015F),
                    this.getX(), this.getY() + 0.35D, this.getZ(), 14.0D, 28, 0.04D);
        }
    }

    @Override
    protected float getOrbitalNovaDamage() {
        if (this.getPhase() >= 3) {
            return (float) (double) PhosphorosConfig.ORBITAL_APHRODITE_P3_NOVA_DAMAGE.get();
        }
        return super.getOrbitalNovaDamage();
    }

    @Override
    protected void onOrbitalNovaDetonate(ServerLevel serverLevel) {
        double cx = this.getX();
        double cy = this.findGroundY(cx, this.getY(), this.getZ()) + 0.14D;
        double cz = this.getZ();
        int phase = this.getPhase();
        if (phase >= 3) {
            // P3 《启明耀斑》：贯天星殿光柱 + 三轴浑天仪 + 精确 36 格八芒耀斑冲击墙
            VfxNetwork.phosphorosNovaFlare(serverLevel, cx, cy, cz,
                    (float) NOVA_DAMAGE_RADIUS, 34.0F, 3.0F, 46,
                    COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD, 1.25F, 68.0F);
            VfxNetwork.shockwave(serverLevel, cx, cy + 0.25D, cz,
                    1.5F, (float) NOVA_DAMAGE_RADIUS * 0.92F, 2.8F, 24,
                    COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN, 0.0F, 0.0F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                    SoundSource.HOSTILE, 3.8F, 1.05F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.HOSTILE, 4.0F, 0.72F);
        } else if (phase == 2) {
            // P2 《高压釜爆》：沸腾炼金反应耀斑 + 酸爆王冠 + 精确 36 格冲击墙
            VfxNetwork.phosphorosNovaFlare(serverLevel, cx, cy, cz,
                    (float) NOVA_DAMAGE_RADIUS, 26.0F, 2.0F, 42,
                    COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD, 1.08F, 62.0F);
            VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                    18.0F, 14.0F, 34, COLOR_ACID_LIME, COLOR_TARNISHED_GOLD, 0.0F, 0.0F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.HOSTILE, 3.8F, 0.55F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH,
                    SoundSource.HOSTILE, 3.2F, 0.60F);
        } else {
            // P1 《蚀金酸暴》：蚀金星盘酸暴耀斑 + 精确 36 格冲击墙
            VfxNetwork.phosphorosNovaFlare(serverLevel, cx, cy, cz,
                    (float) NOVA_DAMAGE_RADIUS, 22.0F, 1.0F, 38,
                    COLOR_ACID_LIME, COLOR_TARNISHED_GOLD, 0.96F, 56.0F);
            VfxNetwork.acidBurst(serverLevel, cx, cy, cz,
                    16.0F, 12.0F, 32, COLOR_VENOM_VIOLET, COLOR_ACID_LIME, 0.0F, 0.0F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.HOSTILE, 3.5F, 0.58F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH,
                    SoundSource.HOSTILE, 3.0F, 0.55F);
        }
    }

    @Override
    protected void onOrbitalNovaHit(ServerLevel serverLevel, LivingEntity victim) {
        if (this.getPhase() == 2) {
            victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 200, 1));
            victim.igniteForSeconds(3.0F);
        } else if (this.getPhase() == 1) {
            victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 140, 0));
        }
    }

    // ================================================================== COMBAT 态 AI
    @Override
    protected void tickBossAi() {
        int action = getAction();
        if (action == ACTION_PHASE || action == ACTION_ASCEND || action == ACTION_AWAKEN) {
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !isValidCombatVictim(target) || target.level() != level()) {
            this.cancelWindup();
            if (action != ACTION_NONE) playAction(ACTION_NONE, 0);
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (action == ACTION_ECLIPSE || action == ACTION_WARP) {
            this.setDeltaMovement(Vec3.ZERO);
            int age = (int) (level().getGameTime() - actionStart());
            if (action == ACTION_ECLIPSE) {
                tickEclipse((ServerLevel) level(), age);
            } else if (age == WARP_TICK) {
                finishStarWarp((ServerLevel) level(), target);
            }
            return;
        }

        this.tickAcidNeedles();
        this.tickHaloBeams();
        if (this.windupTicks > 0) {
            this.windupTicks--;
            this.setDeltaMovement(Vec3.ZERO);
            this.tickWindupFx();
            if (this.windupTicks == 0) {
                this.entityData.set(DATA_WINDUP, false);
                this.executeWindup(target);
            }
            return;
        }

        int phase = this.getPhase();
        if (this.primaryCd > 0) {
            this.primaryCd--;
        }
        if (this.secondaryCd > 0) {
            this.secondaryCd--;
        }
        if (this.tertiaryCd > 0) {
            this.tertiaryCd--;
        }
        if (this.warpCd > 0) {
            this.warpCd--;
        }

        if (phase >= 3 && this.eclipseCd > 0) this.eclipseCd--;
        // Finish all shots and the recoil before moving the origin or starting another cast.
        if (action != ACTION_NONE) {
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        this.tickCombatHoverFlight(target, phase);
        double dist = this.distanceTo(target);
        if (phase == 1) {
            if (this.secondaryCd <= 0 && dist <= P1_WAVE_REACH) {
                this.secondaryCd = P1_WAVE_CD;
                this.startWindup(P1_WAVE_WINDUP, MOVE_P1_WAVE, target);
            } else if (this.primaryCd <= 0) {
                this.primaryCd = P1_NEEDLE_CD;
                this.startWindup(P1_NEEDLE_WINDUP, MOVE_P1_NEEDLE, target);
            } else if (this.tertiaryCd <= 0) {
                this.tertiaryCd = P1_SUMMON_CD;
                this.startWindup(P1_SUMMON_WINDUP, MOVE_P1_SUMMON, target);
            }
        } else if (phase == 2) {
            if (this.primaryCd <= 0) {
                this.primaryCd = P2_VENT_CD;
                this.startWindup(P2_VENT_WINDUP, MOVE_P2_TRIPLE_VENT, target);
            } else if (this.secondaryCd <= 0) {
                this.secondaryCd = P2_ORB_CD;
                this.startWindup(P2_ORB_WINDUP, MOVE_P2_SULFUR_ORBS, target);
            } else if (this.tertiaryCd <= 0) {
                this.tertiaryCd = P2_POOL_CD;
                this.startWindup(P2_POOL_WINDUP, MOVE_P2_ACID_POOL, target);
            }
        } else {
            if (this.eclipseCd <= 0 && this.getOrbitalStateTicks() > AphroditeEclipse.DURATION
                    && dist <= AphroditeEclipse.RADIUS + 3.0D) {
                startEclipse((ServerLevel) level());
                return;
            }
            // P3 启明羽化星环：近身或冷却就绪时短距跃迁拉距
            if (this.warpCd <= 0 && dist < 7.5D) {
                this.warpCd = P3_WARP_CD;
                this.performStarWarp(target);
                return;
            }
            if (this.primaryCd <= 0) {
                this.primaryCd = P3_BEAM_CD;
                this.startWindup(P3_BEAM_WINDUP, MOVE_P3_HALO_BEAM, target);
            } else if (this.secondaryCd <= 0) {
                this.secondaryCd = P3_BARRAGE_CD;
                this.startWindup(P3_BARRAGE_WINDUP, MOVE_P3_STAR_BARRAGE, target);
            } else if (this.warpCd <= 0) {
                this.warpCd = P3_WARP_CD;
                this.performStarWarp(target);
            }
        }
    }

    /** 空中巡航悬停：P1 离地 6~9 格、P2 离地 5~8 格、P3 高机动浮空 6~9 格。 */
    private void tickCombatHoverFlight(LivingEntity target, int phase) {
        if (this.tickCount % 100 == 0) {
            this.strafeDir = -this.strafeDir;
        }
        double groundY = this.findGroundY(this.getX(), this.getY(), this.getZ());
        double hoverHeight = switch (phase) {
            case 2 -> 6.5D + Math.sin(this.tickCount * 0.08D) * 1.3D;
            case 3 -> 7.5D + Math.sin(this.tickCount * 0.09D) * 1.4D;
            default -> 7.5D + Math.sin(this.tickCount * 0.05D) * 1.3D;
        };
        double desiredY = groundY + hoverHeight;
        double preferredRange = phase >= 3 ? 13.0D : (phase == 2 ? 9.5D : 11.0D);

        Vec3 toTarget = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        double horizDist = toTarget.length();
        Vec3 forward = horizDist > 1.0E-4D ? toTarget.scale(1.0D / horizDist) : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 strafe = new Vec3(-forward.z * this.strafeDir, 0.0D, forward.x * this.strafeDir);

        double accel = phase >= 3 ? 0.085D : (phase == 2 ? 0.072D : 0.058D);
        double radial = 0.0D;
        if (horizDist > preferredRange + 2.5D) {
            radial = 1.0D;
        } else if (horizDist < preferredRange - 3.0D) {
            radial = -0.8D;
        }
        double vy = Mth.clamp((desiredY - this.getY()) * 0.14D, -0.32D, 0.32D);

        Vec3 impulse = forward.scale(radial * accel).add(strafe.scale(accel * 0.85D));
        Vec3 nextVel = this.getDeltaMovement().scale(0.86D).add(impulse.x, 0.0D, impulse.z);
        this.setDeltaMovement(nextVel.x, vy, nextVel.z);

        float yaw = (float) (Mth.atan2(forward.z, forward.x) * Mth.RAD_TO_DEG) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.setYHeadRot(yaw);
    }

    private double findGroundY(double x, double startY, double z) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(startY), Mth.floor(z));
        int minY = this.level().getMinBuildHeight();
        for (int dy = 0; dy < 24 && cursor.getY() > minY; dy++) {
            if (!this.level().getBlockState(cursor).getCollisionShape(this.level(), cursor).isEmpty()) {
                return cursor.getY() + 1.0D;
            }
            cursor.move(0, -1, 0);
        }
        LivingEntity target = this.getTarget();
        return target != null ? target.getY() : Math.max(minY + 2.0D, startY - 6.0D);
    }

    private void cancelWindup() {
        this.needleShotsLeft = 0;
        this.beamShotsLeft = 0;
        this.windupTicks = 0;
        this.windupMove = -1;
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_WINDUP, false);
        }
    }

    private void startWindup(int ticks, int move, LivingEntity target) {
        this.setDeltaMovement(Vec3.ZERO);
        this.windupTicks = ticks;
        this.windupMove = move;
        this.lockedCastPos = target.position();
        Vec3 toTargetFlat = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        this.lockedCastDir = toTargetFlat.lengthSqr() > 1.0E-4D ? toTargetFlat.normalize() : this.horizontalLook();
        this.entityData.set(DATA_WINDUP, true);

        int action = switch (move) {
            case MOVE_P1_WAVE -> ACTION_WAVE;
            case MOVE_P1_NEEDLE -> ACTION_NEEDLE;
            case MOVE_P1_SUMMON -> ACTION_SUMMON;
            case MOVE_P2_TRIPLE_VENT -> ACTION_TRIPLE_VENT;
            case MOVE_P2_SULFUR_ORBS -> ACTION_RING;
            case MOVE_P2_ACID_POOL -> ACTION_POOL;
            case MOVE_P3_HALO_BEAM -> ACTION_HALO_BEAM;
            case MOVE_P3_STAR_BARRAGE -> ACTION_STAR_BARRAGE;
            default -> ACTION_SHOCK;
        };
        int animTicks = switch (action) {
            case ACTION_WAVE, ACTION_SUMMON -> 28;
            case ACTION_NEEDLE -> 40;
            case ACTION_TRIPLE_VENT -> 32;
            case ACTION_RING, ACTION_POOL, ACTION_STAR_BARRAGE -> 30;
            case ACTION_HALO_BEAM -> 48;
            default -> ticks + 12;
        };
        this.playAction(action, animTicks);

        if (this.level() instanceof ServerLevel serverLevel) {
            double cx = this.getX();
            double gy = this.findGroundY(cx, this.getY(), this.getZ()) + 0.08D;
            double cz = this.getZ();
            float castYaw = (float) (Mth.atan2(-this.lockedCastDir.x, this.lockedCastDir.z) * Mth.RAD_TO_DEG);
            switch (move) {
                case MOVE_P1_WAVE -> {
                    // 精确 12 格 × 110° 扇形地面预警星幕（与 castAcidWave 伤害范围完全重合）
                    VfxNetwork.phosphorosConeTelegraph(serverLevel, cx, gy, cz,
                            castYaw, (float) P1_WAVE_REACH, 110.0F, ticks + 2,
                            COLOR_ACID_LIME, COLOR_TARNISHED_GOLD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH,
                            SoundSource.HOSTILE, 1.8F, 0.72F);
                }
                case MOVE_P1_NEEDLE -> {
                    aimNeedle(serverLevel, target, ticks);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.HOSTILE, 1.6F, 1.45F);
                }
                case MOVE_P1_SUMMON -> {
                    VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, gy, cz,
                            4.4F, 6.0F, 0.0F, ticks + 6,
                            COLOR_ACID_EMERALD, COLOR_TARNISHED_GOLD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                            SoundSource.HOSTILE, 2.0F, 1.15F);
                }
                case MOVE_P2_TRIPLE_VENT -> {
                    // 精确三向 120° 均分 × 11 格 × 58° 高压喷口预警通道（清晰区分 3 条危险道与 3 条安全缝）
                    double baseAngle = Math.atan2(this.lockedCastDir.z, this.lockedCastDir.x);
                    for (int i = 0; i < 3; i++) {
                        double ang = baseAngle + i * (Math.PI * 2.0D / 3.0D);
                        float yawDeg = (float) (Mth.atan2(-Math.cos(ang), Math.sin(ang)) * Mth.RAD_TO_DEG);
                        VfxNetwork.phosphorosConeTelegraph(serverLevel, cx, gy, cz,
                                yawDeg, (float) P2_VENT_REACH, 58.0F, ticks + 2,
                                COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
                    }
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                            SoundSource.HOSTILE, 2.2F, 0.75F);
                }
                case MOVE_P2_SULFUR_ORBS -> {
                    VfxNetwork.phosphorosAstrolabeDomain(serverLevel, cx, gy, cz,
                            4.2F, 4.8F, 0.0F, ticks + 4,
                            COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BLAZE_AMBIENT,
                            SoundSource.HOSTILE, 2.0F, 0.85F);
                }
                case MOVE_P2_ACID_POOL -> {
                    // 精确 3.5 格半径的八角炼金酸池倒计时预警圈
                    double poolY = this.findGroundY(this.lockedCastPos.x, this.lockedCastPos.y + 1.0D, this.lockedCastPos.z);
                    VfxNetwork.phosphorosAcidPool(serverLevel,
                            this.lockedCastPos.x, poolY + 0.05D, this.lockedCastPos.z,
                            (float) P2_POOL_RADIUS, 0.0F, 1.8F, ticks + P2_POOL_TELEGRAPH_TICKS,
                            COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,
                            SoundSource.HOSTILE, 2.0F, 0.65F);
                }
                case MOVE_P3_HALO_BEAM -> {
                    // Freeze both the origin and aim of the lanes at telegraph time.
                    this.beamOrigin = this.position().add(0.0D, 3.6D, 0.0D);
                    Vec3 start = this.beamOrigin;
                    Vec3 toTarget = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).subtract(start);
                    this.beamBaseDir = toTarget.lengthSqr() > 1.0E-4D ? toTarget.normalize() : this.getLookAngle();
                    for (int s = 0; s < P3_BEAM_SHOTS; s++) {
                        double sweepAngle = Math.toRadians((s - 1) * 14.0D);
                        double cos = Math.cos(sweepAngle), sin = Math.sin(sweepAngle);
                        Vec3 dir = new Vec3(
                                this.beamBaseDir.x * cos - this.beamBaseDir.z * sin,
                                this.beamBaseDir.y,
                                this.beamBaseDir.x * sin + this.beamBaseDir.z * cos).normalize();
                        Vec3 end = start.add(dir.scale(26.0D));
                        VfxNetwork.phosphorosBeamTelegraph(serverLevel,
                                start.x, start.y, start.z, end.x, end.y, end.z,
                                ticks + s * P3_BEAM_INTERVAL,
                                COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                    }
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                            SoundSource.HOSTILE, 2.2F, 1.5F);
                }
                case MOVE_P3_STAR_BARRAGE -> {
                    // 精确 76° 扇形星芒弹幕覆盖区预警
                    VfxNetwork.phosphorosConeTelegraph(serverLevel, cx, gy, cz,
                            castYaw, 18.0F, 76.0F, ticks + 2,
                            COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                    serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.HOSTILE, 2.2F, 1.6F);
                }
                default -> {
                }
            }
        }
    }

    private void tickWindupFx() {
        if (!(this.level() instanceof ServerLevel serverLevel) || this.windupTicks % 4 != 0) {
            return;
        }
        int phase = this.getPhase();
        int c0 = phase >= 3 ? COLOR_STAR_WHITE : COLOR_SULFUR_CHARTREUSE;
        int c1 = phase >= 3 ? COLOR_PHOSPHOROS_CYAN : COLOR_ACID_LIME;
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.glow(c0, c1, 0.28F, 0.05F, 12, -0.012F),
                this.getX(), this.getY() + 3.0D, this.getZ(), 8, 1.4D, 1.0D, 1.4D, 0.05D);
    }

    private void executeWindup(LivingEntity target) {
        switch (this.windupMove) {
            case MOVE_P1_WAVE -> this.castAcidWave();
            case MOVE_P1_NEEDLE -> this.startAcidNeedles();
            case MOVE_P1_SUMMON -> this.summonJellies();
            case MOVE_P2_TRIPLE_VENT -> this.castTripleAcidVent();
            case MOVE_P2_SULFUR_ORBS -> this.launchSulfurOrbs(target);
            case MOVE_P2_ACID_POOL -> this.spawnBoilingAcidPool();
            case MOVE_P3_HALO_BEAM -> this.startHaloBeams();
            case MOVE_P3_STAR_BARRAGE -> this.launchStarBarrage(target);
            default -> {
            }
        }
        this.windupMove = -1;
    }

    // ------------------------------------------------------------------ P1 技能实现
    private void castAcidWave() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 forward = this.lockedCastDir.lengthSqr() > 1.0E-4D ? this.lockedCastDir : this.horizontalLook();
        AABB area = this.getBoundingBox().inflate(P1_WAVE_REACH);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                e -> isValidCombatVictim(e))) {
            Vec3 toVictim = new Vec3(victim.getX() - this.getX(), 0.0D, victim.getZ() - this.getZ());
            double d = toVictim.length();
            if (d <= P1_WAVE_REACH && d > 1.0E-4D && forward.dot(toVictim.scale(1.0D / d)) >= Math.cos(Math.toRadians(55))) {
                victim.hurt(ModDamageSources.acid(serverLevel, this), P1_WAVE_DAMAGE);
                victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 240, 1));
            }
        }
        float waveYaw = (float) (Mth.atan2(-forward.x, forward.z) * Mth.RAD_TO_DEG);
        double gy = this.findGroundY(this.getX(), this.getY(), this.getZ()) + 0.15D;
        VfxNetwork.acidWaveArc(serverLevel, this.getX(), gy, this.getZ(),
                waveYaw, (float) P1_WAVE_REACH, 110.0F, 16,
                COLOR_ACID_LIME, COLOR_TARNISHED_GOLD, 0.30F);
        SkillFx.waveArc(serverLevel,
                TechParticleOptions.acidDroplet(COLOR_ACID_LIME, COLOR_TARNISHED_GOLD, 0.42F, 0.06F, 18, 0.035F),
                this.getX(), gy + 0.8D, this.getZ(),
                P1_WAVE_REACH, forward.x, forward.z, 110.0D, 12, 9);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.2F, 0.65F);
    }

    private void aimNeedle(ServerLevel server, LivingEntity target, int delay) {
        this.needleStart = this.position().add(0, 3.2, 0);
        this.needleEnd = target.position().add(0, target.getBbHeight() * 0.55, 0);
        VfxNetwork.phosphorosBeamTelegraph(server, needleStart.x, needleStart.y, needleStart.z,
                needleEnd.x, needleEnd.y, needleEnd.z, delay, COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD);
    }

    private void startAcidNeedles() {
        this.needleShotsLeft = P1_NEEDLE_SHOTS;
        this.needleIntervalTicks = P1_NEEDLE_INTERVAL;
        this.tickAcidNeedles();
    }

    private void tickAcidNeedles() {
        if (this.needleShotsLeft <= 0) {
            return;
        }
        if (++this.needleIntervalTicks < P1_NEEDLE_INTERVAL) {
            return;
        }
        this.needleIntervalTicks = 0;
        this.needleShotsLeft--;
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceTo(target) > 32.0D
                || !(this.level() instanceof ServerLevel serverLevel)) {
            this.needleShotsLeft = 0;
            return;
        }
        Vec3 start = this.needleStart;
        Vec3 end = this.needleEnd;
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class,
                new AABB(start, end).inflate(0.42), this::isValidCombatVictim)) {
            if (victim.getBoundingBox().inflate(0.42).clip(start, end).isPresent()) {
                victim.hurt(ModDamageSources.acid(serverLevel, this), P1_NEEDLE_DAMAGE);
            }
        }
        VfxNetwork.acidNeedleRay(serverLevel, start.x, start.y, start.z, end.x, end.y, end.z,
                10, COLOR_SULFUR_CHARTREUSE, COLOR_ACID_LIME, 0.14F);
        serverLevel.playSound(null, end.x, end.y, end.z, SoundEvents.ARROW_HIT, SoundSource.HOSTILE, 1.0F, 1.4F);
        if (this.needleShotsLeft > 0) aimNeedle(serverLevel, target, P1_NEEDLE_INTERVAL);
    }

    private void summonJellies() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.summons.removeIf(id -> {
            Entity entity = serverLevel.getEntity(id);
            return entity == null || !entity.isAlive();
        });
        if (this.summons.size() >= P1_MAX_SUMMONS) {
            return;
        }
        int count = Math.min(2, P1_MAX_SUMMONS - this.summons.size());
        for (int i = 0; i < count; i++) {
            var jelly = ModEntities.ACID_JELLY.get().create(serverLevel);
            if (jelly == null) {
                continue;
            }
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double jx = this.getX() + Math.cos(angle) * 3.5D;
            double jy = this.getY() + 1.0D;
            double jz = this.getZ() + Math.sin(angle) * 3.5D;
            jelly.moveTo(jx, jy, jz, this.random.nextFloat() * 360.0F, 0.0F);
            jelly.addTag(SUMMON_TAG);
            serverLevel.addFreshEntity(jelly);
            this.summons.add(jelly.getUUID());
            VfxNetwork.acidBurst(serverLevel, jx, jy, jz,
                    2.2F, 2.8F, 18, COLOR_ACID_EMERALD, COLOR_TARNISHED_GOLD, 0.10F, 22.0F);
        }
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,
                SoundSource.HOSTILE, 2.2F, 0.78F);
    }

    // ------------------------------------------------------------------ P2 技能实现
    /** 三向高压酸雾喷射（对应 P2 三根排气喷口：前 / 左后 / 右后 120° 均分，严格对齐预警角度）。 */
    private void castTripleAcidVent() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 forward = this.lockedCastDir.lengthSqr() > 1.0E-4D ? this.lockedCastDir : this.horizontalLook();
        double gy = this.findGroundY(this.getX(), this.getY(), this.getZ()) + 0.25D;
        AphroditeSkills.vent(serverLevel, this, forward, gy, this::isValidCombatVictim);
    }

    /** 发射 2 枚追踪硫火球（纯服务端轨迹，绝不破坏方块）。 */
    private void launchSulfurOrbs(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 forward = this.horizontalLook();
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        for (int sign : new int[]{-1, 1}) {
            Vec3 origin = this.position().add(right.scale(sign * 1.8D)).add(0.0D, 3.0D, 0.0D);
            Vec3 dir = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D)
                    .subtract(origin).normalize();
            this.homingOrbs.add(new HomingOrb(origin, dir.scale(0.55D), target.getUUID(), 65));
        }
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT,
                SoundSource.HOSTILE, 2.4F, 0.72F);
    }

    private void tickHomingOrbs(ServerLevel serverLevel) {
        if (this.homingOrbs.isEmpty()) {
            return;
        }
        Iterator<HomingOrb> it = this.homingOrbs.iterator();
        while (it.hasNext()) {
            HomingOrb orb = it.next();
            orb.lifeTicks--;
            Entity target = orb.targetUuid != null ? serverLevel.getEntity(orb.targetUuid) : null;
            if (target instanceof LivingEntity living && living.isAlive()) {
                Vec3 desired = living.position().add(0.0D, living.getBbHeight() * 0.5D, 0.0D)
                        .subtract(orb.pos);
                if (desired.lengthSqr() > 1.0E-4D) {
                    Vec3 steer = desired.normalize().scale(0.62D);
                    orb.vel = orb.vel.scale(0.84D).add(steer.scale(0.16D));
                }
            }
            orb.pos = orb.pos.add(orb.vel);
            if (orb.lifeTicks % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.flame(COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD,
                                0.42F, 0.08F, 10, -0.015F),
                        orb.pos.x, orb.pos.y, orb.pos.z, 3, 0.15D, 0.15D, 0.15D, 0.02D);
            }
            boolean hit = !serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(orb.pos, orb.pos).inflate(1.6D), this::isValidCombatVictim).isEmpty();
            BlockPos bp = BlockPos.containing(orb.pos);
            boolean hitWall = !serverLevel.getBlockState(bp).getCollisionShape(serverLevel, bp).isEmpty();
            if (hit || hitWall || orb.lifeTicks <= 0) {
                AABB burst = new AABB(orb.pos, orb.pos).inflate(3.0D);
                for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, burst,
                        this::isValidCombatVictim)) {
                    victim.hurt(ModDamageSources.acid(serverLevel, this), P2_ORB_DAMAGE);
                    victim.igniteForSeconds(3.0F);
                }
                VfxNetwork.acidBurst(serverLevel, orb.pos.x, orb.pos.y, orb.pos.z,
                        3.2F, 2.4F, 16, COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD, 0.25F, 24.0F);
                serverLevel.playSound(null, orb.pos.x, orb.pos.y, orb.pos.z,
                        SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1.5F, 0.78F);
                it.remove();
            }
        }
    }

    /** 定时脚下沸腾酸池（零方块修改，纯区域判定 + 沸腾酸泡粒子）。 */
    private void spawnBoilingAcidPool() {
        double gy = this.findGroundY(this.lockedCastPos.x, this.lockedCastPos.y + 1.0D, this.lockedCastPos.z);
        this.acidPools.add(new AcidPool(new Vec3(this.lockedCastPos.x, gy, this.lockedCastPos.z),
                P2_POOL_TELEGRAPH_TICKS, P2_POOL_ACTIVE_TICKS));
    }

    private void tickAcidPools(ServerLevel serverLevel) {
        if (this.acidPools.isEmpty()) {
            return;
        }
        Iterator<AcidPool> it = this.acidPools.iterator();
        while (it.hasNext()) {
            AcidPool pool = it.next();
            if (pool.telegraphTicks > 0) {
                pool.telegraphTicks--;
                if (pool.telegraphTicks == 0) {
                    // 预警结束瞬间点燃 5 秒全程清晰 3D 沸腾炼金酸池（精确半径 3.5 格）
                    VfxNetwork.phosphorosAcidPool(serverLevel,
                            pool.center.x, pool.center.y + 0.06D, pool.center.z,
                            (float) P2_POOL_RADIUS, 1.0F, 1.8F, P2_POOL_ACTIVE_TICKS,
                            COLOR_ACID_LIME, COLOR_TARNISHED_GOLD);
                    serverLevel.playSound(null, pool.center.x, pool.center.y, pool.center.z,
                            SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE, 1.6F, 0.72F);
                }
                continue;
            }
            pool.activeTicks--;
            if (pool.activeTicks % 6 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.acidBubble(COLOR_ACID_LIME, COLOR_SULFUR_CHARTREUSE,
                                0.36F, 0.78F, 16, -0.015F),
                        pool.center.x, pool.center.y + 0.15D, pool.center.z,
                        10, P2_POOL_RADIUS * 0.65D, 0.12D, P2_POOL_RADIUS * 0.65D, 0.03D);
            }
            if (pool.activeTicks % 15 == 0) {
                AABB box = new AABB(
                        pool.center.x - P2_POOL_RADIUS, pool.center.y - 0.5D, pool.center.z - P2_POOL_RADIUS,
                        pool.center.x + P2_POOL_RADIUS, pool.center.y + 2.0D, pool.center.z + P2_POOL_RADIUS);
                for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                        this::isValidCombatVictim)) {
                    if (Math.hypot(victim.getX() - pool.center.x, victim.getZ() - pool.center.z) <= P2_POOL_RADIUS) {
                        victim.hurt(ModDamageSources.acid(serverLevel, this), P2_POOL_DAMAGE);
                        victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 100, 1));
                    }
                }
            }
            if (pool.activeTicks <= 0) {
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ P3 技能实现
    /** 星环扫射射线：连续 3 道启明圣枪光束扫射（沿 startWindup 锁定方向与激光预警通道精确发射）。 */
    private void startHaloBeams() {
        this.beamShotsLeft = P3_BEAM_SHOTS;
        this.beamIntervalTicks = P3_BEAM_INTERVAL;
        this.tickHaloBeams();
    }

    private void tickHaloBeams() {
        if (this.beamShotsLeft <= 0 || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (++this.beamIntervalTicks < P3_BEAM_INTERVAL) {
            return;
        }
        this.beamIntervalTicks = 0;
        int shotIndex = P3_BEAM_SHOTS - this.beamShotsLeft;
        this.beamShotsLeft--;

        double sweepAngle = Math.toRadians((shotIndex - 1) * 14.0D);
        double cos = Math.cos(sweepAngle);
        double sin = Math.sin(sweepAngle);
        Vec3 dir = new Vec3(
                this.beamBaseDir.x * cos - this.beamBaseDir.z * sin,
                this.beamBaseDir.y,
                this.beamBaseDir.x * sin + this.beamBaseDir.z * cos).normalize();

        Vec3 start = this.beamOrigin;
        Vec3 end = start.add(dir.scale(26.0D));
        // 专属 P3 启明星环圣枪光束（白青星核 + 旋转八芒星环 + 双螺旋耀金流光）
        VfxNetwork.phosphorosStarLance(serverLevel, start.x, start.y, start.z, end.x, end.y, end.z,
                15, COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD, 0.30F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                SoundSource.HOSTILE, 2.2F, 1.55F);

        AABB sweepBox = new AABB(start, end).inflate(1.8D);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, sweepBox,
                this::isValidCombatVictim)) {
            if (distancePointToSegment(victim.position().add(0.0D, victim.getBbHeight() * 0.5D, 0.0D),
                    start, end) <= 1.85D) {
                victim.hurt(serverLevel.damageSources().indirectMagic(this, this), P3_BEAM_DAMAGE);
            }
        }
    }

    /** 星芒散射弹幕：7 发扇形青白耀金星芒能量弹（对齐扇形预警区）。 */
    private void launchStarBarrage(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 origin = this.position().add(0.0D, 3.4D, 0.0D);
        Vec3 toTarget = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).subtract(origin);
        Vec3 baseDir = this.lockedCastDir.lengthSqr() > 1.0E-4D
                ? new Vec3(this.lockedCastDir.x, Mth.clamp(toTarget.y / Math.max(4.0D, toTarget.length()), -0.45D, 0.35D), this.lockedCastDir.z).normalize()
                : (toTarget.lengthSqr() > 1.0E-4D ? toTarget.normalize() : this.getLookAngle());
        skills.barrage(serverLevel, this, origin, baseDir);
    }

    /** P3 短距跃迁拉距（启明星盘星门起止特效，安全校验无碰撞方块，绝不卡墙、绝不破方块）。 */
    private void performStarWarp(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 oldPos = this.position();
        for (int attempt = 0; attempt < 8; attempt++) {
            double ang = this.random.nextDouble() * Math.PI * 2.0D;
            double dist = 11.0D + this.random.nextDouble() * 4.0D;
            double nx = target.getX() + Math.cos(ang) * dist;
            double nz = target.getZ() + Math.sin(ang) * dist;
            double ny = this.findGroundY(nx, target.getY() + 10.0D, nz) + 6.5D;
            AABB destBox = this.getBoundingBox().move(nx - oldPos.x, ny - oldPos.y, nz - oldPos.z);
            if (serverLevel.getWorldBorder().isWithinBounds(destBox) && serverLevel.noCollision(this, destBox)) {
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, oldPos.x, oldPos.y + 0.3D, oldPos.z,
                        3.6F, 7.5F, 1.0F, 18, COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                this.warpDestination = new Vec3(nx, ny, nz);
                this.setDeltaMovement(Vec3.ZERO);
                this.playAction(ACTION_WARP, 26);
                VfxNetwork.phosphorosAstrolabeDomain(serverLevel, nx, ny, nz,
                        3.0F, 5.0F, 1.0F, WARP_TICK, COLOR_PHOSPHOROS_CYAN, COLOR_STAR_WHITE);
                return;
            }
        }
    }

    private void finishStarWarp(ServerLevel server, LivingEntity target) {
        Vec3 dest = warpDestination;
        AABB box = getBoundingBox().move(dest.subtract(position()));
        if (!server.getWorldBorder().isWithinBounds(box) || !server.noCollision(this, box)) return;
        teleportTo(dest.x, dest.y, dest.z);
        float yaw = (float) (Mth.atan2(dest.x - target.getX(), target.getZ() - dest.z) * Mth.RAD_TO_DEG);
        setYRot(yaw);
        yBodyRot = yaw;
        setYHeadRot(yaw);
        VfxNetwork.phosphorosAstrolabeDomain(server, dest.x, dest.y, dest.z,
                4.0F, 8.5F, 1.0F, 18, COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN);
        server.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2.2F, 1.25F);
    }

    private void startEclipse(ServerLevel server) {
        double ground = findGroundY(getX(), getY(), getZ());
        this.entityData.set(ECLIPSE_CENTER, BlockPos.containing(getX(), ground, getZ()));
        this.setDeltaMovement(Vec3.ZERO);
        this.eclipseCd = ECLIPSE_CD;
        this.playAction(ACTION_ECLIPSE, AphroditeEclipse.DURATION);
        signalEclipse(server, true);
    }

    private void signalEclipse(ServerLevel server, boolean outer) {
        Vec3 center = eclipseCenter();
        for (Player player : server.players()) {
            if (!player.isSpectator() && player.distanceToSqr(center) < 36 * 36) {
                player.displayClientMessage(Component.translatable(outer
                        ? "message.northstar_planet_addon.aphrodite_eclipse_outer"
                        : "message.northstar_planet_addon.aphrodite_eclipse_inner"), true);
            }
        }
        server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.HOSTILE, 2.5F, outer ? 0.8F : 1.45F);
    }

    private void tickEclipse(ServerLevel server, int age) {
        if (age != AphroditeEclipse.OUTER_TICK && age != AphroditeEclipse.INNER_TICK) return;
        boolean outer = age == AphroditeEclipse.OUTER_TICK;
        Vec3 center = eclipseCenter();
        double radius = outer ? AphroditeEclipse.RADIUS : AphroditeEclipse.SPLIT;
        AABB area = new AABB(center, center).inflate(radius, AphroditeEclipse.HEIGHT, radius);
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, area, this::isValidCombatVictim)) {
            Vec3 delta = victim.position().subtract(center);
            if (AphroditeEclipse.hits(outer, delta.x, delta.y, delta.z)) {
                victim.hurt(server.damageSources().indirectMagic(this, this), 14.0F);
            }
        }
        server.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(),
                SoundSource.HOSTILE, 1.5F, outer ? 1.35F : 0.8F);
        if (outer) signalEclipse(server, false);
    }

    // ------------------------------------------------------------------ 辅助方法
    private boolean isValidCombatVictim(LivingEntity entity) {
        if (entity == this || !entity.isAlive() || entity instanceof AbstractBossEntity) {
            return false;
        }
        if (entity.getTags().contains(SUMMON_TAG)) {
            return false;
        }
        return !(entity instanceof Player p && (p.isSpectator() || p.isCreative()));
    }

    private Vec3 horizontalLook() {
        Vec3 look = this.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        return flat.lengthSqr() < 1.0E-6D ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize();
    }

    private static double distancePointToSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1.0E-6D) {
            return point.distanceTo(a);
        }
        double t = Mth.clamp(point.subtract(a).dot(ab) / lenSq, 0.0D, 1.0D);
        return point.distanceTo(a.add(ab.scale(t)));
    }

    @Override
    protected net.minecraft.core.particles.SimpleParticleType windowParticleType() {
        return this.getPhase() >= 3 ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER;
    }

    // ================================================================== 掉落与存档
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        this.spawnAtLocation(new ItemStack(ModBlocks.SULFUR_CRYSTAL_BLOCK.get().asItem(), 1));
        this.spawnAtLocation(new ItemStack(ModItems.APHRODITE_TEAR.get(), 1 + this.random.nextInt(2)));
        this.spawnAtLocation(new ItemStack(ModItems.PRE_CIVILIZATION_ALLOY.get(), 4 + this.random.nextInt(3)));
        this.spawnAtLocation(new ItemStack(ModItems.SULFUR_CRYSTAL.get(), 2 + this.random.nextInt(3)));
        VenusWorldState state = VenusWorldState.get(level);
        boolean firstKill = !state.isAphroditeFirstKillDone();
        if (firstKill) {
            state.setAphroditeFirstKillDone(true);
        }
        if (firstKill || this.random.nextFloat() < 0.35F) {
            this.spawnAtLocation(new ItemStack(ModItems.PHOSPHOROS_CORE.get(), 1));
        }
        this.spawnAtLocation(new ItemStack(
                com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SULFUR_FLAME_SOUL.get(), 1));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("AphroditeEclipseCd", this.eclipseCd);
        tag.putInt("AphroditeWarpCd", this.warpCd);
        tag.putInt("AphroditePrimaryCd", this.primaryCd);
        tag.putInt("AphroditeSecondaryCd", this.secondaryCd);
        tag.putInt("AphroditeTertiaryCd", this.tertiaryCd);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("AphroditeEclipseCd")) this.eclipseCd = tag.getInt("AphroditeEclipseCd");
        if (tag.contains("AphroditeWarpCd")) this.warpCd = tag.getInt("AphroditeWarpCd");
        if (tag.contains("AphroditePrimaryCd")) {
            this.primaryCd = tag.getInt("AphroditePrimaryCd");
        }
        if (tag.contains("AphroditeSecondaryCd")) {
            this.secondaryCd = tag.getInt("AphroditeSecondaryCd");
        }
        if (tag.contains("AphroditeTertiaryCd")) {
            this.tertiaryCd = tag.getInt("AphroditeTertiaryCd");
        }
        this.refreshDimensions();
    }

    @Override
    public String debugLines() {
        return super.debugLines() + " aphroditePhase=" + this.getPhase()
                + " orbs=" + this.homingOrbs.size()
                + " pools=" + this.acidPools.size()
                + " bolts=" + skills.boltCount();
    }

    // ------------------------------------------------------------------ 轻量内部投射物/区域数据结构
    private static final class HomingOrb {
        Vec3 pos;
        Vec3 vel;
        @Nullable
        final UUID targetUuid;
        int lifeTicks;

        HomingOrb(Vec3 pos, Vec3 vel, @Nullable UUID targetUuid, int lifeTicks) {
            this.pos = pos;
            this.vel = vel;
            this.targetUuid = targetUuid;
            this.lifeTicks = lifeTicks;
        }
    }

    private static final class AcidPool {
        final Vec3 center;
        int telegraphTicks;
        int activeTicks;

        AcidPool(Vec3 center, int telegraphTicks, int activeTicks) {
            this.center = center;
            this.telegraphTicks = telegraphTicks;
            this.activeTicks = activeTicks;
        }
    }
}
