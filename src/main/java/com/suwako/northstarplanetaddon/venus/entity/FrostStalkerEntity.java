package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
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
import net.minecraft.tags.DamageTypeTags;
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
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

/**
 * 霜甲潜行者（Frost Stalker）—— 金属霜原高地的八足重甲伏击者。
 *
 * <p>几何来自 Blockbench 工程 {@code build/scratch/models/frost_stalker.bbmodel}（只作制作期暂存）：
 * 35 根骨骼 / 135 个方块 / 256×256 逐面 UV。宽大的头胸甲像帽檐压在脸前，背上四层叠甲自前向后
 * 抬高再收尾，甲缘挂霜，八条腿分前后两束、膝关节包钛蓝环。</p>
 *
 * <h2>生成条件（{@link #checkSpawnRules}，由 {@code VenusModule#registerSpawnPlacements} 注册）</h2>
 * <ul>
 *   <li>只刷在<b>金属霜原高地</b>（{@code northstar_planet_addon:metal_frost_highlands}）——
 *       金星其它群系（酸滩、菌林、熔管）有各自的怪，跑错群系看到的就是另一套生态；</li>
 *   <li>仅金星维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y ≥ 40（云海群系的岛体在 180~300 层，不设上限，只挡虚空）；</li>
 *   <li>自身与上方一格是空气、脚下是<b>实心承托面</b>（不能站树叶/菌盖）；</li>
 *   <li>原版暗度判定（{@link Monster#isDarkEnoughToSpawn}）；</li>
 *   <li>刷怪蛋 / 指令 / 结构生成一律放行，否则 {@code /summon} 在别的维度会静默失败。</li>
 * </ul>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>潜行接近</b>：锁定 16 格内的玩家后先以 0.55 倍速慢慢压低靠近（不直接冲刺）；</li>
 *   <li><b>扑击</b>：进入 3.2~7 格且视线通畅时起跳扑向目标（水平 0.62 / 垂直 0.42），
 *       空中贴近就结算一次伤害，动画 {@code attack}；冷却 110 tick；</li>
 *   <li><b>近战</b>：2.6 格内直接咬击（9 点，24 tick 冷却），命中附加 3 秒缓慢（霜咬）；</li>
 *   <li><b>霜甲</b>：8 点护甲 + 弹道伤害额外 ×0.55 —— 用枪磨它很亏，近战换血才是正解；</li>
 *   <li><b>甲缝冷光</b>：每 70~120 tick 从甲缝冒一小簇雪晶粒子；死亡时炸开一团。</li>
 * </ul>
 *
 * <p>动画走单控制器（idle / walk / attack / hurt / death），拆两个控制器会互相覆盖，
 * 表现为「只有腿动、甲片不动」。</p>
 */
public class FrostStalkerEntity extends Monster implements GeoEntity {

    // ------------------------------------------------------------------ 资源
    private static final ResourceLocation GEO = VenusModule.id("geo/entity/frost_stalker.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/frost_stalker.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/frost_stalker.animation.json");

    /** 模型真实高度：13.5 模型单位 ≈ 0.84 格（判定箱 0.95）。 */
    public static final float MODEL_HEIGHT = 13.5F;

    // ------------------------------------------------------------------ 数值
    /** 近战伤害（设计：9 点，本模组非 Boss 怪里最高的一档）。 */
    public static final float BITE_DAMAGE = 9.0F;
    /** 霜咬缓慢时长（3 秒）。 */
    private static final int BITE_SLOW_TICKS = 60;
    /** 潜行锁定半径。 */
    private static final double STALK_RANGE = 16.0D;
    /** 扑击触发距离窗口。 */
    private static final double POUNCE_MIN = 3.2D;
    private static final double POUNCE_MAX = 7.0D;
    /** 扑击冷却。 */
    private static final int POUNCE_COOLDOWN = 110;
    /** 扑击水平/垂直初速。 */
    private static final double POUNCE_SPEED = 0.62D;
    private static final double POUNCE_LIFT = 0.42D;
    /** 近战咬击冷却。 */
    private static final int BITE_COOLDOWN = 24;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 动作 id：0 = 无，1 = 扑击/咬击，2 = 受击。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_ATTACK = 1;
    public static final int ACTION_HURT = 2;

    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            FrostStalkerEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int actionTicks;
    private int biteCooldown;
    private int pounceCooldown;
    private boolean pounceHit;
    private int ambientTicks = 40;

    public FrostStalkerEntity(EntityType<? extends FrostStalkerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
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
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.ATTACK_DAMAGE, BITE_DAMAGE)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.FOLLOW_RANGE, 20.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.25D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new StalkAndPounceGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / walk / attack / hurt / death 抢的是同一批骨骼。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<FrostStalkerEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        int action = this.getAction();
        if (action == ACTION_ATTACK) {
            state.getController().setAnimationSpeed(1.25D).setAnimation(ANIM_ATTACK);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_HURT) {
            state.getController().setAnimationSpeed(1.15D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D
                || this.walkAnimation.speed() > 0.05F;
        state.getController().setAnimationSpeed(moving ? 1.1D : 1.0D).setAnimation(moving ? ANIM_WALK : ANIM_IDLE);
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
        if (this.biteCooldown > 0) {
            this.biteCooldown--;
        }
        if (this.pounceCooldown > 0) {
            this.pounceCooldown--;
        }
        // 扑击途中贴近目标就结算一次伤害（落地前命中，配合 attack 动画的前扑段）。
        if (!this.pounceHit && !this.onGround() && this.getTarget() != null
                && this.distanceToSqr(this.getTarget()) < 2.4D * 2.4D) {
            this.pounceHit = true;
            this.doHurtTarget(this.getTarget());
        }
        if (--this.ambientTicks <= 0) {
            this.ambientTicks = 70 + this.random.nextInt(50);
            this.emitFrostMotes(2, 0.35D);
        }
    }

    /** 甲缝里透出的冷光雪晶。 */
    private void emitFrostMotes(int count, double spread) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(TechParticleOptions.snowflake(0xC7F0FF, 0x5FC6EF, 0.16F, 0.05F, 22, -0.012F),
                this.getX(), this.getY() + 0.55D, this.getZ(), count, spread, 0.16D, spread, 0.01D);
    }

    // ================================================================== 战斗

    /** 起跳扑向目标（由 {@link StalkAndPounceGoal} 调用）。 */
    private void startPounce(LivingEntity target) {
        Vec3 dir = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        }
        dir = dir.normalize().scale(POUNCE_SPEED);
        this.setDeltaMovement(dir.x, POUNCE_LIFT, dir.z);
        this.hasImpulse = true;
        this.pounceCooldown = POUNCE_COOLDOWN;
        this.pounceHit = false;
        this.setAction(ACTION_ATTACK, 22);
        this.playSound(SoundEvents.SILVERFISH_AMBIENT, 1.0F, 0.6F);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            this.setAction(ACTION_ATTACK, 18);
            this.biteCooldown = BITE_COOLDOWN;
            this.playSound(SoundEvents.IRON_GOLEM_HURT, 0.55F, 1.6F);
            this.emitFrostMotes(10, 0.45D);
            if (target instanceof LivingEntity living) {
                // 霜咬：不是控制技，只是把逃跑的玩家拖慢一点。
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BITE_SLOW_TICKS, 0), this);
            }
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 霜甲：层叠甲片把弹道偏折掉一大半，进一步放大「近战划算」的定位。
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            amount *= 0.55F;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setAction(ACTION_HURT, 9);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel) {
            this.emitFrostMotes(26, 0.7D);
            this.playSound(SoundEvents.IRON_GOLEM_DEATH, 0.9F, 1.4F);
        }
        super.die(source);
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件（{@code VenusModule.registerSpawnPlacements} 注册）。
     *
     * <p>非自然来源（刷怪蛋 / 指令 / 结构生成）一律放行 —— 否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<FrostStalkerEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        // 云海群岛的岛体在 180~300 层：只挡虚空，不设上限。
        if (pos.getY() < 40) {
            return false;
        }
        // 0.84 格高的实体：自身与上方一格都要是空气。
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        // 脚下要有实心承托面，且不能是树叶/菌盖这种能穿过去的方块。
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || ground.is(BlockTags.LEAVES)) {
            return false;
        }
        // 只住在金属霜原高地：其它金星群系有各自的怪，跑错群系看到的就是另一套生态。
        boolean correctBiome = level.getBiome(pos).unwrapKey()
                .map(key -> key.location().equals(VenusModule.id("metal_frost_highlands")))
                .orElse(false);
        if (!correctBiome) {
            return false;
        }
        return Monster.isDarkEnoughToSpawn(level, pos, random);
    }

    // ================================================================== 声音

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.22F, 1.5F);
    }

    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    // ================================================================== 掉落与其他

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level, DamageSource source,
                                       boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        if (this.random.nextFloat() < 0.6F) {
            this.spawnAtLocation(new net.minecraft.world.item.ItemStack(ModItems.FROST_SCALE.get(), 1));
        }
        if (this.random.nextFloat() < 0.4F) {
            this.spawnAtLocation(new net.minecraft.world.item.ItemStack(ModItems.STATIC_SAC.get(), 1));
        }
    }

    /** 扁平宽体：剔除盒别贴着判定箱，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.7D);
    }

    // ================================================================== 潜行—扑击 AI

    /**
     * 唯一的移动/攻击 goal：远距离慢速潜行，中距离起跳扑击，贴脸咬击。
     *
     * <p>刻意不挂 {@code MeleeAttackGoal}：那个 goal 一锁定就以全速直线冲过来，
     * 会把「低伏潜行者」演成一只普通僵尸。</p>
     */
    private static final class StalkAndPounceGoal extends Goal {

        private final FrostStalkerEntity stalker;
        private int repathCooldown;

        StalkAndPounceGoal(FrostStalkerEntity stalker) {
            this.stalker = stalker;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.stalker.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
        }

        @Override
        public void stop() {
            this.stalker.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = this.stalker.getTarget();
            if (target == null) {
                return;
            }
            this.stalker.getLookControl().setLookAt(target, 20.0F, 20.0F);
            double distance = this.stalker.distanceTo(target);
            if (distance > STALK_RANGE) {
                this.stalker.getNavigation().stop();
                return;
            }
            if (distance > 5.5D) {
                // 潜行段：半速接近，保持低伏。
                if (--this.repathCooldown <= 0) {
                    this.repathCooldown = 12;
                    this.stalker.getNavigation().moveTo(target, 0.55D);
                }
            } else if (distance > 2.6D) {
                if (--this.repathCooldown <= 0) {
                    this.repathCooldown = 6;
                    this.stalker.getNavigation().moveTo(target, 1.0D);
                }
                if (this.stalker.pounceCooldown <= 0 && this.stalker.onGround()
                        && distance >= POUNCE_MIN && distance <= POUNCE_MAX
                        && this.stalker.hasLineOfSight(target)) {
                    this.stalker.startPounce(target);
                }
            } else {
                this.stalker.getNavigation().stop();
                if (this.stalker.biteCooldown <= 0) {
                    this.stalker.doHurtTarget(target);
                }
            }
        }
    }
}
