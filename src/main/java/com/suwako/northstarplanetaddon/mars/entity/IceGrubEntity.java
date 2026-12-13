package com.suwako.northstarplanetaddon.mars.entity;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.loot.LootTable;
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
 * 冰壳尺蠖 / Ice Grub —— 火星极地冰原的「雪下地雷」。
 *
 * <h2>定位</h2>
 * <p>它不是靠跑得快杀人的怪，而是靠<b>你踩在它身上</b>。常态潜伏在雪面之下，只在雪面上留下一道缓慢
 * 移动的雪脊；玩家在它 2 格内停留满 1.5 秒（或走近时它判定你已经站定），它就从脚下顶出来，
 * 打一套「4.0 伤害 + 迟缓 + 冰冻 + 上挑」的伏击，然后立刻钻回雪里换个 3–5 格外的位置。
 * 被打时也会钻地 10 tick 无敌再冒头 —— 所以正确解法是<b>别站在雪脊上，绕开、或者把它骗出来再打</b>。</p>
 *
 * <h2>状态机（同步字节 {@code DATA_STATE}，动画与判定帧一一对应）</h2>
 * <ul>
 *   <li><b>0 SURFACE 地表</b>：模型正常大小，拱行追人，≤1.9 格咬一口
 *       （{@value #BITE_TICKS} tick 动画，第 {@value #BITE_HIT_TICK} tick 结算，6.0 + 冰冻）。</li>
 *   <li><b>1 BURIED 雪下</b>：模型下沉 5.6 px（{@code buried} 动画），判定盒只剩
 *       0.22 格高，雪面粒子 + 拱行声；在追人、累计 1.5 s 后顶出。</li>
 *   <li><b>2 ERUPT 顶出</b>：{@value #ERUPT_TICKS} tick 动画，第 {@value #ERUPT_HIT_TICK} tick 结算
 *       4.0 伤害 + 迟缓 60t + 冰冻 + 0.4 上挑，结束后自动转 DIVE。</li>
 *   <li><b>3 BITE 咬</b>：{@value #BITE_TICKS} tick 动画，地表近身用。</li>
 *   <li><b>4 DIVE 钻入</b>：{@value #DIVE_TICKS} tick 动画 + 全程无敌，结束时换位 3–5 格并转 BURIED。</li>
 * </ul>
 *
 * <h2>环境规则</h2>
 * <ul>
 *   <li>只有脚下是「雪 / 冰」类方块（标签 {@code #northstar_planet_addon:ice_grub_ground}）时才能钻；
 *       站在别的方块上它只能在地表爬（也就好打得多）。</li>
 *   <li>火星冰原的白天它更愿意缩在雪下，夜里拱行更积极（索敌半径 16 格）；这是「雪脊更明显」的由来。</li>
 *   <li>免疫冰冻伤害与摔落伤害；<b>怕火</b>（火类伤害 ×1.5）—— 但冰原上没有岩浆，所以这只是一条数值。</li>
 *   <li>不掉任何新物品：干冰 1–2 + 25 % 火星冰，把「冰原的雪下有东西」直接换成可再生的干冰来源。</li>
 * </ul>
 *
 * <h2>模型 / 动画</h2>
 * <p>{@code geo/entity/ice_grub.geo.json}（13 根骨骼 / 108 个立方体 / 256×256 贴图，
 * 体长 18.1 px ≈ 1.13 格、宽 12 px = 0.75 格、高 8 px = 0.5 格）与
 * {@code animations/entity/ice_grub.animation.json}（{@code idle} / {@code crawl} / {@code buried} /
 * {@code erupt} / {@code bite} / {@code dive}）。五节蓝核由 {@code core1..core5} 五根骨骼单独缩放，
 * 待机时按 0.3 s 的相位差依次亮起；{@code ice_grub_glowmask.png} 只点亮这五节核。</p>
 *
 * <p><b>动画必须走单控制器</b>：六个状态抢的是同一批骨骼（root + seg1..5 + head + 五节核），
 * 拆成两个控制器会互相覆盖（攻击时身体不拱、或者核不亮）。</p>
 */
public class IceGrubEntity extends Monster implements GeoEntity {

    // ---------------------------------------------------------------- 状态
    private static final byte STATE_SURFACE = 0;
    private static final byte STATE_BURIED = 1;
    private static final byte STATE_ERUPT = 2;
    private static final byte STATE_BITE = 3;
    private static final byte STATE_DIVE = 4;

    // ---------------------------------------------------------------- 动作时长 / 判定帧
    /** 顶出动画长度：0.9 s，与 {@code erupt} 动画时长一致。 */
    private static final int ERUPT_TICKS = 18;
    /** 顶出判定帧：动画 0.36 s 处（头砸下来、雪炸开的那一帧）。 */
    private static final int ERUPT_HIT_TICK = 7;
    private static final int ERUPT_COOLDOWN = 60;
    /** 顶出的判定半径（格）：模型体长 1.13 格，给一点余量。 */
    private static final double ERUPT_RANGE = 1.9D;
    /** 顶出伤害：低于咬击，因为它还附带迟缓 + 冰冻 + 上挑。 */
    private static final float ERUPT_DAMAGE = 4.0F;
    /** 上挑冲量与水平击退。 */
    private static final double ERUPT_LIFT = 0.4D;
    private static final double ERUPT_PUSH = 0.45D;

    /** 咬击动画长度：0.5 s。 */
    private static final int BITE_TICKS = 10;
    private static final int BITE_HIT_TICK = 5;
    private static final int BITE_COOLDOWN = 20;
    private static final double BITE_RANGE = 1.9D;

    /** 钻入动画长度：0.45 s；这 9 tick 内无敌。 */
    private static final int DIVE_TICKS = 9;
    /** 被打钻地的冷却：太短的话它会一直无敌，太长又失去「打断节奏」的意义。 */
    private static final int DIVE_COOLDOWN = 100;

    /** 伏击蓄力：目标在 2 格内累计 1.5 s（30 tick）才顶出。 */
    private static final double AMBUSH_RANGE = 2.0D;
    private static final int AMBUSH_BUILDUP = 30;
    /** 埋着头时的索敌半径；夜里更积极。 */
    private static final double STALK_RANGE_DAY = 10.0D;
    private static final double STALK_RANGE_NIGHT = 16.0D;
    /** 钻地换位距离（格）。 */
    private static final int RELOCATE_MIN = 3;
    private static final int RELOCATE_MAX = 5;
    /** 地表待了这么久还没仗打，就钻回去（找玩家守，而不是在雪面上瞎逛）。 */
    private static final int SURFACE_PATIENCE = 160;

    /** 雪下判定盒：0.8 × 0.22 格，只有露在雪面上的那一小截。 */
    private static final EntityDimensions BURIED_DIMENSIONS = EntityDimensions.fixed(0.8F, 0.22F);

    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(IceGrubEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICKS =
            SynchedEntityData.defineId(IceGrubEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_CRAWL = RawAnimation.begin().thenLoop("crawl");
    private static final RawAnimation ANIM_BURIED = RawAnimation.begin().thenLoop("buried");
    private static final RawAnimation ANIM_ERUPT = RawAnimation.begin().then("erupt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_BITE = RawAnimation.begin().then("bite", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DIVE = RawAnimation.begin().then("dive", Animation.LoopType.PLAY_ONCE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 仅服务端：当前状态剩余 tick（ERUPT / BITE / DIVE 用）。 */
    private int stateTicks;
    private int actionCooldown;
    private int diveCooldown;
    /** 仅服务端：玩家在 2 格内站了多久。 */
    private int ambushTicks;
    /** 仅服务端：地表还剩多少耐心。 */
    private int surfacePatience = SURFACE_PATIENCE;
    /** 路径重算节流。 */
    private int navCooldown;
    /** 抬手那一刻锁定的目标：出手结算打「当初瞄的人」。 */
    private @Nullable LivingEntity swingTarget;

    public IceGrubEntity(EntityType<? extends IceGrubEntity> type, Level level) {
        super(type, level);
        this.xpReward = 4;
        // 它是雪里的东西：水与熔岩都不是它的路，火也绕着走。
        this.setPathfindingMalus(PathType.WATER, -1.0F);
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.POWDER_SNOW, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.18D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1D)
                .add(Attributes.STEP_HEIGHT, 0.6D)
                .add(Attributes.SAFE_FALL_DISTANCE, 6.0D);
    }

    // ---------------------------------------------------------------- 同步数据

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_SURFACE);
        builder.define(DATA_ACTION_TICKS, 0);
    }

    public byte grubState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setGrubState(byte state) {
        this.entityData.set(DATA_STATE, state);
        if (this.isBuried()) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
        }
        this.refreshDimensions();
    }

    public boolean isBuried() {
        // defineSynchedData 还没跑完时 entityData 是 null（构造函数里就会调用 tick 相关方法）。
        return this.entityData != null && this.grubState() == STATE_BURIED;
    }

    public boolean isMidAction() {
        byte state = this.grubState();
        return state == STATE_ERUPT || state == STATE_BITE || state == STATE_DIVE;
    }

    public int actionTicks() {
        return this.entityData.get(DATA_ACTION_TICKS);
    }

    private void setActionTicks(int ticks) {
        this.entityData.set(DATA_ACTION_TICKS, ticks);
    }

    /** 雪下判定盒比地表小得多，状态一变两边都要重算（与沙螳螂同一套写法）。 */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return this.isBuried() ? BURIED_DIMENSIONS : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATE.equals(key)) {
            this.refreshDimensions();
        }
    }

    // ---------------------------------------------------------------- 生成

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        if (canBurrowAt(this, this.blockPosition())) {
            this.setGrubState(STATE_BURIED);
        } else {
            this.setGrubState(STATE_SURFACE);
            this.surfacePatience = SURFACE_PATIENCE;
        }
        return data;
    }

    // ---------------------------------------------------------------- AI

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(0, new HurtByTargetGoal(this));
        // 只在地表时自己挑目标：雪下的主动索敌在 tickBuried 里做（要算「站定了多久」）。
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true) {
            @Override
            public boolean canUse() {
                return !IceGrubEntity.this.isBuried() && !IceGrubEntity.this.isMidAction()
                        && super.canUse();
            }
        });
    }

    // ---------------------------------------------------------------- 主循环

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.isDeadOrDying()) {
            return;
        }
        if (this.actionCooldown > 0) {
            this.actionCooldown--;
        }
        if (this.diveCooldown > 0) {
            this.diveCooldown--;
        }

        switch (this.grubState()) {
            case STATE_BURIED -> this.tickBuried(serverLevel);
            case STATE_ERUPT -> this.tickErupt(serverLevel);
            case STATE_BITE -> this.tickBite(serverLevel);
            case STATE_DIVE -> this.tickDive(serverLevel);
            default -> this.tickSurface(serverLevel);
        }
    }

    /** 地表：拱行追人、近身咬；没仗打又站在雪上就钻回去。 */
    private void tickSurface(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (target != null && !target.isAlive()) {
            this.setTarget(null);
            target = null;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            this.setTarget(null);
            target = null;
        }

        if (target == null) {
            if (--this.surfacePatience <= 0) {
                if (canBurrowAt(this, this.blockPosition())) {
                    this.startDive(true);
                } else {
                    this.surfacePatience = 40;
                }
            }
            return;
        }

        this.surfacePatience = SURFACE_PATIENCE;
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distance = this.distanceTo(target);
        if (distance > BITE_RANGE) {
            if (--this.navCooldown <= 0) {
                this.navCooldown = 8;
                this.getNavigation().moveTo(target, 0.85D);
            }
        } else {
            this.getNavigation().stop();
            if (this.actionCooldown <= 0 && this.hasLineOfSight(target)) {
                this.startBite(target);
            }
        }
    }

    /** 雪下：拱到玩家脚下、攒 1.5 s 顶出；脚下不再是雪/冰就露出来。 */
    private void tickBuried(ServerLevel level) {
        // 这里<b>不能</b>每 tick 停导航 / 清零位移：雪下的拱行就是靠导航推着走的，
        // 清掉的话它永远只会原地抖（沙螳螂是静止伏击，所以它可以那样写，这里不行）。

        // 每 4 tick 在雪面撒一层雪粒 —— 这就是玩家唯一的预警（雪脊）。
        if (this.tickCount % 4 == 0) {
            this.emitRidgeParticles(level);
        }

        // 地下的雪没了（被挖、被炸），它没地方躲。
        if (!canBurrowAt(this, this.blockPosition())) {
            this.setGrubState(STATE_SURFACE);
            this.surfacePatience = SURFACE_PATIENCE;
            this.playSound(SoundEvents.SNOW_BREAK, 0.5F, 1.25F);
            this.emitEruptParticles(level, 8);
            return;
        }

        LivingEntity target = this.getTarget();
        if (target != null && (!target.isAlive() || target.isSpectator()
                || (target instanceof Player p && p.isCreative()))) {
            this.setTarget(null);
            target = null;
        }

        boolean night = !level.isDay();
        double stalkRange = night ? STALK_RANGE_NIGHT : STALK_RANGE_DAY;
        if (target == null) {
            if (this.tickCount % 20 == 0) {
                Player player = level.getNearestPlayer(this, stalkRange);
                if (player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()
                        && this.hasLineOfSight(player)) {
                    this.setTarget(player);
                    target = player;
                }
            }
        }

        if (target == null) {
            this.ambushTicks = 0;
            // 没人时在雪下慢慢挪，读起来像「活物在雪里拱」。
            if (this.tickCount % 40 == 0 && this.random.nextInt(3) == 0) {
                this.getNavigation().moveTo(this.getX() + this.random.nextInt(5) - 2,
                        this.getY(), this.getZ() + this.random.nextInt(5) - 2, 0.5D);
            }
            return;
        }

        this.getLookControl().setLookAt(target, 20.0F, 20.0F);
        double distance = this.distanceTo(target);
        if (this.tickCount % 10 == 0 && distance > 1.2D) {
            this.getNavigation().moveTo(target, night ? 0.95D : 0.7D);
        }

        // 站定了才顶：玩家不能靠「穿过去」无伤通过。
        if (distance <= AMBUSH_RANGE && this.hasLineOfSight(target)
                && (!(target instanceof Player p) || p.onGround())) {
            this.ambushTicks++;
            if (this.ambushTicks >= AMBUSH_BUILDUP) {
                this.startErupt(target);
            }
        } else if (this.ambushTicks > 0) {
            this.ambushTicks = Math.max(0, this.ambushTicks - 2);
        }
    }

    private void tickErupt(ServerLevel level) {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        int left = this.actionTicks() - 1;
        this.setActionTicks(left);
        LivingEntity aimed = this.swingTarget != null && this.swingTarget.isAlive()
                ? this.swingTarget : this.getTarget();
        if (aimed != null) {
            this.getLookControl().setLookAt(aimed, 40.0F, 30.0F);
        }
        if (left == ERUPT_TICKS - 1 - ERUPT_HIT_TICK) {
            this.resolveErupt(level, aimed);
            this.emitEruptParticles(level, 22);
        }
        if (left <= 0) {
            this.setActionTicks(0);
            this.swingTarget = null;
            this.setGrubState(STATE_DIVE);
            this.stateTicks = DIVE_TICKS;
        }
    }

    private void tickBite(ServerLevel level) {
        this.getNavigation().stop();
        int left = this.actionTicks() - 1;
        this.setActionTicks(left);
        LivingEntity aimed = this.swingTarget != null && this.swingTarget.isAlive()
                ? this.swingTarget : this.getTarget();
        if (aimed != null) {
            this.getLookControl().setLookAt(aimed, 40.0F, 30.0F);
        }
        if (left == BITE_TICKS - 1 - BITE_HIT_TICK) {
            this.resolveBite(aimed);
        }
        if (left <= 0) {
            this.setActionTicks(0);
            this.swingTarget = null;
            this.setGrubState(STATE_SURFACE);
            this.surfacePatience = SURFACE_PATIENCE;
        }
    }

    private void tickDive(ServerLevel level) {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (--this.stateTicks <= 0) {
            this.setGrubState(STATE_BURIED);
            this.relocate();
            this.emitEruptParticles(level, 12);
            this.playSound(SoundEvents.SNOW_BREAK, 0.7F, 0.9F);
        }
    }

    // ---------------------------------------------------------------- 动作入口

    private void startErupt(LivingEntity target) {
        if (this.isMidAction() || this.isDeadOrDying()) {
            return;
        }
        this.setGrubState(STATE_ERUPT);
        this.setActionTicks(ERUPT_TICKS);
        this.actionCooldown = ERUPT_COOLDOWN;
        this.ambushTicks = 0;
        this.swingTarget = target;
        this.setTarget(target);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SNOW_BREAK, 1.0F, 0.7F);
        if (this.level() instanceof ServerLevel serverLevel) {
            this.emitEruptParticles(serverLevel, 10);
        }
    }

    private void startBite(LivingEntity target) {
        if (this.isMidAction() || this.isDeadOrDying()) {
            return;
        }
        this.setGrubState(STATE_BITE);
        this.setActionTicks(BITE_TICKS);
        this.actionCooldown = BITE_COOLDOWN;
        this.swingTarget = target;
        this.playSound(SoundEvents.SILVERFISH_AMBIENT, 0.7F, 1.3F);
    }

    /** 钻地：地表 → 雪下（{@code relocate} 在钻完那一刻做）。 */
    private void startDive(boolean fromDamage) {
        if (this.isMidAction() || this.isDeadOrDying()) {
            return;
        }
        if (!canBurrowAt(this, this.blockPosition())) {
            return;
        }
        this.setGrubState(STATE_DIVE);
        this.stateTicks = DIVE_TICKS;
        this.ambushTicks = 0;
        this.swingTarget = null;
        this.diveCooldown = DIVE_COOLDOWN;
        this.setActionTicks(0);
        this.playSound(SoundEvents.SNOW_BREAK, 0.8F, fromDamage ? 1.15F : 0.85F);
        this.emitEruptParticles(this.level() instanceof ServerLevel sl ? sl : null, 10);
    }

    /** 钻完换个 3–5 格外的位置，避免「原地钻一下又原地冒头」。 */
    private void relocate() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 from = this.position();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            int distance = Mth.nextInt(this.random, RELOCATE_MIN, RELOCATE_MAX);
            BlockPos spot = BlockPos.containing(from.x + Math.cos(angle) * distance,
                    from.y, from.z + Math.sin(angle) * distance);
            BlockPos ground = this.findGround(level, spot, 3);
            if (ground == null) {
                continue;
            }
            this.getNavigation().stop();
            this.setPos(ground.getX() + 0.5D, ground.getY(), ground.getZ() + 0.5D);
            this.setDeltaMovement(Vec3.ZERO);
            this.playSound(SoundEvents.SNOW_BREAK, 0.45F, 1.3F);
            return;
        }
    }

    @Nullable
    private BlockPos findGround(ServerLevel level, BlockPos around, int vertical) {
        for (int dy = vertical; dy >= -vertical; dy--) {
            BlockPos floor = around.offset(0, dy, 0);
            if (!canBurrowAt(this, floor)) {
                continue;
            }
            if (level.getBlockState(floor.above()).isAir() || level.getBlockState(floor.above()).canBeReplaced()) {
                return floor;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 结算

    private void resolveErupt(ServerLevel level, @Nullable LivingEntity aimed) {
        Vec3 look = this.getLookAngle();
        AABB area = this.getBoundingBox().inflate(ERUPT_RANGE, 1.2D, ERUPT_RANGE);
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != this && entity.isAlive() && entity instanceof Player)) {
            Vec3 offset = candidate.position().subtract(this.position());
            if (offset.horizontalDistanceSqr() > ERUPT_RANGE * ERUPT_RANGE) {
                continue;
            }
            if (offset.horizontalDistanceSqr() > 0.01D
                    && offset.normalize().dot(look) < -0.5D) {
                continue; // 只顶正前方与脚下，背后不生效
            }
            if (candidate.hurt(this.damageSources().mobAttack(this), ERUPT_DAMAGE)) {
                candidate.push(offset.x * ERUPT_PUSH, ERUPT_LIFT, offset.z * ERUPT_PUSH);
                candidate.hurtMarked = true;
                candidate.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0), this);
                freeze(candidate, 100);
            }
        }
        // 瞄了但没打到：也给一下，别让「锁定了却没伤害」看起来像 bug。
        if (aimed != null && aimed.isAlive() && this.distanceTo(aimed) <= ERUPT_RANGE + 0.6D
                && this.hasLineOfSight(aimed)) {
            if (aimed.hurt(this.damageSources().mobAttack(this), ERUPT_DAMAGE * 0.5F)) {
                Vec3 push = aimed.position().subtract(this.position());
                aimed.push(push.x * ERUPT_PUSH * 0.6D, ERUPT_LIFT * 0.6D, push.z * ERUPT_PUSH * 0.6D);
                aimed.hurtMarked = true;
                freeze(aimed, 60);
            }
        }
    }

    private void resolveBite(@Nullable LivingEntity aimed) {
        if (aimed == null || !aimed.isAlive()) {
            return;
        }
        if (this.distanceTo(aimed) > BITE_RANGE + 0.7D || !this.hasLineOfSight(aimed)) {
            return;
        }
        if (this.doHurtTarget(aimed)) {
            aimed.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0), this);
            freeze(aimed, 60);
            this.playSound(SoundEvents.SILVERFISH_HURT, 0.8F, 1.15F);
        }
    }

    /** 冰冻只叠 tick，不另建状态：玩家会看到霜层，也会被冻得走不动。 */
    private static void freeze(LivingEntity target, int ticks) {
        target.setTicksFrozen(Math.min(target.getTicksFrozen() + ticks, 300));
    }

    // ---------------------------------------------------------------- 粒子

    /** 雪脊：一层很低的雪粒 + 几片雪花，只在服务端发。 */
    private void emitRidgeParticles(ServerLevel level) {
        BlockParticleOption snow = new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.SNOW_BLOCK.defaultBlockState());
        level.sendParticles(snow, this.getX(), this.getY() + 0.06D, this.getZ(), 3,
                0.35D, 0.02D, 0.35D, 0.01D);
        if (this.random.nextInt(3) == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.12D, this.getZ(),
                    1, 0.25D, 0.02D, 0.25D, 0.0D);
        }
    }

    /** 破雪 / 钻入：一圈雪粒 + 冰晶闪。 */
    private void emitEruptParticles(@Nullable ServerLevel level, int count) {
        if (level == null) {
            return;
        }
        BlockParticleOption snow = new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.SNOW_BLOCK.defaultBlockState());
        level.sendParticles(snow, this.getX(), this.getY() + 0.12D, this.getZ(), count,
                0.45D, 0.2D, 0.45D, 0.05D);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.2D, this.getZ(),
                Math.max(2, count / 4), 0.35D, 0.25D, 0.35D, 0.02D);
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.25D, this.getZ(),
                2, 0.2D, 0.2D, 0.2D, 0.01D);
    }

    // ---------------------------------------------------------------- 受伤 / 免疫

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isDeadOrDying()) {
            return false;
        }
        if (this.grubState() == STATE_DIVE) {
            return false; // 钻地的 9 tick 是它的「帧无敌」
        }
        if (source.is(DamageTypeTags.IS_FREEZING)) {
            return false; // 冻不死的冰壳
        }
        // 怕火：冰壳在热源面前脆得很快。
        float dealt = source.is(DamageTypeTags.IS_FIRE) ? amount * 1.5F : amount;

        boolean damaged = super.hurt(source, dealt);
        if (!damaged || this.level().isClientSide()) {
            return damaged;
        }
        if (source.getEntity() instanceof LivingEntity attacker) {
            this.setTarget(attacker);
            this.swingTarget = null;
        }
        // 被打 → 换位。注意雪下和地表要分开处理：
        //   地表：演一遍 dive（模型从地表沉下去），钻完换位；
        //   雪下：模型本来就在 -5.6 px 处，再播 dive 会先「浮上来」再沉下去，看起来像跳了一下，
        //         所以直接换位 + 粒子，雪脊原地消失、3–5 格外的另一道雪脊接上。
        if (this.diveCooldown <= 0 && !this.isMidAction()) {
            this.diveCooldown = DIVE_COOLDOWN;
            if (this.isBuried()) {
                this.ambushTicks = 0;
                this.relocate();
                this.emitEruptParticles(this.level() instanceof ServerLevel sl ? sl : null, 10);
                this.playSound(SoundEvents.SNOW_BREAK, 0.7F, 1.1F);
            } else if (canBurrowAt(this, this.blockPosition())) {
                this.startDive(true);
            }
        }
        return damaged;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (this.grubState() == STATE_DIVE && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return !this.isBuried() && super.isPushable();
    }

    /** 体长 1.13 格但判定盒只有 0.8×0.55：给准星一点余量。 */
    @Override
    public float getPickRadius() {
        return 0.45F;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.35D);
    }

    // ---------------------------------------------------------------- 存档

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("GrubState", this.grubState());
        tag.putInt("StateTicks", this.stateTicks);
        tag.putInt("ActionCooldown", this.actionCooldown);
        tag.putInt("DiveCooldown", this.diveCooldown);
        tag.putInt("AmbushTicks", this.ambushTicks);
        tag.putInt("SurfacePatience", this.surfacePatience);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        byte state = tag.getByte("GrubState");
        this.stateTicks = Math.max(0, tag.getInt("StateTicks"));
        this.actionCooldown = Math.max(0, tag.getInt("ActionCooldown"));
        this.diveCooldown = Math.max(0, tag.getInt("DiveCooldown"));
        this.ambushTicks = Math.max(0, tag.getInt("AmbushTicks"));
        this.surfacePatience = Math.max(0, tag.getInt("SurfacePatience"));
        // 中途的动作不跨存档：读档时统一回到「地表」或「雪下」。
        if (state == STATE_ERUPT || state == STATE_BITE || state == STATE_DIVE) {
            state = STATE_SURFACE;
        }
        this.setActionTicks(0);
        this.setGrubState(state);
        if (state == STATE_SURFACE && this.surfacePatience <= 0) {
            this.surfacePatience = SURFACE_PATIENCE;
        }
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(MarsModule.NAMESPACE, "entities/ice_grub"));
    }

    // ---------------------------------------------------------------- 音效

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return this.isBuried() ? null : SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.35F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 220;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.SNOW_STEP, 0.12F, 1.15F);
    }

    // ---------------------------------------------------------------- 地形判定

    /**
     * 脚下是雪 / 冰类方块（{@code #northstar_planet_addon:ice_grub_ground}），脚与头顶都空得出来 → 可以钻。
     *
     * <p>雪层不算挡路：极地冰原的地表常年盖着 1–2 层雪，若把雪层当实心，它一辈子也钻不进去。
     * 只放行 ≤2 层，堆到半格以上就钻不动（也就钻不进被玩家刻意堆高的雪堆）。</p>
     */
    public static boolean canBurrowAt(IceGrubEntity grub, BlockPos pos) {
        Level level = grub.level();
        BlockState below = level.getBlockState(pos.below());
        if (!below.is(ModTags.Blocks.ICE_GRUB_GROUND)) {
            return false;
        }
        BlockState feet = level.getBlockState(pos);
        if (!feet.isAir() && !feet.canBeReplaced()) {
            return false;
        }
        BlockState head = level.getBlockState(pos.above());
        return head.isAir() || isShallowSnow(head);
    }

    /** 只有 1–2 层的雪是可以直接拱过去的。 */
    private static boolean isShallowSnow(BlockState state) {
        return state.is(Blocks.SNOW)
                && state.getValue(SnowLayerBlock.LAYERS) <= 2;
    }

    // ---------------------------------------------------------------- 生成谓词

    /**
     * 火星冰原的生成谓词：脚下必须是雪 / 冰类方块，头顶留一格空气，白天掷硬币拒绝一半
     * （与赤锈巨蝎同一套「夜里更密」的写法，但这里是因为它白天缩在雪下）。
     */
    public static <T extends IceGrubEntity> boolean checkSpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND) {
            return true;
        }
        if (!Mob.checkMobSpawnRules(type, level, spawnType, pos, random)) {
            return false;
        }
        if (!level.getBlockState(pos.below()).is(ModTags.Blocks.ICE_GRUB_GROUND)) {
            return false;
        }
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        return !level.getLevel().isDay() || random.nextInt(2) == 0;
    }

    // ---------------------------------------------------------------- GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：六个状态抢的是同一批骨骼，拆开就会互相覆盖。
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

    private PlayState mainController(AnimationState<IceGrubEntity> state) {
        AnimationController<?> controller = state.getController();
        byte grubState = this.grubState();
        switch (grubState) {
            case STATE_ERUPT:
                controller.setAnimationSpeed(1.0D).setAnimation(ANIM_ERUPT);
                return PlayState.CONTINUE;
            case STATE_BITE:
                controller.setAnimationSpeed(1.0D).setAnimation(ANIM_BITE);
                return PlayState.CONTINUE;
            case STATE_DIVE:
                controller.setAnimationSpeed(1.0D).setAnimation(ANIM_DIVE);
                return PlayState.CONTINUE;
            case STATE_BURIED:
                controller.setAnimationSpeed(1.0D).setAnimation(ANIM_BURIED);
                return PlayState.CONTINUE;
            default:
                break;
        }
        float speed = this.walkAnimation.speed();
        if (speed > 0.04F) {
            controller.setAnimationSpeed(Mth.clamp(0.8D + speed * 1.5D, 0.8D, 1.8D)).setAnimation(ANIM_CRAWL);
        } else {
            controller.setAnimationSpeed(1.0D).setAnimation(ANIM_IDLE);
        }
        return PlayState.CONTINUE;
    }
}
