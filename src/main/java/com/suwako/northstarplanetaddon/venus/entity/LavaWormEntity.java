package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.item.ItemStack;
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
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

/**
 * 熔管蠕虫（Lava Tube Worm）—— 金星熔管层的钻地伏击者。
 *
 * <p>几何来自 Blockbench 工程 {@code build/scratch/models/lava_worm.bbmodel}（只作制作期暂存）：
 * 9 节骨链 / 92 个方块 / 128×128 逐面 UV。每节三层梯形体节 + 顶盖 + 贯穿全身的背管隆起，
 * 节与节之间露出<b>熔芯</b>（发光层 {@code lava_worm_glowmask.png} 点亮，只有缝里发光）；
 * 头部是一块面板 + 两片小颚 + 口缝，背弓起、腹贴地、无腿只有腹下短刚毛，全长 17.9 模型单位
 * （1.12 格）、最高 5.8 单位（0.36 格）。</p>
 *
 * <h2>生成条件（{@link #checkSpawnRules}，由 {@code VenusModule#registerSpawnPlacements} 注册）</h2>
 * <ul>
 *   <li>只刷在<b>熔管长廊</b>（{@code northstar_planet_addon:lava_tube_galleries}），群系
 *       {@code spawners.monster} 里权重 8 / 1~2 只；</li>
 *   <li>仅金星维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y ∈ [-60, 120]（熔管层在地下；云岛 180 层以上不刷）；</li>
 *   <li>自身与上方一格都是空气、脚下是<b>实心承托面</b>（不能站树叶/菌盖）；</li>
 *   <li>亮度 ≤ 7（它住在暗处，白天露天不刷）；</li>
 *   <li>刷怪蛋 / 指令 / 结构生成一律放行，否则 {@code /summon} 在别的维度会静默失败。</li>
 * </ul>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>钻地伏击</b>：锁定目标后，若距离 5.5~11 格且冷却好了，就地钻入地面
 *       （{@code dig} 动画 + 渲染下沉 0.30 格），只留背部隆起露在外面；</li>
 *   <li><b>破土扑击</b>：目标进入 3.8 格（或潜伏超过 140 tick）时 {@code emerge} 起身，
 *       带一次向目标的跳跃扑击，空中贴近就结算伤害；</li>
 *   <li><b>近战</b>：2.2 格内直接咬击（12 点，30 tick 冷却），35 % 概率附加 3 秒点燃；</li>
 *   <li><b>受击脱战</b>：40 % 概率钻地并<b>换位</b>到攻击者另一侧 2.5~4 格处再冒头；</li>
 *   <li><b>熔岩生物</b>：{@code fireImmune}（火/岩浆/岩浆块全免疫），泡在岩浆里每 40 tick 回 1 点血；</li>
 *   <li><b>节缝熔光</b>：每 50~110 tick 从体节缝隙冒余烬粒子，破土时炸一圈岩浆粒子。</li>
 * </ul>
 *
 * <p>动画走单控制器（idle / crawl / dig / emerge / attack / hurt / death）：拆两个控制器会互相覆盖，
 * 表现为「只有身体后半动、头不动」。</p>
 */
public class LavaWormEntity extends Monster implements GeoEntity {

    // ------------------------------------------------------------------ 资源
    private static final ResourceLocation GEO = VenusModule.id("geo/entity/lava_worm.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/lava_worm.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/lava_worm.animation.json");

    /** 模型真实高度：5.8 模型单位 ≈ 0.36 格（判定箱 0.42）。 */
    public static final float MODEL_HEIGHT = 5.8F;

    // ------------------------------------------------------------------ 状态机
    /** 贴地爬行。 */
    public static final byte STATE_SURFACE = 0;
    /** 正在钻入（10 tick）。 */
    public static final byte STATE_DIGGING = 1;
    /** 已埋在地下，静止等待猎物靠近。 */
    public static final byte STATE_BURIED = 2;
    /** 正在破土（10 tick）。 */
    public static final byte STATE_EMERGING = 3;

    /** 动作 id：0 = 无，1 = 咬击/扑击，2 = 受击。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_ATTACK = 1;
    public static final int ACTION_HURT = 2;

    // ------------------------------------------------------------------ 数值
    /** 咬击伤害（设计 12 点，金星小怪里最高的一档）。 */
    public static final float BITE_DAMAGE = 12.0F;
    /** 咬击冷却。 */
    private static final int BITE_COOLDOWN = 30;
    /** 点燃概率与时长（3 秒）。 */
    private static final float IGNITE_CHANCE = 0.35F;
    private static final int IGNITE_TICKS = 60;
    /** 钻入 / 破土各自的时间。 */
    private static final int DIG_TICKS = 10;
    private static final int EMERGE_TICKS = 10;
    /** 潜伏上限：埋太久就自己冒头（否则玩家走开它永远不出来）。 */
    private static final int MAX_BURIED_TICKS = 140;
    /** 钻地冷却。 */
    private static final int BURROW_COOLDOWN = 160;
    /** 破土扑击的水平/垂直初速。 */
    private static final double LUNGE_SPEED = 0.55D;
    private static final double LUNGE_LIFT = 0.42D;
    /** 受击后钻地换位的概率。 */
    private static final float SHED_CHANCE = 0.40F;
    /** 渲染下沉深度（格）：完全埋入时只剩背管露出地面。 */
    private static final double SINK_BURIED = -0.30D;
    private static final double SINK_DIGGING = -0.13D;
    private static final double SINK_EMERGING = -0.10D;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_CRAWL = RawAnimation.begin().thenLoop("crawl");
    private static final RawAnimation ANIM_DIG = RawAnimation.begin().then("dig", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_EMERGE = RawAnimation.begin().then("emerge", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(
            LavaWormEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            LavaWormEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int stateTicks;
    private int actionTicks;
    private int buriedTicks;
    private int biteCooldownTicks;
    private int burrowCooldownTicks;
    private int ambientTicks = 40;
    private boolean lungeHit;
    /** 客户端平滑后的下沉量（格），只给渲染器用。 */
    private double renderSink;

    public LavaWormEntity(EntityType<? extends LavaWormEntity> type, Level level) {
        super(type, level);
        this.xpReward = 6;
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
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.ATTACK_DAMAGE, BITE_DAMAGE)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.15D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_SURFACE);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new BurrowAmbushGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.45D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 状态读写

    public byte getWormState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setWormState(byte state, int ticks) {
        this.entityData.set(DATA_STATE, state);
        this.stateTicks = ticks;
        if (state == STATE_BURIED) {
            this.buriedTicks = 0;
            this.getNavigation().stop();
        }
    }

    public boolean isSurface() {
        return this.getWormState() == STATE_SURFACE;
    }

    public boolean isBusyDigging() {
        byte state = this.getWormState();
        return state == STATE_DIGGING || state == STATE_EMERGING;
    }

    public boolean isBuried() {
        return this.getWormState() == STATE_BURIED;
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

    /** 渲染器用的下沉量（格，负数向下）。 */
    public double getRenderSink() {
        return this.renderSink;
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / crawl / dig / emerge / attack / hurt / death 抢的是同一批骨骼。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<LavaWormEntity> state) {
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
            state.getController().setAnimationSpeed(1.2D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        byte wormState = this.getWormState();
        if (wormState == STATE_DIGGING) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DIG);
            return PlayState.CONTINUE;
        }
        if (wormState == STATE_EMERGING) {
            state.getController().setAnimationSpeed(1.1D).setAnimation(ANIM_EMERGE);
            return PlayState.CONTINUE;
        }
        if (wormState == STATE_BURIED) {
            // 埋在土里：只留背管在外面慢慢起伏。
            state.getController().setAnimationSpeed(0.5D).setAnimation(ANIM_IDLE);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D
                || this.walkAnimation.speed() > 0.05F;
        state.getController().setAnimationSpeed(moving ? 1.15D : 1.0D).setAnimation(moving ? ANIM_CRAWL : ANIM_IDLE);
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

    // ================================================================== 每 tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 渲染下沉：钻入→埋住→破土，全部用一条平滑曲线，避免模型一帧跳进地里。
            double target = switch (this.getWormState()) {
                case STATE_DIGGING -> SINK_DIGGING;
                case STATE_BURIED -> SINK_BURIED;
                case STATE_EMERGING -> SINK_EMERGING;
                default -> 0.0D;
            };
            this.renderSink += (target - this.renderSink) * 0.28D;
            return;
        }
        if (this.stateTicks > 0) {
            this.stateTicks--;
        }
        if (this.actionTicks > 0 && --this.actionTicks <= 0) {
            this.entityData.set(DATA_ACTION, (byte) ACTION_NONE);
        }
        if (this.biteCooldownTicks > 0) {
            this.biteCooldownTicks--;
        }
        if (this.burrowCooldownTicks > 0) {
            this.burrowCooldownTicks--;
        }
        switch (this.getWormState()) {
            case STATE_DIGGING -> {
                this.getNavigation().stop();
                this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
                if (this.stateTicks <= 0) {
                    this.setWormState(STATE_BURIED, 0);
                    this.playSound(SoundEvents.MAGMA_CUBE_SQUISH, 1.0F, 0.7F);
                    this.emitParticles(ParticleTypes.SMOKE, 10, 0.45D, 0.04D);
                }
            }
            case STATE_BURIED -> {
                this.buriedTicks++;
                this.getNavigation().stop();
                this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
                if (this.buriedTicks % 40 == 0) {
                    this.emitParticles(ParticleTypes.SMOKE, 2, 0.35D, 0.02D);
                }
            }
            case STATE_EMERGING -> {
                if (this.stateTicks <= 0) {
                    this.setWormState(STATE_SURFACE, 0);
                }
            }
            default -> {
                // 熔岩生物：泡在岩浆里缓慢回血（fireImmune 由 EntityType 兜底）。
                if (this.isInLava() && this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
                    this.heal(1.0F);
                }
                // 破土后在空中的扑击命中判定。
                if (!this.lungeHit && !this.onGround() && this.getTarget() != null
                        && this.distanceToSqr(this.getTarget()) < 2.6D * 2.6D) {
                    this.lungeHit = true;
                    this.doHurtTarget(this.getTarget());
                }
            }
        }
        if (--this.ambientTicks <= 0) {
            this.ambientTicks = 50 + this.random.nextInt(60);
            this.emitParticles(ParticleTypes.FLAME, 1, 0.4D, 0.005D);
        }
    }

    private void emitParticles(net.minecraft.core.particles.SimpleParticleType type, int count, double spread,
                               double speed) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(type, this.getX(), this.getY() + 0.18D, this.getZ(), count,
                spread, 0.12D, spread, speed);
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件（{@code VenusModule.registerSpawnPlacements} 注册）。
     *
     * <p>非自然来源（刷怪蛋 / 指令 / 结构生成）一律放行 —— 否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<LavaWormEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        // 熔管层在地下：云海群岛的岛体在 180~300 层，不设下限会把它刷到没有头顶的地方去。
        if (pos.getY() < -60 || pos.getY() > 120) {
            return false;
        }
        // 扁平贴地生物：自身与上方一格都要是空气。
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || ground.is(BlockTags.LEAVES)) {
            return false;
        }
        // 只住在熔管长廊：其它金星群系（酸滩、菌林、霜原）有各自的怪。
        boolean correctBiome = level.getBiome(pos).unwrapKey()
                .map(key -> key.location().equals(VenusModule.id("lava_tube_galleries")))
                .orElse(false);
        if (!correctBiome) {
            return false;
        }
        if (level.getMaxLocalRawBrightness(pos) > 7) {
            return false;
        }
        return Monster.isDarkEnoughToSpawn(level, pos, random);
    }

    // ================================================================== 战斗

    /** 咬击：伤害 + 概率点燃 + attack 动画。 */
    public void bite(LivingEntity target) {
        if (this.biteCooldownTicks > 0 || target == null || !target.isAlive()) {
            return;
        }
        this.doHurtTarget(target);
        this.biteCooldownTicks = BITE_COOLDOWN;
        this.setAction(ACTION_ATTACK, 16);
        this.playSound(SoundEvents.MAGMA_CUBE_SQUISH, 1.0F, 0.9F);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            this.setAction(ACTION_ATTACK, 16);
            this.emitParticles(ParticleTypes.FLAME, 8, 0.4D, 0.03D);
            if (target instanceof LivingEntity living && this.random.nextFloat() < IGNITE_CHANCE) {
                living.igniteForSeconds(IGNITE_TICKS / 20.0F);
            }
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (!hurt || this.level().isClientSide) {
            return hurt;
        }
        this.setAction(ACTION_HURT, 8);
        // 受击脱战：钻地换位，从攻击者另一侧再冒头（旧版是隐身 + setPos(y-1)，会把自己埋进方块）。
        if (this.isSurface() && this.burrowCooldownTicks <= 0 && this.getRandom().nextFloat() < SHED_CHANCE
                && this.canBurrow()) {
            this.beginDig(true);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel) {
            this.emitParticles(ParticleTypes.LAVA, 18, 0.6D, 0.0D);
            this.playSound(SoundEvents.MAGMA_CUBE_DEATH, 1.0F, 0.8F);
        }
        super.die(source);
    }

    // ================================================================== 钻地动作

    /** 现在能不能钻：贴地、脚下有实心面、不在岩浆里、冷却好了、状态是贴地。 */
    public boolean canBurrow() {
        return this.isSurface() && this.onGround() && !this.isInLava() && this.burrowCooldownTicks <= 0
                && this.level().getBlockState(this.blockPosition().below()).isFaceSturdy(
                        this.level(), this.blockPosition().below(), Direction.UP);
    }

    /**
     * 开始钻入。
     *
     * @param relocate 是否顺便换位（受击脱战用）：在攻击者另一侧 2.5~4 格找一个能站的点并瞬移过去，
     *                 玩家看到的是「钻进去、在别处冒出来」。
     */
    public void beginDig(boolean relocate) {
        if (!this.canBurrow()) {
            return;
        }
        if (relocate) {
            this.relocateAwayFromTarget();
        }
        this.setWormState(STATE_DIGGING, DIG_TICKS);
        this.burrowCooldownTicks = BURROW_COOLDOWN;
        this.getNavigation().stop();
        this.playSound(SoundEvents.STONE_PLACE, 0.6F, 0.5F);
        this.emitParticles(ParticleTypes.SMOKE, 8, 0.35D, 0.03D);
    }

    /** 破土：起身 + 一次向目标的跳跃扑击。 */
    public void beginEmerge() {
        if (!this.isBuried()) {
            return;
        }
        this.setWormState(STATE_EMERGING, EMERGE_TICKS);
        this.playSound(SoundEvents.MAGMA_CUBE_SQUISH, 1.2F, 0.6F);
        this.emitParticles(ParticleTypes.LAVA, 14, 0.55D, 0.0D);
        LivingEntity target = this.getTarget();
        if (target != null) {
            Vec3 dir = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
            if (dir.lengthSqr() < 1.0E-4D) {
                dir = new Vec3(0.0D, 0.0D, 1.0D);
            }
            dir = dir.normalize().scale(LUNGE_SPEED);
            this.setDeltaMovement(dir.x, LUNGE_LIFT, dir.z);
            this.hasImpulse = true;
            this.lungeHit = false;
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
    }

    /** 潜伏是否已经超时（AI 用它决定「不等了，自己冒头」）。 */
    public boolean isBuriedTooLong() {
        return this.buriedTicks > MAX_BURIED_TICKS;
    }

    /** 钻到目标另一侧（受击脱战）。找不到合法落点就原地不动。 */
    private void relocateAwayFromTarget() {
        LivingEntity target = this.getTarget();
        Vec3 away;
        if (target != null) {
            away = new Vec3(this.getX() - target.getX(), 0.0D, this.getZ() - target.getZ());
        } else {
            away = new Vec3(this.random.nextDouble() - 0.5D, 0.0D, this.random.nextDouble() - 0.5D);
        }
        if (away.lengthSqr() < 1.0E-4D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        Vec3 dir = away.normalize();
        for (int attempt = 0; attempt < 8; attempt++) {
            double distance = 2.5D + this.random.nextDouble() * 1.5D;
            double angle = (this.random.nextDouble() - 0.5D) * 0.9D;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double dx = (dir.x * cos - dir.z * sin) * distance;
            double dz = (dir.x * sin + dir.z * cos) * distance;
            BlockPos candidate = BlockPos.containing(this.getX() + dx, this.getY(), this.getZ() + dz);
            if (this.canStandAt(candidate)) {
                this.setPos(candidate.getX() + 0.5D, candidate.getY(), candidate.getZ() + 0.5D);
                return;
            }
        }
    }

    /** 该点能否容纳碰撞箱（两格空气 + 脚下实心）。 */
    private boolean canStandAt(BlockPos pos) {
        if (pos.getY() < this.level().getMinBuildHeight() + 1 || pos.getY() > this.level().getMaxBuildHeight() - 2) {
            return false;
        }
        if (!this.level().getBlockState(pos).isAir() || !this.level().getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockPos below = pos.below();
        BlockState ground = this.level().getBlockState(below);
        if (!ground.isFaceSturdy(this.level(), below, Direction.UP)) {
            return false;
        }
        AABB box = this.getBoundingBox().move(pos.getX() + 0.5D - this.getX(),
                pos.getY() - this.getY(), pos.getZ() + 0.5D - this.getZ());
        return this.level().noCollision(this, box);
    }

    // ================================================================== 物理与杂项

    /** 埋在地下时不被推、也不推人。 */
    @Override
    public boolean isPushable() {
        return this.isSurface();
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 220;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.LAVA_POP;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.MAGMA_CUBE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.MAGMA_CUBE_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.MAGMA_CUBE_SQUISH, 0.18F, 1.5F);
    }

    /** 扁平贴地：剔除盒往外扩一圈，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.5D);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        if (this.random.nextFloat() < 0.7F) {
            this.spawnAtLocation(new ItemStack(ModItems.LAVA_GLAND.get(), 1));
        }
        if (this.random.nextFloat() < 0.2F) {
            this.spawnAtLocation(new ItemStack(ModItems.CORE_SHARD.get(), 1));
        }
    }

    // ================================================================== 伏击 AI

    /**
     * 唯一的移动/攻击 goal：追击 → 就地钻入埋伏 → 猎物靠近时破土扑击 → 咬击 → 冷却后再埋。
     *
     * <p>刻意不挂 {@code MeleeAttackGoal}：那个 goal 一锁定就以全速直线冲过来，
     * 会把「钻地伏击者」演成一只普通僵尸。</p>
     */
    private static final class BurrowAmbushGoal extends Goal {

        private final LavaWormEntity worm;
        private int repathCooldown;
        private boolean ambushAttempted;

        BurrowAmbushGoal(LavaWormEntity worm) {
            this.worm = worm;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.worm.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
            this.ambushAttempted = false;
        }

        @Override
        public void stop() {
            this.worm.getNavigation().stop();
            this.ambushAttempted = false;
        }

        @Override
        public void tick() {
            LivingEntity target = this.worm.getTarget();
            if (target == null) {
                return;
            }
            this.worm.getLookControl().setLookAt(target, 20.0F, 20.0F);
            double distance = this.worm.distanceTo(target);

            // 埋在地下：只看目标什么时候踩到头顶上。
            if (this.worm.isBuried()) {
                if (distance <= 3.8D || this.worm.isBuriedTooLong()) {
                    this.worm.beginEmerge();
                }
                return;
            }
            // 正在钻入 / 破土：什么都不做，等状态机自己走完。
            if (this.worm.isBusyDigging()) {
                return;
            }
            if (distance > 16.0D) {
                this.worm.getNavigation().stop();
                return;
            }
            // 中距离：有机会就当场埋伏（每次锁定只试一次）。
            if (distance > 5.5D && distance < 11.0D && !this.ambushAttempted && this.worm.canBurrow()) {
                this.ambushAttempted = true;
                if (this.worm.getRandom().nextInt(3) == 0) {
                    this.worm.beginDig(false);
                    return;
                }
            }
            if (distance > 2.2D) {
                if (--this.repathCooldown <= 0) {
                    this.repathCooldown = 8;
                    this.worm.getNavigation().moveTo(target, distance > 5.5D ? 0.9D : 1.25D);
                }
            } else {
                this.worm.getNavigation().stop();
                this.worm.bite(target);
            }
        }
    }
}
