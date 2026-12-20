package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 墨丘利 Mercurius —— 水星主 Boss，罗马神使 / 盗贼之神（设计案第 3 章）。
 *
 * <p>「压迫感来自速度，不是体量」：1.6 × 3.2 的细长金属躯体（模型待补），整套机制围绕一件事 ——
 * <b>让他停下来</b>。撞钨锚钉或撞场地围墙 → 硬直 2 秒 + 破防（全身可打、受伤 ×1.5）；
 * 昼夜交替前后 10 秒他变慢，那是长窗口但低收益的另一条输出线。</p>
 *
 * <h2>三个阶段的技能解锁</h2>
 * <ul>
 *   <li>P1（100%–66%）：直线冲刺 + 信标投掷</li>
 *   <li>P2（66%–33%）：解锁窃取与残影，冲刺冷却 −1 秒</li>
 *   <li>P3（33%–0%）：入场召唤双蛇分身，解锁环形缠绕，移速 +10%</li>
 * </ul>
 *
 * <p>所有技能都是 {@link SkillGoal}（一个技能一个 Goal），冷却写在 {@link #isSkillReady(String)} 的表里；
 * {@code tickBossAi()} 只做「环境规则 + 分身体检 + 被偷物品的归还计时」，没有招式 if-else。</p>
 */
public class MercuriusEntity extends MercuryBossEntity implements GeoEntity {

    // ------------------------------------------------------------------ 动画（GeckoLib）
    // 动画名必须与 mercurius.animation.json 里的短名一致（不是 animation.mercurius.xxx）
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation ANIM_WINDUP =
            RawAnimation.begin().then("windup", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DASH =
            RawAnimation.begin().then("dash", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_STUN =
            RawAnimation.begin().then("stun", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_BEACON =
            RawAnimation.begin().then("throw_beacon", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_COIL =
            RawAnimation.begin().then("coil", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_STAFF_STRIKE =
            RawAnimation.begin().then("staff_strike", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_STEAL =
            RawAnimation.begin().then("steal", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 墨丘利机械齿轮奇幻风格配色（鎏金黄铜 / 古铜机械 / 水银奥术青 / 白金核心 / 蓄力赤金）。 */
    public static final int COLOR_BRASS_GOLD = 0xFFD25A;
    public static final int COLOR_BRONZE_AMBER = 0xE88B28;
    public static final int COLOR_AETHER_CYAN = 0x5CF2FF;
    public static final int COLOR_CORE_WHITE = 0xFFF7D6;
    public static final int COLOR_WARN_CRIMSON = 0xFF5A2E;

    public static final int ACTION_NONE = 0;
    public static final int ACTION_WINDUP = 1;
    public static final int ACTION_DASH = 2;
    public static final int ACTION_STUN = 3;
    public static final int ACTION_BEACON = 4;
    public static final int ACTION_COIL = 5;
    public static final int ACTION_STEAL = 6;
    public static final int ACTION_STAFF_STRIKE = 7;

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(MercuriusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_DASHING =
            SynchedEntityData.defineId(MercuriusEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    /** 当前一次性动作的剩余 tick（0 = 没有动作，回到移动 / 待机）。 */
    private int actionTicks;

    /** 窃取的主手物品 10 秒后掉回地面（设计案验收清单）。 */
    private static final int STOLEN_RETURN_TICKS = 200;

    /** 冲刺撞墙 / 撞锚钉的硬直与破防时长：2 秒。 */
    public static final int DASH_STUN_TICKS = 40;

    /** 残影触发血量比例（P2 起，HP &lt; 50%）。 */
    private static final float DECOY_HEALTH_RATIO = 0.5F;

    /** 分身 / 残影：UUID → 是否为无攻击残影。 */
    private final Map<UUID, Boolean> summons = new LinkedHashMap<>();

    private boolean decoysSpawned;
    private boolean clonesSpawned;

    /** 被偷走的主手物品；boss 死亡或 10 秒到期后掉回地面。 */
    private ItemStack stolenItem = ItemStack.EMPTY;
    @Nullable
    private UUID stolenOwner;
    private long stolenExpiry;

    public MercuriusEntity(EntityType<? extends MercuriusEntity> type, Level level) {
        super(type, level, 0, 0.0F, BossEvent.BossBarColor.YELLOW);
        this.xpReward = 260;
    }

    /** 设计案 3.1：320 血 / 护甲 8 / 移速 0.42 / 击退抗性 0.8 / 跟随 32。 */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 320.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.42D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D)
                .add(Attributes.ARMOR, 8.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new DashGoal(this));
        this.goalSelector.addGoal(2, new BeaconThrowGoal(this));
        this.goalSelector.addGoal(3, new CoilBurstGoal(this));
        this.goalSelector.addGoal(5, new MeleeAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(7, new RandomStrollGoal(this, 0.8D));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== GeckoLib 动画接线
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_DASHING, false);
    }

    /** 当前同步动作 ID（供客户端渲染层与骨骼特效读取）。 */
    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    /** 是否处于高速直线冲刺阶段（供客户端残影与拖尾层读取，不受窃取动作覆盖）。 */
    public boolean isDashing() {
        return this.entityData.get(DATA_DASHING);
    }

    private void setDashing(boolean dashing) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_DASHING, dashing);
        }
    }

    /** 面向指定水平方向向量（冲刺全程保持身姿与双蛇杖矛尖对准位移方向）。 */
    private void faceDirection(Vec3 dir) {
        if (dir.horizontalDistanceSqr() < 1.0E-5D) {
            return;
        }
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：多控制器会按注册顺序叠在同一批骨骼上，表现为「只有手尖在动」
        controllers.add(new AnimationController<>(this, "main", 2, this::mainController));
    }

    /** 优先级：死亡 &gt; 一次性动作 &gt; 跑 / 走 / 待机。 */
    private PlayState mainController(AnimationState<MercuriusEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        RawAnimation action = switch (this.entityData.get(DATA_ACTION)) {
            case ACTION_WINDUP -> ANIM_WINDUP;
            case ACTION_DASH -> ANIM_DASH;
            case ACTION_STUN -> ANIM_STUN;
            case ACTION_BEACON -> ANIM_BEACON;
            case ACTION_COIL -> ANIM_COIL;
            case ACTION_STEAL -> ANIM_STEAL;
            case ACTION_STAFF_STRIKE -> ANIM_STAFF_STRIKE;
            default -> null;
        };
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        double speedSqr = this.getDeltaMovement().horizontalDistanceSqr();
        RawAnimation movement = speedSqr > 0.02D ? ANIM_RUN : (speedSqr > 4.0E-4D ? ANIM_WALK : ANIM_IDLE);
        double pace = movement == ANIM_IDLE ? 1 : Math.clamp(0.75 + Math.sqrt(speedSqr) * 1.65, 0.8, 1.45);
        state.getController().setAnimationSpeed(pace).setAnimation(movement);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作（只走服务端，实体数据自动同步到客户端）。 */
    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        if (!level().isClientSide && getAction() == ACTION_NONE) {
            playAction(ACTION_STAFF_STRIKE, 12);
        }
        return super.doHurtTarget(target);
    }

    private void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.actionTicks = ticks;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.actionTicks > 0) {
            if (--this.actionTicks == 0) {
                this.entityData.set(DATA_ACTION, ACTION_NONE);
            }
        }
    }

    // ================================================================== tick
    @Override
    protected void tickBossAi() {
        this.tickSkillCooldowns();
        this.tickTwilight();
        this.tickLeash();
        this.tickStolenItem();

        // 昼夜交替：校准到切换就进入 10 秒过渡期（移速 −60% + 虚弱）
        if (this.pollDaylightChange()) {
            this.startTwilight();
        }

        // P2 起、HP < 50%：召唤 2 个无攻击残影（一次性）
        if (this.getPhase() >= 2 && !this.decoysSpawned
                && this.getHealth() < this.getMaxHealth() * DECOY_HEALTH_RATIO) {
            this.decoysSpawned = true;
            this.summonClones(this.cloneCount(), true);
        }

        // 卡住 5 秒仍未脱困 → 传送回场地中心，保留阶段
        if (this.hasArena() && this.tickCount % 20 == 0) {
            Vec3 last = this.lastCheckPosition;
            if (last != null && last.distanceToSqr(this.position()) < 0.5D && this.getTarget() != null) {
                if (++this.stuckChecks >= 5) {
                    this.stuckChecks = 0;
                    this.returnToArenaCenter();
                }
            } else {
                this.stuckChecks = 0;
            }
            this.lastCheckPosition = this.position();
        }
    }

    @Nullable
    private Vec3 lastCheckPosition;
    private int stuckChecks;

    private void tickStolenItem() {
        if (this.stolenItem.isEmpty()) {
            return;
        }
        if (this.level().getGameTime() >= this.stolenExpiry) {
            this.dropStolenItem();
        }
    }

    /** 每位额外玩家 +1 个分身，上限 4（设计案第 6 章）。 */
    private int cloneCount() {
        int players = Math.max(1, this.nearbyPlayers(32.0D).size());
        return Math.min(4, 2 + (players - 1));
    }

    // ================================================================== 破防入口
    /**
     * 撞碎一枚钨锚钉：破块 + 音效。
     *
     * <p>冲刺的两条判定路径（位移包络箱扫描 / 双高度射线）共用这里，保证「碎了就是碎了」
     * 只有一种表现。</p>
     */
    void shatterAnchorPin(Level level, BlockPos pos) {
        level.destroyBlock(pos, false);
        level.playSound(null, pos, MNASounds.MERCURIUS_STUN.get(), SoundSource.BLOCKS, 1.2F, 1.4F);
    }

    /**
     * 冲刺撞上硬东西：中断冲刺、硬直 2 秒、进入破防，并把冲刺冷却重置。
     *
     * @param anchorPin true = 撞的是玩家放的钨锚钉（锚钉碎裂）；false = 撞场地围墙 / 硬方块
     */
    public void onDashImpact(boolean anchorPin) {
        this.setDashing(false);
        this.stun(DASH_STUN_TICKS);
        this.expose(DASH_STUN_TICKS);
        this.setSkillCooldown("dash", anchorPin ? 60 : 120);
        this.playAction(ACTION_STUN, DASH_STUN_TICKS);
        if (this.level() instanceof ServerLevel server) {
            double cx = this.getX();
            double cy = this.getY() + this.getBbHeight() * 0.42D;
            double cz = this.getZ();
            // 机械齿轮卡死崩齿爆发 + 冲击环 + 震屏
            VfxNetwork.clockworkBurst(server, cx, this.getY() + 0.18D, cz,
                    anchorPin ? 4.4F : 3.4F, anchorPin ? 4.5F : 0.0F, 18,
                    COLOR_AETHER_CYAN, COLOR_BRASS_GOLD, anchorPin ? 0.55F : 0.38F, 26.0F);
            VfxNetwork.shockwave(server, cx, this.getY() + 0.12D, cz,
                    0.45F, anchorPin ? 5.2F : 3.8F, 0.55F, 14,
                    COLOR_BRASS_GOLD, COLOR_CORE_WHITE, 0.0F, 0.0F);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_BRONZE_AMBER, 0.34F, 0.08F, 22, 0.04F),
                    cx, cy, cz, anchorPin ? 22 : 14, 0.7D, 0.7D, 0.7D, 0.24D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_BRASS_GOLD, 0.24F, 0.04F, 14, 0.03F),
                    cx, cy, cz, 26, 0.6D, 0.65D, 0.6D, 0.30D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.arc(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.72F, 7),
                    cx, cy, cz, anchorPin ? 12 : 8, 0.85D, 0.85D, 0.85D, 0.06D);
            server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_STUN.get(), SoundSource.HOSTILE, 1.3F, 0.8F);
        }
    }

    // ================================================================== 阶段
    @Override
    protected void onPhaseChanged(int from, int to) {
        super.onPhaseChanged(from, to);
        if (to >= 3) {
            // P3 入场一次：双蛇分身
            if (!this.clonesSpawned) {
                this.clonesSpawned = true;
                this.summonClones(this.cloneCount(), false);
            }
            // 移速 +10%（走基类的基准改法，避免被昼夜过渡还原掉）
            this.buffBaseMoveSpeed(1.1D);
        }
        if (this.level() instanceof ServerLevel server) {
            double cx = this.getX();
            double cy = this.getY();
            double cz = this.getZ();
            VfxNetwork.clockworkBurst(server, cx, cy + 0.15D, cz,
                    to >= 3 ? 6.0F : 4.8F, to >= 3 ? 8.5F : 5.5F, 24,
                    COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, to >= 3 ? 0.50F : 0.35F, 30.0F);
            VfxNetwork.clockworkSigil(server, cx, cy + 0.06D, cz,
                    to >= 3 ? 5.2F : 3.8F, 4.0F, 32, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.36F, 0.08F, 26, -0.01F),
                    cx, cy + 1.4D, cz, 24, 1.2D, 1.1D, 1.2D, 0.16D);
            server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_APPEAR.get(), SoundSource.HOSTILE, 1.0F, to >= 3 ? 0.7F : 1.0F);
        }
    }

    // ================================================================== 分身体检
    private void summonClones(int count, boolean decoy) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        VfxNetwork.clockworkSigil(server, this.getX(), this.getY() + 0.06D, this.getZ(),
                3.6F, 3.2F, 24, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
        for (int i = 0; i < count; i++) {
            MercuriusCloneEntity clone = MNAEntityTypes.MERCURIUS_CLONE.get().create(server);
            if (clone == null) {
                return;
            }
            clone.configure(this, decoy);
            double angle = (Math.PI * 2.0D / Math.max(1, count)) * i;
            double sx = this.getX() + Math.cos(angle) * 2.5D;
            double sz = this.getZ() + Math.sin(angle) * 2.5D;
            clone.moveTo(sx, this.getY(), sz, this.getYRot(), 0.0F);
            server.addFreshEntity(clone);
            this.summons.put(clone.getUUID(), decoy);
            VfxNetwork.warpMatrix(server, sx, this.getY() + 0.06D, sz,
                    1.35F, 3.8F, 18, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
        }
        server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_APPEAR.get(), SoundSource.HOSTILE, 0.8F, 1.4F);
        VfxNetwork.forceParticles(server,
                TechParticleOptions.gear(COLOR_AETHER_CYAN, COLOR_BRASS_GOLD, 0.28F, 0.05F, 20, -0.01F),
                this.getX(), this.getY() + 1.2D, this.getZ(), 22, 1.5D, 1.1D, 1.5D, 0.12D);
        VfxNetwork.forceParticles(server,
                TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.20F, 0.03F, 14, 0.0F),
                this.getX(), this.getY() + 1.2D, this.getZ(), 24, 1.3D, 1.0D, 1.3D, 0.16D);
    }

    /** 分身 / 残影死亡回调：攻击型分身全部清完 → 真身破防 3 秒（验收清单）。 */
    public void onSummonDied(UUID summonId, boolean decoy) {
        this.summons.remove(summonId);
        if (decoy) {
            return;
        }
        boolean anyAlive = false;
        for (Map.Entry<UUID, Boolean> entry : this.summons.entrySet()) {
            if (!entry.getValue()) {
                anyAlive = true;
                break;
            }
        }
        if (!anyAlive) {
            this.expose(60);
        }
    }

    @Override
    protected void clearSummons() {
        if (this.level() instanceof ServerLevel server) {
            for (UUID id : this.summons.keySet()) {
                var entity = server.getEntity(id);
                if (entity != null) {
                    entity.discard();
                }
            }
        }
        this.summons.clear();
        this.clonesSpawned = false;
        this.decoysSpawned = false;
    }

    // ================================================================== 窃取
    /** 冲刺命中玩家时调用：取走主手物品，10 秒后掉回地面。 */
    public void trySteal(Player player) {
        if (this.getPhase() < 2 || !this.isSkillReady("steal")) {
            return;
        }
        // 手里已经攥着一件就不许再偷：否则连着两次冲刺会把上一件覆盖掉（物品凭空消失）。
        if (!this.stolenItem.isEmpty()) {
            return;
        }
        ItemStack main = player.getMainHandItem();
        if (main.isEmpty()) {
            return;
        }
        this.stolenItem = main.copy();
        this.stolenOwner = player.getUUID();
        this.stolenExpiry = this.level().getGameTime() + STOLEN_RETURN_TICKS;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        this.setSkillCooldown("steal", 300);
        // 冲刺途中顺手窃取时不打断冲刺矛突动作，只叠加速度窃取闪光
        if (!this.isDashing()) {
            this.playAction(ACTION_STEAL, 12);
        }
        player.displayClientMessage(Component.translatable(
                "message.northstar_planet_addon.mercurius.stolen").withStyle(ChatFormatting.GOLD), true);
        if (this.level() instanceof ServerLevel server) {
            VfxNetwork.shockwave(server, player.getX(), player.getY() + 1.0D, player.getZ(),
                    0.25F, 2.2F, 0.25F, 10, COLOR_AETHER_CYAN, COLOR_BRASS_GOLD, 0.16F, 14.0F);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.24F, 0.05F, 14, 0.0F),
                    player.getX(), player.getY() + 1.1D, player.getZ(), 10, 0.45D, 0.45D, 0.45D, 0.14D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.arc(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.55F, 6),
                    player.getX(), player.getY() + 1.1D, player.getZ(), 6, 0.4D, 0.4D, 0.4D, 0.04D);
            server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_STEAL.get(), SoundSource.HOSTILE, 1.2F, 1.2F);
        }
    }

    private void dropStolenItem() {
        if (!this.stolenItem.isEmpty()) {
            this.spawnAtLocation(this.stolenItem, 0.5F);
        }
        this.stolenItem = ItemStack.EMPTY;
        this.stolenOwner = null;
        this.stolenExpiry = 0L;
    }

    /**
     * 脱战重置：先把偷来的东西还回地面（WP-4.1）。
     *
     * <p>原来只有 {@link #die} 会吐，脱战重置直接把 {@code stolenItem} 丢在字段里没人管 ——
     * 玩家的主手物品就此蒸发，而 Boss 回到满血继续打。重置时必须一起还。</p>
     */
    @Override
    protected void resetEncounter() {
        this.setDashing(false);
        this.dropStolenItem();
        this.setSkillCooldown("steal", 0);
        super.resetEncounter();
    }

    @Override
    public void die(DamageSource source) {
        this.setDashing(false);
        this.dropStolenItem();
        this.clearSummons();
        if (this.level() instanceof ServerLevel server) {
            VfxNetwork.clockworkBurst(server, this.getX(), this.getY() + 0.2D, this.getZ(),
                    5.8F, 9.5F, 28, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.60F, 34.0F);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_BRONZE_AMBER, 0.38F, 0.08F, 32, 0.03F),
                    this.getX(), this.getY() + 1.5D, this.getZ(), 32, 1.1D, 1.2D, 1.1D, 0.26D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.26F, 0.03F, 18, 0.01F),
                    this.getX(), this.getY() + 1.5D, this.getZ(), 30, 1.0D, 1.1D, 1.0D, 0.28D);
            server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_DEATH.get(), SoundSource.HOSTILE, 1.5F, 0.7F);
        }
        super.die(source);
    }

    // ================================================================== 存档
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("MercuryDecoysSpawned", this.decoysSpawned);
        tag.putBoolean("MercuryClonesSpawned", this.clonesSpawned);
        if (!this.stolenItem.isEmpty()) {
            tag.put("MercuryStolenItem", this.stolenItem.save(this.registryAccess()));
            tag.putLong("MercuryStolenExpiry", this.stolenExpiry);
            if (this.stolenOwner != null) {
                tag.putUUID("MercuryStolenOwner", this.stolenOwner);
            }
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.decoysSpawned = tag.getBoolean("MercuryDecoysSpawned");
        this.clonesSpawned = tag.getBoolean("MercuryClonesSpawned");
        if (tag.contains("MercuryStolenItem")) {
            this.stolenItem = ItemStack.parseOptional(this.registryAccess(), tag.getCompound("MercuryStolenItem"));
            this.stolenExpiry = tag.getLong("MercuryStolenExpiry");
            this.stolenOwner = tag.contains("MercuryStolenOwner") ? tag.getUUID("MercuryStolenOwner") : null;
        }
    }

    // ================================================================== 音效
    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return MNASounds.MERCURIUS_APPEAR.get();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return MNASounds.MERCURIUS_STUN.get();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return MNASounds.MERCURIUS_DEATH.get();
    }

    // ================================================================== 技能：直线冲刺
    /**
     * 直线冲刺（设计案 3.3）：前摇 1.2 秒画红色预警线 → 8 tick 位移 1.4 格/tick（约 11 格）+
     * 每 tick 逐格 raycast。撞钨锚钉 / 撞硬方块 → 中断 + 硬直；撞玩家 → 12 伤害 + 强击退 + 窃取判定。
     */
    private static final class DashGoal extends SkillGoal {

        private static final double DASH_SPEED = 1.4D;
        private static final int DASH_TICKS = 8;
        /** 8 tick 高速突进 + 4 tick 刹停收杖余韵（与 mercurius.animation.json 的 0.6s dash 对齐）。 */
        private static final int DASH_ANIM_TICKS = DASH_TICKS + 4;
        private static final float DASH_DAMAGE = 12.0F;
        /** 腰 / 脚两个采样高度（从脚底算起）。 */
        private static final double[] DASH_RAY_HEIGHTS = {0.4D, 1.5D};
        /** 包络箱外扩容差：贴边擦过的锚钉也要算撞上。 */
        private static final double ANCHOR_SWEEP_INFLATE = 0.2D;

        private final MercuriusEntity mercurius;
        private Vec3 direction = Vec3.ZERO;
        private final Set<UUID> hitPlayers = new HashSet<>();

        DashGoal(MercuriusEntity boss) {
            super(boss, "dash", 120, 24, DASH_TICKS);
            this.mercurius = boss;
        }

        @Override
        protected int cooldownTicks() {
            // P2 起冲刺冷却 −1 秒
            return this.mercurius.getPhase() >= 2 ? 100 : 120;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            double distance = this.mercurius.distanceTo(target);
            return distance >= 4.0D && distance <= 20.0D;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (!(this.mercurius.level() instanceof ServerLevel server)) {
                return;
            }
            Vec3 from = this.mercurius.position();
            if (elapsed == 1) {
                // 冲刺前摇动画与脚下机械齿轮法阵同时展开（1.2 秒 = 24 tick，和动画长度对齐）
                this.mercurius.playAction(ACTION_WINDUP, 24);
                VfxNetwork.clockworkSigil(server, from.x, from.y + 0.05D, from.z,
                        2.35F, 0.0F, 24, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
            }
            if (elapsed % 3 != 0) {
                return;
            }
            // 机械齿轮蓄力弹道预警线：沿锁定方向投射 11.2 格（与实际冲刺距离严格一致）
            Vec3 flat = new Vec3(target.getX() - from.x, 0.0D, target.getZ() - from.z);
            double dist = flat.length();
            if (dist < 1.0E-3D) {
                return;
            }
            Vec3 dir = flat.scale(1.0D / dist);
            double lineLen = Math.max(Math.min(dist, DASH_SPEED * DASH_TICKS), Math.min(dist + 2.0D, DASH_SPEED * DASH_TICKS));
            boolean urgent = elapsed >= 15;
            int steps = 14;
            for (int i = 1; i <= steps; i++) {
                double frac = i / (double) steps;
                double px = from.x + dir.x * (lineLen * frac);
                double py = from.y + 0.14D;
                double pz = from.z + dir.z * (lineLen * frac);
                TechParticleOptions opt = (i % 3 == 0)
                        ? TechParticleOptions.glow(COLOR_BRASS_GOLD, COLOR_WARN_CRIMSON,
                                urgent ? 0.24F : 0.18F, 0.04F, 7, 0.0F)
                        : TechParticleOptions.spark(urgent ? COLOR_CORE_WHITE : COLOR_WARN_CRIMSON,
                                COLOR_WARN_CRIMSON, urgent ? 0.20F : 0.15F, 0.03F, 6, 0.0F);
                VfxNetwork.forceParticles(server, opt, px, py, pz, 1, 0.02D, 0.0D, 0.02D, 0.0D);
            }
            // 落点脉冲光环 + 蓄力齿轮上弦音
            double endX = from.x + dir.x * lineLen;
            double endZ = from.z + dir.z * lineLen;
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.ring(urgent ? COLOR_WARN_CRIMSON : COLOR_BRASS_GOLD,
                            COLOR_AETHER_CYAN, 0.52F, 0.14F, 7),
                    endX, from.y + 0.16D, endZ, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            float pitch = 1.05F + (elapsed / 24.0F) * 0.45F;
            server.playSound(null, this.mercurius.blockPosition(), MNASounds.MERCURIUS_WINDUP.get(),
                    SoundSource.HOSTILE, 0.85F, pitch);
        }

        @Override
        protected void cast(LivingEntity target) {
            Vec3 delta = target.position().subtract(this.mercurius.position());
            Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
            this.direction = flat.lengthSqr() < 1.0E-4D ? Vec3.ZERO : flat.normalize();
            this.hitPlayers.clear();
            this.mercurius.faceDirection(this.direction);
            this.mercurius.setDashing(true);
            this.mercurius.playAction(ACTION_DASH, DASH_ANIM_TICKS);
            if (this.mercurius.level() instanceof ServerLevel server) {
                double sx = this.mercurius.getX();
                double sy = this.mercurius.getY();
                double sz = this.mercurius.getZ();
                // 发条弹射起跳：齿轮爆发 + 羽翼冲击波 + 飞溅鎏金齿轮
                VfxNetwork.clockworkBurst(server, sx, sy + 0.14D, sz,
                        2.7F, 0.0F, 12, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.24F, 20.0F);
                VfxNetwork.shockwave(server, sx, sy + 0.10D, sz,
                        0.4F, 3.4F, 0.35F, 10, COLOR_AETHER_CYAN, COLOR_CORE_WHITE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_BRONZE_AMBER, 0.30F, 0.06F, 16, 0.02F),
                        sx, sy + 1.1D, sz, 12, 0.5D, 0.55D, 0.5D, 0.18D);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.22F, 0.03F, 10, 0.0F),
                        sx, sy + 1.2D, sz, 16, 0.45D, 0.6D, 0.45D, 0.22D);
                server.playSound(null, this.mercurius.blockPosition(), MNASounds.MERCURIUS_DASH.get(),
                        SoundSource.HOSTILE, 1.4F, 1.0F);
            }
        }

        @Override
        protected void onCastTick(LivingEntity target, int elapsed) {
            if (this.direction == Vec3.ZERO) {
                return;
            }
            Level level = this.mercurius.level();
            Vec3 step = this.direction.scale(DASH_SPEED);

            // 1) 位移包络箱逐格扫钨锚钉：锚钉是一格高的细柱，纯射线会从它上面/旁边漏过去，
            //    「撞钉必硬直」的验收项就变成了运气。
            BlockPos pin = this.findAnchorPin(level, step);
            if (pin != null) {
                this.mercurius.shatterAnchorPin(level, pin);
                this.mercurius.onDashImpact(true);
                return;
            }

            // 2) 腰 / 脚两个高度各打一条射线：冲刺不穿墙（设计案第 9 章「冲刺穿墙」风险项），
            //    但只用眼高一条射线会漏掉一格高的矮墙与台阶。
            for (double height : DASH_RAY_HEIGHTS) {
                Vec3 from = this.mercurius.position().add(0.0D, height, 0.0D);
                Vec3 to = from.add(step);
                BlockHitResult blockHit = level.clip(new ClipContext(from, to,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.mercurius));
                if (blockHit.getType() == HitResult.Type.MISS) {
                    continue;
                }
                BlockPos pos = blockHit.getBlockPos();
                BlockState state = level.getBlockState(pos);
                if (state.is(MNABlocks.TUNGSTEN_ANCHOR_PIN.get())) {
                    this.mercurius.shatterAnchorPin(level, pos);
                } else if (state.isAir()) {
                    continue;
                }
                // 撞钉与撞墙都算「撞上硬东西」，区别只在锚钉会碎、冷却更短。
                this.mercurius.onDashImpact(state.is(MNABlocks.TUNGSTEN_ANCHOR_PIN.get()));
                return;
            }

            // 命中玩家：宽度 1.6，一次冲刺每名玩家只吃一次
            for (Player player : this.mercurius.nearbyPlayers(1.6D)) {
                if (!this.hitPlayers.add(player.getUUID())) {
                    continue;
                }
                this.mercurius.hurtWithSkill(player, DASH_DAMAGE);
                Vec3 push = this.direction.scale(1.6D);
                player.push(push.x, 0.35D, push.z);
                player.hurtMarked = true;
                if (level instanceof ServerLevel server) {
                    float yawDeg = (float) (Mth.atan2(this.direction.z, this.direction.x) * (180.0D / Math.PI)) - 90.0F;
                    VfxNetwork.slashArc(server, player.getX(), player.getY() + 1.05D, player.getZ(),
                            yawDeg, 2.0F, 125.0F, 9, COLOR_BRASS_GOLD, COLOR_CORE_WHITE);
                    VfxNetwork.forceParticles(server,
                            TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_BRASS_GOLD, 0.24F, 0.03F, 11, 0.02F),
                            player.getX(), player.getY() + 1.1D, player.getZ(), 14, 0.35D, 0.4D, 0.35D, 0.24D);
                }
                this.mercurius.trySteal(player);
            }

            Vec3 prevPos = this.mercurius.position();
            this.mercurius.move(MoverType.SELF, step);
            Vec3 nextPos = this.mercurius.position();
            this.mercurius.faceDirection(this.direction);

            // 3D 机械奇幻冲刺拖尾段（流光带 + 双螺旋奥术流 + 沿程垂直自旋齿轮环 + 尾流齿轮粒子）
            if (level instanceof ServerLevel server && nextPos.distanceToSqr(prevPos) > 0.01D) {
                VfxNetwork.dashTrail(server,
                        prevPos.x, prevPos.y + 1.35D, prevPos.z,
                        nextPos.x, nextPos.y + 1.35D, nextPos.z,
                        12, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
                double midX = (prevPos.x + nextPos.x) * 0.5D;
                double midY = (prevPos.y + nextPos.y) * 0.5D + 1.25D;
                double midZ = (prevPos.z + nextPos.z) * 0.5D;
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.26F, 0.05F, 13, 0.01F),
                        midX, midY, midZ, 3, 0.35D, 0.45D, 0.35D, 0.06D);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.spark(COLOR_CORE_WHITE, COLOR_AETHER_CYAN, 0.18F, 0.02F, 9, 0.0F),
                        midX, midY, midZ, 5, 0.32D, 0.42D, 0.32D, 0.09D);
            }
        }

        @Override
        protected void onStop() {
            this.mercurius.setDashing(false);
            // 自然冲刺结束进入刹停收杖动作时，脚下扬起一圈细碎齿轮与金青制动火花
            if (!this.mercurius.isStunned() && this.mercurius.level() instanceof ServerLevel server
                    && this.direction != Vec3.ZERO) {
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_BRONZE_AMBER, 0.22F, 0.05F, 12, 0.02F),
                        this.mercurius.getX(), this.mercurius.getY() + 0.35D, this.mercurius.getZ(),
                        6, 0.45D, 0.15D, 0.45D, 0.10D);
            }
            this.direction = Vec3.ZERO;
        }

        /**
         * 在「当前碰撞箱 ∪ 这一 tick 的位移」这个包络箱里逐格找钨锚钉。
         *
         * <p>只扫这一步的包络（约 3×3×3 格），不是全场搜索 —— 冲刺每 tick 一次，成本必须可忽略。</p>
         */
        @Nullable
        private BlockPos findAnchorPin(Level level, Vec3 step) {
            AABB sweep = this.mercurius.getBoundingBox().expandTowards(step).inflate(ANCHOR_SWEEP_INFLATE);
            int minX = Mth.floor(sweep.minX);
            int maxX = Mth.floor(sweep.maxX);
            int minY = Mth.floor(sweep.minY);
            int maxY = Mth.floor(sweep.maxY);
            int minZ = Mth.floor(sweep.minZ);
            int maxZ = Mth.floor(sweep.maxZ);
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        cursor.set(x, y, z);
                        if (level.getBlockState(cursor).is(MNABlocks.TUNGSTEN_ANCHOR_PIN.get())) {
                            return cursor.immutable();
                        }
                    }
                }
            }
            return null;
        }
    }

    // ================================================================== 技能：信标投掷
    /**
     * 信标投掷（设计案 3.3）：距离 &gt; 12 格时抬手 0.8 秒，三枚抛物线信标落地生成 3×3 迟缓区。
     */
    private static final class BeaconThrowGoal extends SkillGoal {

        private final MercuriusEntity mercurius;

        BeaconThrowGoal(MercuriusEntity boss) {
            super(boss, "beacon", 240, 16, 0);
            this.mercurius = boss;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            return this.mercurius.distanceTo(target) > 12.0D;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (elapsed == 1) this.mercurius.playAction(ACTION_BEACON, 26);
        }

        @Override
        protected void cast(LivingEntity target) {
            if (!(this.mercurius.level() instanceof ServerLevel server)) {
                return;
            }
            Vec3 eye = this.mercurius.getEyePosition();
            Vec3 aim = target.getEyePosition().subtract(eye);
            Vec3 flat = new Vec3(aim.x, 0.0D, aim.z);
            if (flat.lengthSqr() < 1.0E-4D) {
                return;
            }
            Vec3 dir = flat.normalize();
            for (int i = -1; i <= 1; i++) {
                double angle = Math.toRadians(i * 7.0D);
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                double dx = dir.x * cos - dir.z * sin;
                double dz = dir.x * sin + dir.z * cos;
                com.suwako.northstarplanetaddon.mercury.entity.MessengerBeaconEntity beacon =
                        new com.suwako.northstarplanetaddon.mercury.entity.MessengerBeaconEntity(server, this.mercurius);
                beacon.setPos(eye.x, eye.y - 0.2D, eye.z);
                beacon.shoot(dx, 0.12D, dz, 1.05F, 1.2F);
                server.addFreshEntity(beacon);
            }
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.24F, 0.05F, 14, 0.0F),
                    eye.x, eye.y - 0.15D, eye.z, 8, 0.35D, 0.25D, 0.35D, 0.12D);
            server.playSound(null, this.mercurius.blockPosition(), MNASounds.MERCURIUS_WINDUP.get(),
                    SoundSource.HOSTILE, 1.0F, 0.8F);
        }
    }

    // ================================================================== 技能：环形缠绕
    /**
     * 缠绕（设计案 3.3，P3 起）：半径 5 的环形冲击波，10 伤害；跳跃（离地）可规避。
     */
    private static final class CoilBurstGoal extends SkillGoal {

        private static final double RADIUS = 5.0D;
        private static final float DAMAGE = 10.0F;

        private final MercuriusEntity mercurius;

        CoilBurstGoal(MercuriusEntity boss) {
            super(boss, "coil", 200, 30, 0);
            this.mercurius = boss;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            return this.mercurius.getPhase() >= 3 && this.mercurius.distanceTo(target) <= RADIUS;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (!(this.mercurius.level() instanceof ServerLevel server)) {
                return;
            }
            if (elapsed == 1) {
                // 缠绕前摇 1.5 秒：杖举过头顶 → 砸地，地面展开半径 5 机械齿轮法阵预警
                this.mercurius.playAction(ACTION_COIL, 42);
                VfxNetwork.clockworkSigil(server,
                        this.mercurius.getX(), this.mercurius.getY() + 0.06D, this.mercurius.getZ(),
                        (float) RADIUS, 0.0F, 30, COLOR_BRASS_GOLD, COLOR_AETHER_CYAN);
            }
            if (elapsed % 3 != 0) {
                return;
            }
            double base = this.mercurius.getY() + 0.16D;
            for (int i = 0; i < 12; i++) {
                double angle = Math.PI * 2.0D * i / 12.0D + elapsed * 0.08D;
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.spark(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.20F, 0.04F, 8, 0.0F),
                        this.mercurius.getX() + Math.cos(angle) * RADIUS,
                        base,
                        this.mercurius.getZ() + Math.sin(angle) * RADIUS,
                        1, 0.02D, 0.04D, 0.02D, 0.02D);
            }
        }

        @Override
        protected void cast(LivingEntity target) {
            for (Player player : this.mercurius.nearbyPlayers(RADIUS)) {
                // 跳跃可规避：离地就不吃这一跳
                if (!player.onGround()) {
                    continue;
                }
                this.mercurius.hurtWithSkill(player, DAMAGE);
            }
            if (this.mercurius.level() instanceof ServerLevel server) {
                double cx = this.mercurius.getX();
                double cy = this.mercurius.getY();
                double cz = this.mercurius.getZ();
                VfxNetwork.shockwave(server, cx, cy + 0.12D, cz,
                        0.6F, (float) RADIUS + 0.45F, 0.65F, 14,
                        COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.45F, 26.0F);
                VfxNetwork.clockworkBurst(server, cx, cy + 0.16D, cz,
                        (float) RADIUS, 0.0F, 18,
                        COLOR_AETHER_CYAN, COLOR_BRASS_GOLD, 0.0F, 0.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.gear(COLOR_BRASS_GOLD, COLOR_AETHER_CYAN, 0.34F, 0.06F, 20, 0.02F),
                        cx, cy + 0.45D, cz, 22, 1.8D, 0.3D, 1.8D, 0.22D);
                server.playSound(null, this.mercurius.blockPosition(), MNASounds.MERCURIUS_DASH.get(),
                        SoundSource.HOSTILE, 1.2F, 0.6F);
            }
        }
    }

    /** 调试 / HUD 用的一行状态。 */
    @Override
    public String debugLines() {
        return super.debugLines() + " exposed=" + this.getExposedTicks() + " stun=" + this.getStunTicks()
                + " twilight=" + this.getTwilightTicks() + " summons=" + this.summons.size()
                + " stolen=" + (this.stolenItem.isEmpty() ? "-" : this.stolenItem.getItem());
    }
}
