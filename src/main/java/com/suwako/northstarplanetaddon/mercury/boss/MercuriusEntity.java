package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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
import org.joml.Vector3f;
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
    private static final RawAnimation ANIM_STEAL =
            RawAnimation.begin().then("steal", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private static final int ACTION_NONE = 0;
    private static final int ACTION_WINDUP = 1;
    private static final int ACTION_DASH = 2;
    private static final int ACTION_STUN = 3;
    private static final int ACTION_BEACON = 4;
    private static final int ACTION_COIL = 5;
    private static final int ACTION_STEAL = 6;

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(MercuriusEntity.class, EntityDataSerializers.INT);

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
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：多控制器会按注册顺序叠在同一批骨骼上，表现为「只有手尖在动」
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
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
            default -> null;
        };
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        double speedSqr = this.getDeltaMovement().horizontalDistanceSqr();
        RawAnimation movement = speedSqr > 0.02D ? ANIM_RUN : (speedSqr > 4.0E-4D ? ANIM_WALK : ANIM_IDLE);
        state.getController().setAnimationSpeed(1.0D).setAnimation(movement);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作（只走服务端，实体数据自动同步到客户端）。 */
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
        this.stun(DASH_STUN_TICKS);
        this.expose(DASH_STUN_TICKS);
        this.setSkillCooldown("dash", anchorPin ? 60 : 120);
        this.playAction(ACTION_STUN, DASH_STUN_TICKS);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CRIT,
                    this.getX(), this.getY() + this.getBbHeight() * 0.4D, this.getZ(), 30, 0.5D, 0.6D, 0.5D, 0.4D);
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
            server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_APPEAR.get(), SoundSource.HOSTILE, 1.0F, to >= 3 ? 0.7F : 1.0F);
        }
    }

    // ================================================================== 分身体检
    private void summonClones(int count, boolean decoy) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        for (int i = 0; i < count; i++) {
            MercuriusCloneEntity clone = MNAEntityTypes.MERCURIUS_CLONE.get().create(server);
            if (clone == null) {
                return;
            }
            clone.configure(this, decoy);
            double angle = (Math.PI * 2.0D / Math.max(1, count)) * i;
            clone.moveTo(this.getX() + Math.cos(angle) * 2.5D, this.getY(),
                    this.getZ() + Math.sin(angle) * 2.5D, this.getYRot(), 0.0F);
            server.addFreshEntity(clone);
            this.summons.put(clone.getUUID(), decoy);
        }
        server.playSound(null, this.blockPosition(), MNASounds.MERCURIUS_APPEAR.get(), SoundSource.HOSTILE, 0.8F, 1.4F);
        server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0D, this.getZ(),
                40, 1.2D, 1.2D, 1.2D, 0.15D);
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
        this.playAction(ACTION_STEAL, 12);
        player.displayClientMessage(Component.translatable(
                "message.northstar_planet_addon.mercurius.stolen").withStyle(ChatFormatting.GOLD), true);
        if (this.level() instanceof ServerLevel server) {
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
        this.dropStolenItem();
        this.setSkillCooldown("steal", 0);
        super.resetEncounter();
    }

    @Override
    public void die(DamageSource source) {
        this.dropStolenItem();
        this.clearSummons();
        if (this.level() instanceof ServerLevel server) {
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
        private static final float DASH_DAMAGE = 12.0F;
        /** 腰 / 脚两个采样高度（从脚底算起）。 */
        private static final double[] DASH_RAY_HEIGHTS = {0.4D, 1.5D};
        /** 包络箱外扩容差：贴边擦过的锚钉也要算撞上。 */
        private static final double ANCHOR_SWEEP_INFLATE = 0.2D;
        private static final DustParticleOptions WARNING_DUST =
                new DustParticleOptions(new Vector3f(1.0F, 0.16F, 0.10F), 1.1F);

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
            if (elapsed == 1) {
                // 冲刺前摇动画与红线同时开始（1.2 秒 = 24 tick，和动画长度对齐）
                this.mercurius.playAction(ACTION_WINDUP, 24);
            }
            if (elapsed % 3 != 0) {
                return;
            }
            Vec3 from = this.mercurius.position();
            Vec3 to = target.position();
            int steps = 14;
            for (int i = 1; i <= steps; i++) {
                double t = i / (double) steps;
                server.sendParticles(WARNING_DUST,
                        from.x + (to.x - from.x) * t,
                        from.y + 0.12D,
                        from.z + (to.z - from.z) * t,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
            server.playSound(null, this.mercurius.blockPosition(), MNASounds.MERCURIUS_WINDUP.get(),
                    SoundSource.HOSTILE, 0.9F, 1.2F);
        }

        @Override
        protected void cast(LivingEntity target) {
            Vec3 delta = target.position().subtract(this.mercurius.position());
            Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
            this.direction = flat.lengthSqr() < 1.0E-4D ? Vec3.ZERO : flat.normalize();
            this.hitPlayers.clear();
            this.mercurius.playAction(ACTION_DASH, DASH_TICKS);
            if (this.mercurius.level() instanceof ServerLevel server) {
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
                this.mercurius.trySteal(player);
            }
            this.mercurius.move(MoverType.SELF, step);
            this.mercurius.faceTarget(target);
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
        protected void cast(LivingEntity target) {
            if (!(this.mercurius.level() instanceof ServerLevel server)) {
                return;
            }
            this.mercurius.playAction(ACTION_BEACON, 16);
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
        private static final DustParticleOptions RING_DUST =
                new DustParticleOptions(new Vector3f(0.85F, 0.95F, 0.35F), 1.0F);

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
            if (elapsed == 1) {
                // 缠绕前摇 1.5 秒：杖举过头顶 → 砸地
                this.mercurius.playAction(ACTION_COIL, 30);
            }
            if (!(this.mercurius.level() instanceof ServerLevel server) || elapsed % 2 != 0) {
                return;
            }
            double base = this.mercurius.getY() + 0.15D;
            for (int i = 0; i < 24; i++) {
                double angle = Math.PI * 2.0D * i / 24.0D + elapsed * 0.05D;
                server.sendParticles(RING_DUST,
                        this.mercurius.getX() + Math.cos(angle) * RADIUS,
                        base,
                        this.mercurius.getZ() + Math.sin(angle) * RADIUS,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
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
                server.sendParticles(ParticleTypes.EXPLOSION,
                        this.mercurius.getX(), this.mercurius.getY() + 0.4D, this.mercurius.getZ(),
                        3, 1.2D, 0.2D, 1.2D, 0.0D);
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
