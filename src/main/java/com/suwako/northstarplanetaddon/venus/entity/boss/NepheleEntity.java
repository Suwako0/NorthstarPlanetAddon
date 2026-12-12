package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.combat.WeakPoint;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.VenusWorldState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.phys.AABB;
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

import java.util.List;

import static com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.SUMMON_TAG;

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
 * <p>招式：云爆弹（8 伤害 / 4 格圆）、尾扫（12 / 正后方 6 格）、俯冲（16 / 直线 20 格）、
 * 召唤云帆鳐（3 只）。冷却与前摇照搬 4.2 节招式表，粒子与音效用于提示前摇
 * （前摇同样是弱点暴露条件）。</p>
 */
public class NepheleEntity extends AbstractBossEntity implements GeoEntity {

    /** 云爆弹：8 伤害、4 格圆、冷却 5s、前摇 1.0s（原 8s 太慢，玩家常常等不到一个招式）。 */
    private static final int CLOUD_BOMB_CD = 100;
    private static final int CLOUD_BOMB_WINDUP = 20;
    private static final double CLOUD_BOMB_RADIUS = 4.0D;
    private static final float CLOUD_BOMB_DAMAGE = 8.0F;

    /** 尾扫：12 伤害、正后方 6 格、冷却 10s。 */
    private static final int TAIL_SWEEP_CD = 200;
    private static final float TAIL_SWEEP_DAMAGE = 12.0F;

    /** 召唤云帆鳐：3 只、冷却 20s。 */
    private static final int SUMMON_CD = 400;

    /** 俯冲：16 伤害、直线 20 格、冷却 30s、前摇 1.5s（仅 P2 之后）。 */
    private static final int DIVE_CD = 600;
    private static final int DIVE_WINDUP = 30;
    private static final float DIVE_DAMAGE = 16.0F;

    // ------------------------------------------------------------------ 动画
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

    /** 当前正在播放的一次性动作（同步给客户端，驱动动画控制器）。 */
    private static final int ACTION_NONE = 0;
    private static final int ACTION_BOMB = 1;
    private static final int ACTION_DIVE = 2;
    private static final int ACTION_SWEEP = 3;
    private static final int ACTION_SUMMON = 4;
    private static final int ACTION_PHASE = 5;
    private static final int ACTION_PLATE = 6;

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(NepheleEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private int actionTicks;

    private int cloudBombTicks = CLOUD_BOMB_CD;
    private int tailSweepTicks = TAIL_SWEEP_CD;
    private int summonTicks = SUMMON_CD;
    private int diveTicks = DIVE_CD;
    private int windupTicks;
    private int windupMove;
    private Vec3 diveDirection = Vec3.ZERO;
    /** 云爆弹锁定的落点：在蓄力开始那一刻定格，玩家看着预警圈还有机会走开（WP-6.3）。 */
    private Vec3 bombTarget = Vec3.ZERO;
    /** 召唤上场的云帆鳐（用于计算同时存在数）。 */
    private final java.util.List<java.util.UUID> summons = new java.util.ArrayList<>();
    /** 同时存在的召唤物上限。 */
    private static final int MAX_SUMMONS = 4;

    public NepheleEntity(EntityType<? extends NepheleEntity> type, Level level) {
        super(type, level, 4, 120.0F, BossEvent.BossBarColor.PURPLE);
        this.setNoGravity(true);
        this.moveControl = new net.minecraft.world.entity.ai.control.FlyingMoveControl(this, 20, true);
        // 尾部散热口常驻暴露；背部两个气囊只在 P3 暴露
        // 尾巴静止姿态已抬到躯干中线（y≈1.9 格），弱点跟着上移，否则判定球会飘在尾巴下方
        this.addWeakPoint("tail_vent", new Vec3(0.0D, 1.9D, 4.2D), 1.2D, WeakPoint.ALWAYS);
        this.addWeakPoint("air_sac_left", new Vec3(-1.6D, 2.2D, -0.4D), 1.2D, WeakPoint.PHASE_3);
        this.addWeakPoint("air_sac_right", new Vec3(1.6D, 2.2D, -0.4D), 1.2D, WeakPoint.PHASE_3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
    }

    // ------------------------------------------------------------------ GeckoLib 动画接线
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器（多控制器会抢骨骼，见 minecraft-geckolib-animation-delivery §3）
        controllers.add(new AnimationController<>(this, "main", 4, this::mainController));
    }

    /** 优先级：死亡 > 一次性动作 > 阶段循环（P1 用 idle，P2 起用 fly）。 */
    private PlayState mainController(AnimationState<NepheleEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        RawAnimation action = switch (this.entityData.get(DATA_ACTION)) {
            case ACTION_BOMB -> ANIM_BOMB;
            case ACTION_DIVE -> ANIM_DIVE;
            case ACTION_SWEEP -> ANIM_SWEEP;
            case ACTION_SUMMON -> ANIM_SUMMON;
            case ACTION_PHASE -> ANIM_PHASE;
            case ACTION_PLATE -> ANIM_PLATE;
            default -> null;
        };
        if (action != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(action);
            return PlayState.CONTINUE;
        }
        state.getController().setAnimationSpeed(1.0D)
                .setAnimation(this.getPhase() >= 2 ? ANIM_FLY : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作：只走服务端，实体数据自动同步到客户端。 */
    private void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.actionTicks = ticks;
        }
    }

    @Override
    protected void onPhaseChanged(int from, int to) {
        super.onPhaseChanged(from, to);
        // 换阶段 30 tick 无敌演出 = 光环分裂（P2）/ 断裂下垂（P3）
        this.playAction(ACTION_PHASE, 30);
    }

    @Override
    protected void onPlateBroken(int index) {
        super.onPlateBroken(index);
        // 单块冰晶甲片碎裂：受击后仰 + 对应 plate 骨抖动（动画里四块一起抖，视觉上够用）
        this.playAction(ACTION_PLATE, 12);
        if (this.level() instanceof ServerLevel serverLevel) {
            SkillFx.broadcast(serverLevel, ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 3.6D, this.getZ(),
                    26, 2.4D, 0.8D, 2.4D, 0.06D);
            SkillFx.broadcast(serverLevel, ParticleTypes.ITEM_SNOWBALL, this.getX(), this.getY() + 3.6D, this.getZ(),
                    14, 2.0D, 0.6D, 2.0D, 0.12D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE,
                    2.2F, 0.7F);
        }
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

    @Override
    protected void tickBossAi() {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        // -------------------------------------------------- 前摇中：站桩蓄力
        if (this.windupTicks > 0) {
            this.windupTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.8D));
            // 云爆弹的落点预警：蓄力期间每 4 tick 在锁定点上画一圈收缩的云团
            if (this.windupMove == 0 && this.windupTicks % 4 == 0 && this.level() instanceof ServerLevel serverLevel) {
                double radius = CLOUD_BOMB_RADIUS * (this.windupTicks / (double) CLOUD_BOMB_WINDUP);
                SkillFx.ring(serverLevel, ParticleTypes.CLOUD, this.bombTarget.x, this.bombTarget.y + 0.1D,
                        this.bombTarget.z, Math.max(0.6D, radius), 28, 0.02D);
                SkillFx.broadcast(serverLevel, ParticleTypes.SNOWFLAKE, this.bombTarget.x, this.bombTarget.y + 0.3D,
                        this.bombTarget.z, 4, 0.3D, 0.1D, 0.3D, 0.0D);
            }
            if (this.windupTicks == 0) {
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

        if (--this.cloudBombTicks <= 0) {
            this.cloudBombTicks = CLOUD_BOMB_CD;
            this.startWindup(target, CLOUD_BOMB_WINDUP, 0);
        }
        if (--this.tailSweepTicks <= 0 && this.distanceToSqr(target) < 225.0D) {
            this.tailSweepTicks = TAIL_SWEEP_CD;
            this.tailSweep(target);
        }
        if (--this.summonTicks <= 0) {
            this.summonTicks = SUMMON_CD;
            this.summonRays();
        }
        if (--this.diveTicks <= 0 && this.getPhase() >= 2) {
            this.diveTicks = DIVE_CD;
            this.diveDirection = target.position().subtract(this.position()).normalize();
            this.startWindup(target, DIVE_WINDUP, 1);
        }
    }

    private void startWindup(LivingEntity target, int ticks, int move) {
        this.windupTicks = ticks;
        this.windupMove = move;
        if (move == 0) {
            // 蓄力一开始就把落点定死：预警圈画在哪里，炸弹就落在哪里
            this.bombTarget = target.position();
        }
        this.playAction(move == 1 ? ACTION_DIVE : ACTION_BOMB, ticks);
        if (this.level() instanceof ServerLevel serverLevel) {
            // 前摇提示：白烟 / 云团（同时也是弱点暴露的视觉提示）
            SkillFx.broadcast(serverLevel, ParticleTypes.CLOUD, this.getX(), this.getY() + 2.0D, this.getZ(),
                    12, 1.5D, 0.6D, 1.5D, 0.02D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE,
                    2.0F, 0.7F);
        }
    }

    private void executeWindup(LivingEntity target) {
        if (this.windupMove == 0) {
            this.cloudBomb(target);
        } else {
            this.dive(target);
        }
    }

    /** 云爆弹：落点 4 格圆内 8 点伤害。落点是蓄力开始那一刻锁定的 {@link #bombTarget}。 */
    private void cloudBomb(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 center = this.bombTarget;
        AABB area = new AABB(center.add(-CLOUD_BOMB_RADIUS, -2.0D, -CLOUD_BOMB_RADIUS),
                center.add(CLOUD_BOMB_RADIUS, 2.0D, CLOUD_BOMB_RADIUS));
        List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                entity -> !(entity instanceof AbstractBossEntity));
        for (LivingEntity victim : victims) {
            victim.hurt(serverLevel.damageSources().mobAttack(this), CLOUD_BOMB_DAMAGE);
        }
        // 云爆弹（2026-11 特效加强）：命中瞬间炸点 + 14 tick 内扩散的云团 + 冰晶碎屑。
        // 原来只有单帧 4+30 颗、32 格分发，空中交战时地面上的人看不到落点。
        SkillFx.ring(serverLevel, ParticleTypes.CLOUD, center.x, center.y + 0.1D, center.z,
                CLOUD_BOMB_RADIUS * 0.9D, 40, 0.05D);
        SkillFx.burst(serverLevel, ParticleTypes.CLOUD, center.x, center.y, center.z,
                CLOUD_BOMB_RADIUS * 1.4D, 0.9D, 200, 14);
        SkillFx.burst(serverLevel, ParticleTypes.SNOWFLAKE, center.x, center.y + 0.2D, center.z,
                CLOUD_BOMB_RADIUS, 0.6D, 60, 14);
        SkillFx.broadcast(serverLevel, ParticleTypes.EXPLOSION, center.x, center.y, center.z,
                4, 1.0D, 0.5D, 1.0D, 0.0D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE,
                3.0F, 0.8F);
    }

    /** 尾扫：正后方 6 格内 12 点伤害 + 击退。 */
    private void tailSweep(LivingEntity target) {
        // 尾扫：判定改成「绕躯干 12 格内」，原来要求 6 格内而云鲸自身就悬停在玩家上方 5 格
        this.playAction(ACTION_SWEEP, 16);
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 behind = this.position().subtract(this.getLookAngle().scale(3.0D));
        if (target.position().distanceToSqr(behind) < 64.0D) {
            target.hurt(serverLevel.damageSources().mobAttack(this), TAIL_SWEEP_DAMAGE);
            Vec3 push = target.position().subtract(this.position()).normalize().scale(1.4D);
            target.push(push.x, 0.4D, push.z);
        }
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE,
                2.0F, 0.6F);
    }

    /**
     * 俯冲：沿直线分段推进（WP-6.3）。
     *
     * <p>原来直接 {@code setPos(end)} 一步跳 20 格 —— 会穿过山体、穿出云海浮空岛、
     * 甚至把自己塞进实心方块里窒息。现在按 1 格步进做碰撞检测，撞到东西就停在最后一格安全位；
     * 伤害用「扫过体积」一次性结算，避免同一目标被逐段反复打。</p>
     */
    private void dive(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 direction = this.diveDirection.lengthSqr() > 1.0E-4D
                ? this.diveDirection.normalize() : this.getLookAngle();
        Vec3 start = this.position();
        Vec3 end = start;
        for (int step = 0; step < 20; step++) {
            Vec3 candidate = end.add(direction.scale(1.0D));
            if (candidate.y <= serverLevel.getMinBuildHeight() + 3.0D
                    || candidate.y >= serverLevel.getMaxBuildHeight() - 3.0D) {
                break;
            }
            net.minecraft.world.phys.AABB box = this.getBoundingBox().move(candidate.subtract(start));
            if (!serverLevel.noCollision(this, box)) {
                break;
            }
            end = candidate;
        }
        net.minecraft.world.phys.AABB path = this.getBoundingBox()
                .expandTowards(end.subtract(start))
                .inflate(2.0D);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, path,
                entity -> entity != this && entity.isAlive() && !(entity instanceof AbstractBossEntity))) {
            victim.hurt(serverLevel.damageSources().mobAttack(this), DIVE_DAMAGE);
        }
        this.setPos(end.x, end.y, end.z);
        this.setDeltaMovement(Vec3.ZERO);
        SkillFx.broadcast(serverLevel, ParticleTypes.CLOUD, end.x, end.y, end.z, 40, 2.0D, 2.0D, 2.0D, 0.2D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP, SoundSource.HOSTILE,
                3.0F, 0.6F);
    }

    /** 召唤 3 只云帆鳐（第 2.4 节「枪械清场」职责的靶子），带同时存在数上限。 */
    private void summonRays() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        int alive = 0;
        for (java.util.UUID id : this.summons) {
            net.minecraft.world.entity.Entity entity = serverLevel.getEntity(id);
            if (entity != null && entity.isAlive()) {
                alive++;
            }
        }
        this.summons.removeIf(id -> {
            net.minecraft.world.entity.Entity entity = serverLevel.getEntity(id);
            return entity == null || !entity.isAlive();
        });
        if (alive >= MAX_SUMMONS) {
            return;
        }
        this.playAction(ACTION_SUMMON, 20);
        int count = Math.min(3, MAX_SUMMONS - alive);
        for (int i = 0; i < count; i++) {
            var ray = ModEntities.CLOUD_RAY.get().create(serverLevel);
            if (ray == null) {
                continue;
            }
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            ray.moveTo(this.getX() + Math.cos(angle) * 3.0D, this.getY() - 1.0D,
                    this.getZ() + Math.sin(angle) * 3.0D, this.random.nextFloat() * 360.0F, 0.0F);
            // 召唤物打不死也刷不完：标记为「召唤」，死亡不掉落（见 CloudRayEntity#shouldDropLoot）
            ray.addTag(SUMMON_TAG);
            serverLevel.addFreshEntity(ray);
            this.summons.add(ray.getUUID());
        }
        SkillFx.broadcast(serverLevel, ParticleTypes.CLOUD, this.getX(), this.getY(), this.getZ(),
                24, 3.0D, 1.0D, 3.0D, 0.05D);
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
    }

    /**
     * 击杀涅斐勒 = 解锁「穿云下潜到金星地表」的权限（WP-6.4）。
     *
     * <p>标记落在 {@link com.suwako.northstarplanetaddon.venus.world.VenusWorldState}
     * （主世界 SavedData），跨重启保留；没有它，玩家一重启就会被云海重新截留，等于进度清零。</p>
     */
    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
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
            // 一次性动作播完就回落到循环动画
            if (this.actionTicks > 0 && --this.actionTicks == 0) {
                this.entityData.set(DATA_ACTION, ACTION_NONE);
            }
            if (this.getY() < this.level().getMinBuildHeight()) {
                this.setPos(this.getX(), 200.0D, this.getZ());
            }
        }
    }
}
