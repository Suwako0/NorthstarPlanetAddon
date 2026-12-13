package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * 孢子行者（Spore Walker）—— 金星真菌森林的成簇真菌精怪。
 *
 * <p>几何来自 Blockbench 工程 {@code build/scratch/models/spore_walker.bbmodel}（不入库）：
 * 20 根骨骼 / 133 个方块 / 256×256 逐面 UV；三层蘑菇伞盖 + 苔藓披肩（背部垂条、肩甲、腰摆、
 * 袖口与胫甲碎片）+ 苍白木肢与四指爪，31 模型单位高（1.94 格）。
 * 动画 {@code idle / walk / attack / hurt / death}，伞盖与披肩垂条单独做跟随摆动。</p>
 *
 * <h2>生成条件（{@link #checkSpawnRules}）</h2>
 * <ul>
 *   <li>只在金星的两个维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y 45~190，脚下方块必须是<b>实心承托面</b>（不能站在树叶/菌伞那种可穿过的方块上）；</li>
 *   <li>放在<b>阴影里</b>：原版暗度判定（{@link Monster#isDarkEnoughToSpawn}）——
 *       真菌森林的巨伞底下正合适，露天酸海边不刷；</li>
 *   <li>自身与上方两格是空气（1.94 格高的实体不能被塞进 1 格空间）；</li>
 *   <li>刷怪蛋 / 指令 / 召唤等非自然来源一律放行，否则 {@code /summon} 会静默失败。</li>
 * </ul>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>成群</b>：群系刷怪权重一次 3~5 只（见 {@code fungal_forest.json} 的 monster 桶），
 *       落单的个体还会主动跟上 10 格内最近的同类（{@link FollowHerdGoal}）；</li>
 *   <li><b>巡游</b>：无目标时随机漫步，绕开水面；</li>
 *   <li><b>追击</b>：锁定 24 格内的玩家，近战爪击 6 点伤害并播放 {@code attack} 挥爪；</li>
 *   <li><b>孢子逸散</b>：移动时每 12 tick 在身后散一点孢子尘，静止时每 80~160 tick 从伞盖下方冒一团；</li>
 *   <li><b>孢子爆发</b>：死亡时 4 格内的活物沾上孢子 —— 8 秒反胃 + 4 秒缓慢（同类免疫）。</li>
 * </ul>
 *
 * <p>没有日光燃烧：它不再是僵尸骨架，而是真菌本体；真菌森林本来就有光斑。</p>
 */
public class SporeWalkerEntity extends Monster implements GeoEntity {

    // ------------------------------------------------------------------ 资源
    private static final ResourceLocation GEO = VenusModule.id("geo/entity/spore_walker.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/spore_walker.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/spore_walker.animation.json");

    /** 模型的真实高度（模型单位）：31 单位 = 1.94 格，判定箱 1.95 格。 */
    public static final float MODEL_HEIGHT = 31.0F;

    // ------------------------------------------------------------------ 数值
    /** 近战伤害（爪击）。 */
    public static final float CLAW_DAMAGE = 6.0F;
    /** 死亡孢子云半径。 */
    private static final double BURST_RADIUS = 4.0D;
    /** 孢子云反胃时长（8s）。 */
    private static final int BURST_CONFUSION_TICKS = 160;
    /** 孢子云缓慢时长（4s）。 */
    private static final int BURST_SLOW_TICKS = 80;
    /** 结群跟随半径。 */
    private static final double HERD_RADIUS = 10.0D;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 动作 id：0 = 无，1 = 挥爪，2 = 受击。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_ATTACK = 1;
    public static final int ACTION_HURT = 2;

    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            SporeWalkerEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int actionTicks;
    private int sporeCooldown = 40;

    public SporeWalkerEntity(EntityType<? extends SporeWalkerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        // 常规怪不设 setPersistenceRequired：否则它们永不自然消失，世界里的实体只增不减。
    }

    public static ResourceLocation geoResource() {
        return GEO;
    }

    public static ResourceLocation textureResource() {
        return TEXTURE;
    }

    public static ResourceLocation animationResource() {
        return ANIMATIONS;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.ATTACK_DAMAGE, CLAW_DAMAGE)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, true));
        this.goalSelector.addGoal(3, new FollowHerdGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, SporeWalkerEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / walk / attack / hurt / death 抢的是同一批骨骼，拆两个控制器会互相覆盖，
        // 表现成「只有手指动、躯干不动」。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<SporeWalkerEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        int action = this.getAction();
        if (action == ACTION_ATTACK) {
            state.getController().setAnimationSpeed(1.35D).setAnimation(ANIM_ATTACK);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_HURT) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D
                || this.walkAnimation.speed() > 0.05F;
        state.getController().setAnimationSpeed(moving ? 1.15D : 1.0D).setAnimation(moving ? ANIM_WALK : ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }

    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    private void setAction(int action, int ticks) {
        if (this.level().isClientSide) {
            return;
        }
        this.entityData.set(DATA_ACTION, (byte) action);
        this.actionTicks = ticks;
    }

    // ================================================================== 每 tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.actionTicks > 0 && --this.actionTicks <= 0) {
            this.entityData.set(DATA_ACTION, (byte) ACTION_NONE);
        }
        if (--this.sporeCooldown <= 0) {
            this.emitSpores();
        }
    }

    /** 移动时被甩在身后、静止时从伞盖底下往上冒 —— 两种节奏让孢子看起来很轻。 */
    private void emitSpores() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D;
        this.sporeCooldown = moving ? 12 + this.random.nextInt(8) : 80 + this.random.nextInt(80);
        double x = this.getX();
        double y = this.getY() + (moving ? 0.35D : 1.55D);
        double z = this.getZ();
        server.sendParticles(TechParticleOptions.cloud(0xCFD98A, 0x6F7043, 0.28F, 0.5F, 26, -0.004F),
                x, y, z, moving ? 2 : 5, 0.28D, 0.2D, 0.28D, 0.012D);
    }

    // ================================================================== 战斗

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            this.setAction(ACTION_ATTACK, 20);
            this.playSound(SoundEvents.SLIME_ATTACK, 1.0F, 0.75F);
            if (target instanceof LivingEntity living) {
                // 爪子带一点苔藓毒：短时间缓慢，不至于变成站桩打法。
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0), this);
            }
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setAction(ACTION_HURT, 9);
        }
        return hurt;
    }

    /** 死亡孢子爆发：4 格内的活物沾上孢子（同类免疫）。 */
    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(TechParticleOptions.cloud(0xCFD98A, 0x4A4C2A, 0.5F, 1.1F, 40, -0.006F),
                    this.getX(), this.getY() + 1.1D, this.getZ(), 26, 0.65D, 0.55D, 0.65D, 0.03D);
            AABB area = this.getBoundingBox().inflate(BURST_RADIUS);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, area)) {
                if (victim == this || !victim.isAlive() || victim instanceof SporeWalkerEntity) {
                    continue;
                }
                victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, BURST_CONFUSION_TICKS, 0), this);
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BURST_SLOW_TICKS, 0), this);
            }
        }
        super.die(source);
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件（{@code VenusModule.registerSpawnPlacements} 注册）。
     *
     * <p>刷怪蛋 / 指令 / 结构生成等非自然来源一律放行，否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<SporeWalkerEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        if (pos.getY() < 45 || pos.getY() > 190) {
            return false;
        }
        // 1.94 格高的实体：自身与上方两格都要是空气
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        // 脚下要有承托面，且不能是树叶/菌伞这种能穿过去的方块
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || ground.is(BlockTags.LEAVES)) {
            return false;
        }
        // 真菌森林的阴影里才刷（原版暗度判定，受方块光与月光影响）
        return Monster.isDarkEnoughToSpawn(level, pos, random);
    }

    // ================================================================== 声音

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SLIME_SQUISH_SMALL;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SLIME_HURT_SMALL;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SLIME_DEATH_SMALL;
    }

    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    // ================================================================== 其他

    /** 伞盖比判定箱宽一倍，剔除盒要外扩，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.6D);
    }

    /** 落单时跟最近的同类走 —— 菌林里它们总是三三两两挪过去。 */
    private static final class FollowHerdGoal extends Goal {

        private final SporeWalkerEntity walker;
        private SporeWalkerEntity leader;
        private int repathCooldown;

        FollowHerdGoal(SporeWalkerEntity walker) {
            this.walker = walker;
            this.setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (this.walker.getTarget() != null || this.walker.getRandom().nextInt(20) != 0) {
                return false;
            }
            List<SporeWalkerEntity> herd = this.walker.level().getEntitiesOfClass(SporeWalkerEntity.class,
                    this.walker.getBoundingBox().inflate(HERD_RADIUS),
                    other -> other != this.walker && other.isAlive());
            if (herd.isEmpty()) {
                return false;
            }
            SporeWalkerEntity nearest = null;
            double best = Double.MAX_VALUE;
            for (SporeWalkerEntity other : herd) {
                double d = this.walker.distanceToSqr(other);
                if (d < best) {
                    best = d;
                    nearest = other;
                }
            }
            this.leader = nearest;
            // 已经很近了就别挤在一起
            return this.leader != null && best > 9.0D;
        }

        @Override
        public boolean canContinueToUse() {
            return this.leader != null && this.leader.isAlive()
                    && this.walker.getTarget() == null
                    && this.walker.distanceToSqr(this.leader) > 4.0D
                    && this.repathCooldown > -80;
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
        }

        @Override
        public void tick() {
            if (this.leader == null) {
                return;
            }
            if (--this.repathCooldown <= 0) {
                this.repathCooldown = 20 + this.walker.getRandom().nextInt(20);
                this.walker.getNavigation().moveTo(this.leader, 0.85D);
            }
            this.walker.getLookControl().setLookAt(this.leader, 10.0F, 10.0F);
        }

        @Override
        public void stop() {
            this.leader = null;
            this.walker.getNavigation().stop();
        }
    }
}
