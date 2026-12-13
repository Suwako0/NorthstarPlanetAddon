package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.item.PressureHammerItem;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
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
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

/**
 * 黄铜执事（Brass Deacon）—— 云港遗迹的机械执事 / 守门人（设计草案第 5 章 #8，精英）。
 *
 * <p>几何与动画来自 Blockbench 工程 {@code build/scratch/models/brass_deacon.bbmodel}（只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/brass_deacon.geo.json} —— 23 根骨骼 / 141 个方块 / 256×256 逐面 UV。
 *       头部是一整片黄铜面罩（只有一条横向观察缝，没有五官）；胸口嵌一枚圆形压力表
 *       （表圈 + 表盘 + 两根指针都是几何，不靠贴图）；四肢每处关节都套着黄铜环、缝里是深色关节芯；
 *       肩甲是两片独立的圆壳，肩根留出深色关节缝；下身是前中开衩的分片裙甲；
 *       后腰装一具<b>上弦曲柄</b>（红色握柄，{@code crank} 骨在待机动画里整圈转动 —— 他就是靠这个上弦的）；
 *       右手挂一把<b>压力锤</b>（钢制锤头 + 表 + 阀，{@code hammer} 挂骨随手臂动）。</li>
 *   <li>{@code animations/entity/brass_deacon.animation.json} ——
 *       {@code idle}（4 s 呼吸 + 曲柄整圈转）、{@code walk}（1 s，腿 ±34°）、
 *       {@code guard}（2.4 s 扫视，头先转、身子后转）、
 *       {@code slam}（0.9 s 过顶蓄力 → 砸地 → 收势，主臂 172°）、
 *       {@code vent}（1.6 s 泄压抖动）、{@code hurt}（0.45 s）、{@code death}（1.8 s 仰面倒下）。</li>
 *   <li>{@code textures/entity/brass_deacon.png} —— 黄铜三阶 + 前文明合金银 + 关节炭灰 + 表盘米白 + 曲柄暗红。</li>
 * </ul>
 *
 * <p>模型实测 0.958 × 1.956 × 0.459 格，判定箱照此设 0.9 × 1.96（旧值是照抄卫道士的 0.6 × 1.95 ——
 * 0.6 连两侧肩甲都包不住，玩家照着肩膀砍会整个打空），视高 1.72 落在观察缝高度。</p>
 *
 * <h2>生成条件</h2>
 * <ul>
 *   <li><b>云港遗迹（主要来源）</b>：{@code CloudHarborFeature#spawnGuard} 以 75% 概率在中央甲板生成
 *       1 只，{@link MobSpawnType#STRUCTURE} → {@link #finalizeSpawn} 里 {@code setPersistenceRequired()}，
 *       永不自然消失；</li>
 *   <li><b>云海群岛自然生成（补充）</b>：由 {@code VenusModule#registerSpawnPlacements} 登记
 *       {@code ON_GROUND} + {@link #checkSpawnRules}，群系 {@code cloud_archipelago} 的
 *       {@code spawners.monster} 里权重 6 / 1 只（稀有）。只认金星维度、y ≥ 150（云岛岛体高度）、
 *       脚下实心、头顶两格空气 —— 岛上开阔处站岗，不钻洞穴；</li>
 *   <li><b>刷怪蛋</b>：{@code brass_deacon_spawn_egg}（黄铜色壳 + 炭灰斑点）。</li>
 * </ul>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>站岗</b>：绕出生点 12 格内慢走巡逻（0.4 速度），目标离开 24 格就回位；</li>
 *   <li><b>察觉</b>：16 格内看见玩家 → {@code guard} 姿态扫视 + 一声钟鸣（报信）；</li>
 *   <li><b>重锤</b>：2.6 格内普通挥锤 14 点（26 tick 冷却）；</li>
 *   <li><b>压力锤砸地（招牌）</b>：3.2 格内且冷却好了就 {@code slam} —— 过顶蓄力 0.4 s，
 *       第 10 tick 落地：半径 3 格内 6 点伤害 + 击退，<b>对 Boss 追加 2 点过载值</b>
 *       （与玩家用压力锤右键震荡波走同一条 {@link AbstractBossEntity#addOverloadFromMechanic} 路径）；</li>
 *   <li><b>泄压</b>：砸地后有 45% 概率、或血量掉到 45% 以下时进入 {@code vent}（32 tick），
 *       期间不动，后腰阀门喷白汽；</li>
 *   <li><b>杂项</b>：每 80~160 tick 从肩根 / 后腰漏一丝蒸汽；受击退回 {@code hurt} 姿态。</li>
 * </ul>
 *
 * <p>动画走<b>单控制器</b>（idle / walk / guard / slam / vent / hurt / death 抢同一批骨骼）：
 * 拆两个控制器会互相覆盖，表现为「只有手臂动、身子不动」。</p>
 */
public class BrassDeaconEntity extends Monster implements GeoEntity {

    // ------------------------------------------------------------------ 资源
    private static final ResourceLocation GEO = VenusModule.id("geo/entity/brass_deacon.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/brass_deacon.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/brass_deacon.animation.json");

    /** 模型真实高度：31.3 模型单位 ≈ 1.956 格（判定箱 1.96）。 */
    public static final float MODEL_HEIGHT = 1.956F;
    /** 模型真实宽度（两片肩甲外沿）：0.958 格。 */
    public static final float MODEL_WIDTH = 0.958F;

    // ------------------------------------------------------------------ 动作 id（同步位）
    public static final int ACTION_NONE = 0;
    /** 压力锤砸地。 */
    public static final int ACTION_SLAM = 1;
    /** 泄压。 */
    public static final int ACTION_VENT = 2;
    /** 受击。 */
    public static final int ACTION_HURT = 3;

    // ------------------------------------------------------------------ 数值
    /** 砸地伤害（与压力锤震荡波同源）。 */
    public static final float SLAM_DAMAGE = PressureHammerItem.SHOCKWAVE_DAMAGE;
    /** 砸地半径（格）。 */
    public static final float SLAM_RADIUS = PressureHammerItem.SHOCKWAVE_RADIUS;
    /** 砸地给 Boss 的过载值（与压力锤右键同源）。 */
    public static final double SLAM_OVERLOAD = 2.0D;

    /** 普通挥锤伤害。 */
    private static final float HAMMER_DAMAGE = 14.0F;
    private static final int HAMMER_COOLDOWN = 26;
    /** 砸地判定触发点：动画 0.9 s，落地在第 10 tick（0.48 s）—— 与 {@code slam} 动画同步。 */
    private static final int SLAM_ANIM_TICKS = 18;
    private static final int SLAM_IMPACT_TICK = 10;
    private static final int SLAM_COOLDOWN = 100;
    private static final int VENT_ANIM_TICKS = 32;
    private static final int VENT_COOLDOWN = 300;
    private static final int HURT_ANIM_TICKS = 9;
    /** 血量低于这个比例就有机会泄压。 */
    private static final float VENT_HEALTH_FRACTION = 0.45F;
    /** 砸地之后进入泄压的概率。 */
    private static final float VENT_AFTER_SLAM_CHANCE = 0.45F;
    /** 巡逻 / 归位的范围。 */
    private static final double HOME_RADIUS = 12.0D;
    private static final double LEASH_RADIUS = 24.0D;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_GUARD = RawAnimation.begin().thenLoop("guard");
    private static final RawAnimation ANIM_SLAM = RawAnimation.begin().then("slam", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_VENT = RawAnimation.begin().then("vent", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            BrassDeaconEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int actionTicks;
    private int hammerCooldown;
    private int slamCooldown;
    private int ventCooldown;
    private int ambientTicks = 100;
    private int chimeTicks = 200;
    private boolean slamImpactDone;
    /** 站岗点（结构生成时就是遗迹里出生那一点；自然生成时是它第一次落脚的位置）。 */
    @Nullable
    private BlockPos homePos;

    public BrassDeaconEntity(EntityType<? extends BrassDeaconEntity> type, Level level) {
        super(type, level);
        this.xpReward = 12;
        // 常规怪不设 setPersistenceRequired：结构生成的那一只在 finalizeSpawn 里单独设，
        // 自然生成的要能正常消失，否则云海里的实体只增不减。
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

    /**
     * 属性：60 HP / 14 伤害 / 10 护甲 / 0.2 速度 / 32 追随。
     *
     * <p>跟原设计一致，另外补了 0.45 的击退抗性：它是一具黄铜机体，被木剑戳一下不该整体后退半格。</p>
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60.0D)
                .add(Attributes.ATTACK_DAMAGE, HAMMER_DAMAGE)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.2D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new DeaconGuardGoal(this));
        this.goalSelector.addGoal(2, new ReturnHomeGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.4D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件（{@code VenusModule.registerSpawnPlacements} 注册）。
     *
     * <p>非自然来源（刷怪蛋 / 指令 / 结构生成）一律放行 —— 否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<BrassDeaconEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        // 云海群岛的岛体在 150 层以上：低处的酸滩、菌林、霜原有各自的怪。
        if (pos.getY() < 150 || pos.getY() > 320) {
            return false;
        }
        // 两格高的直立机体：自己与上方一格都要是空气。
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || ground.is(BlockTags.LEAVES)) {
            return false;
        }
        // 只住在云海群岛（云港遗迹就在这个群系）。
        boolean correctBiome = level.getBiome(pos).unwrapKey()
                .map(key -> key.location().equals(VenusModule.id("cloud_archipelago")))
                .orElse(false);
        if (!correctBiome) {
            return false;
        }
        // 遗迹守卫是站在开阔甲板上的，不看亮度：白天露天也会刷，
        // 但权重只有 6 / 最多 1 只，不能像酸潮水母那样成群。
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /**
     * 出生收尾：记住站岗点、握上压力锤；结构生成的那一只设成永不清除。
     *
     * <p>压力锤是<b>模型的挂骨几何</b>（{@code hammer} 骨），这里同时把 `pressure_hammer` 装进主手：
     * 一是让 AI / 掉落 / 其它模组读主手时看到的是真锤子，二是它死后还能掉一把（掉率 5%，
     * 不会变成压力锤农场）。</p>
     */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.homePos = this.blockPosition();
        this.equipPressureHammer();
        if (spawnType == MobSpawnType.STRUCTURE) {
            // 云港守卫是遗迹的一部分：玩家走开它也不该被清掉。
            this.setPersistenceRequired();
        }
        return data;
    }

    /** 主手装上压力锤（同时关掉「锤子掉率」以外的装备掉率）。 */
    public void equipPressureHammer() {
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PRESSURE_HAMMER.get()));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.05F);
    }

    // ================================================================== 状态读写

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

    public boolean isBusy() {
        return this.getAction() != ACTION_NONE;
    }

    public BlockPos getHomePos() {
        return this.homePos == null ? this.blockPosition() : this.homePos;
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：七段动画抢的是同一批骨骼。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<BrassDeaconEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(0.9D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        int action = this.getAction();
        if (action == ACTION_SLAM) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_SLAM);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_VENT) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_VENT);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_HURT) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D
                || this.walkAnimation.speed() > 0.05F;
        if (moving) {
            state.getController().setAnimationSpeed(0.85D + this.walkAnimation.speed()).setAnimation(ANIM_WALK);
            return PlayState.CONTINUE;
        }
        // 站住了但还有目标：切到「执事站岗」的扫视姿态，而不是发呆。
        if (this.getTarget() != null) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_GUARD);
            return PlayState.CONTINUE;
        }
        state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_IDLE);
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
            return;
        }
        if (this.hammerCooldown > 0) {
            this.hammerCooldown--;
        }
        if (this.slamCooldown > 0) {
            this.slamCooldown--;
        }
        if (this.ventCooldown > 0) {
            this.ventCooldown--;
        }
        // 动作推进：砸地在第 10 tick 落地结算。
        if (this.actionTicks > 0) {
            int action = this.getAction();
            this.actionTicks--;
            if (action == ACTION_SLAM && !this.slamImpactDone
                    && this.actionTicks <= SLAM_ANIM_TICKS - SLAM_IMPACT_TICK) {
                this.slamImpactDone = true;
                this.doSlamImpact();
            }
            if (this.actionTicks <= 0) {
                this.entityData.set(DATA_ACTION, (byte) ACTION_NONE);
                this.slamImpactDone = false;
                // 砸完就给自己放汽：45% 概率进入泄压。
                int finished = action;
                if (finished == ACTION_SLAM && this.ventCooldown <= 0
                        && this.random.nextFloat() < VENT_AFTER_SLAM_CHANCE) {
                    this.startVent();
                }
            }
        }
        // 血量低于 45% 时找机会泄压（血少 = 压力高）。
        if (!this.isBusy() && this.ventCooldown <= 0
                && this.getHealth() < this.getMaxHealth() * VENT_HEALTH_FRACTION) {
            this.startVent();
        }
        if (--this.ambientTicks <= 0) {
            this.ambientTicks = 80 + this.random.nextInt(80);
            this.emitSteam(1, 0.2D);
        }
        if (--this.chimeTicks <= 0) {
            // 机械执事会「报时」：一声很轻的钟鸣。
            this.chimeTicks = 220 + this.random.nextInt(160);
            this.playSound(SoundEvents.BELL_BLOCK, 0.25F, 1.65F);
        }
    }

    /** 肩根 / 后腰漏出来的蒸汽。 */
    private void emitSteam(int count, double speed) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        double yaw = Math.toRadians(this.getYRot());
        // 模型朝 -Z，yaw 0 时正面是 +Z 的反方向：后腰那具泄压阀在局部 +Z 一侧，
        // 换算到世界坐标就是 (+sin(yaw), -cos(yaw))。算反了会从面罩上喷汽。
        double backX = Math.sin(yaw) * 0.28D;
        double backZ = -Math.cos(yaw) * 0.28D;
        server.sendParticles(ParticleTypes.CLOUD,
                this.getX() + backX, this.getY() + 1.05D, this.getZ() + backZ,
                count, 0.16D, 0.1D, 0.16D, speed);
        server.sendParticles(ParticleTypes.SMOKE,
                this.getX(), this.getY() + 1.42D, this.getZ(), Math.max(1, count / 2),
                0.34D, 0.06D, 0.34D, 0.01D);
    }

    // ================================================================== 战斗

    /**
     * 压力锤砸地：半径 3 格内 6 点伤害 + 击退；对 Boss 追加 2 点过载。
     *
     * <p>和玩家用压力锤右键的震荡波是同一条机制路径（{@link AbstractBossEntity#addOverloadFromMechanic}），
     * 所以「遗迹守卫砸 Boss」也能把 Boss 砸出过载窗口 —— 这是设计里那条联动链。</p>
     */
    private void doSlamImpact() {
        this.playSound(SoundEvents.ANVIL_LAND, 1.4F, 1.1F);
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.12D, this.getZ(),
                24, 1.5D, 0.08D, 1.5D, 0.04D);
        server.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 0.25D, this.getZ(),
                18, 1.1D, 0.1D, 1.1D, 0.12D);
        AABB area = this.getBoundingBox().inflate(SLAM_RADIUS, 1.5D, SLAM_RADIUS);
        List<LivingEntity> targets = this.level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != this && entity.isAlive() && !this.isAlliedTo(entity)
                        && entity.distanceToSqr(this) <= (SLAM_RADIUS + 0.4D) * (SLAM_RADIUS + 0.4D));
        for (LivingEntity target : targets) {
            target.hurt(this.damageSources().mobAttack(this), SLAM_DAMAGE);
            Vec3 push = target.position().subtract(this.position());
            Vec3 flat = new Vec3(push.x, 0.0D, push.z);
            if (flat.lengthSqr() > 1.0E-4D) {
                flat = flat.normalize();
                target.knockback(0.55D, flat.x, flat.z);
            }
            if (target instanceof AbstractBossEntity boss) {
                boss.addOverloadFromMechanic(SLAM_OVERLOAD);
            }
        }
    }

    /** 进入砸地（由 AI 调用）：停步、转向目标、播 slam。 */
    public void startSlam() {
        if (this.isBusy() || this.slamCooldown > 0) {
            return;
        }
        this.getNavigation().stop();
        this.slamImpactDone = false;
        this.slamCooldown = SLAM_COOLDOWN;
        this.setAction(ACTION_SLAM, SLAM_ANIM_TICKS);
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.9F, 0.7F);
        LivingEntity target = this.getTarget();
        if (target != null) {
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            this.getLookControl().tick();
        }
    }

    /** 进入泄压：停步、喷汽、播 vent。 */
    public void startVent() {
        if (this.isBusy()) {
            return;
        }
        this.getNavigation().stop();
        this.ventCooldown = VENT_COOLDOWN;
        this.setAction(ACTION_VENT, VENT_ANIM_TICKS);
        this.playSound(SoundEvents.FIRE_EXTINGUISH, 0.8F, 1.7F);
        this.emitSteam(14, 0.12D);
    }

    /** 普通挥锤：14 点伤害、26 tick 冷却。 */
    public void swingHammer(LivingEntity target) {
        if (this.hammerCooldown > 0 || target == null || !target.isAlive()) {
            return;
        }
        this.hammerCooldown = HAMMER_COOLDOWN;
        this.doHurtTarget(target);
        this.playSound(SoundEvents.ANVIL_LAND, 0.5F, 1.5F);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ(), 6, 0.3D, 0.3D, 0.3D, 0.02D);
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide && this.getAction() != ACTION_VENT) {
            this.setAction(ACTION_HURT, HURT_ANIM_TICKS);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE,
                    this.getX(), this.getY() + 1.0D, this.getZ(), 16, 0.5D, 0.6D, 0.5D, 0.02D);
            this.playSound(SoundEvents.IRON_GOLEM_DEATH, 1.0F, 0.85F);
        }
        super.die(source);
    }

    // ================================================================== 声音 / 其它

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BELL_BLOCK;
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
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.22F, 1.35F);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        super.dropCustomDeathLoot(level, source, hitByPlayer);
        this.spawnAtLocation(new ItemStack(ModItems.CLOUD_MAP_FRAGMENT.get(), 1));
        this.spawnAtLocation(new ItemStack(ModItems.PRE_CIVILIZATION_ALLOY.get(), 2));
        if (this.random.nextFloat() < 0.5F) {
            this.spawnAtLocation(new ItemStack(ModItems.AEROSTAT_CORE.get(), 1));
        }
    }

    // ================================================================== NBT

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.homePos != null) {
            tag.putLong("HomePos", this.homePos.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomePos")) {
            this.homePos = BlockPos.of(tag.getLong("HomePos"));
        }
    }

    // ================================================================== AI

    /**
     * 唯一的移动 / 攻击 goal：慢速逼近 → 2.6 格内挥锤 → 3.2 格内有机会就砸地。
     *
     * <p>刻意不挂 {@code MeleeAttackGoal}：那个 goal 会以全速贴脸平 A，
     * 把「沉重的机械执事」演成一只拿锤子的僵尸；它应该是走两步、站定、砸一下。</p>
     */
    private static final class DeaconGuardGoal extends Goal {

        private final BrassDeaconEntity deacon;
        private int repathCooldown;
        private boolean warned;

        DeaconGuardGoal(BrassDeaconEntity deacon) {
            this.deacon = deacon;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.deacon.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
            this.warned = false;
        }

        @Override
        public void stop() {
            this.deacon.getNavigation().stop();
            this.warned = false;
        }

        @Override
        public void tick() {
            LivingEntity target = this.deacon.getTarget();
            if (target == null) {
                return;
            }
            this.deacon.getLookControl().setLookAt(target, 25.0F, 25.0F);
            if (!this.warned) {
                this.warned = true;
                // 发现入侵者：先报信一声，再动手 —— 执事的礼貌。
                this.deacon.playSound(SoundEvents.BELL_RESONATE, 0.9F, 1.2F);
            }
            // 正在砸地 / 泄压 / 受击：这一帧什么都不做，等状态机走完。
            if (this.deacon.isBusy()) {
                this.deacon.getNavigation().stop();
                return;
            }
            double distance = this.deacon.distanceTo(target);
            if (distance > LEASH_RADIUS) {
                this.deacon.getNavigation().stop();
                return;
            }
            // 3.2 格内优先砸地（冷却好了的话），否则贴身挥锤。
            if (distance <= SLAM_RADIUS + 0.2D && this.deacon.slamCooldown <= 0) {
                this.deacon.startSlam();
                return;
            }
            if (distance <= 2.6D) {
                this.deacon.getNavigation().stop();
                this.deacon.swingHammer(target);
                return;
            }
            if (--this.repathCooldown <= 0) {
                this.repathCooldown = 10;
                this.deacon.getNavigation().moveTo(target, 0.55D);
            }
        }
    }

    /**
     * 离岗太远就走回去。
     *
     * <p>它不会追玩家追到天涯海角：超过 24 格放掉目标，超过 12 格就往站岗点走。
     * 遗迹不会被一只守门怪拖着走位。</p>
     */
    private static final class ReturnHomeGoal extends Goal {

        private final BrassDeaconEntity deacon;
        private int repathCooldown;

        ReturnHomeGoal(BrassDeaconEntity deacon) {
            this.deacon = deacon;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (this.deacon.isBusy()) {
                return false;
            }
            LivingEntity target = this.deacon.getTarget();
            double fromHome = this.deacon.distanceToSqr(Vec3.atCenterOf(this.deacon.getHomePos()));
            if (target != null) {
                // 追出 24 格：放弃目标，回位。
                return fromHome > LEASH_RADIUS * LEASH_RADIUS;
            }
            return fromHome > HOME_RADIUS * HOME_RADIUS;
        }

        @Override
        public boolean canContinueToUse() {
            return this.deacon.distanceToSqr(Vec3.atCenterOf(this.deacon.getHomePos())) > 2.0D
                    && !this.deacon.isBusy();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
            this.deacon.setTarget(null);
        }

        @Override
        public void stop() {
            this.deacon.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (--this.repathCooldown <= 0) {
                this.repathCooldown = 20;
                this.deacon.getNavigation().moveTo(
                        this.deacon.getHomePos().getX() + 0.5D,
                        this.deacon.getHomePos().getY(),
                        this.deacon.getHomePos().getZ() + 0.5D,
                        0.4D);
            }
        }
    }
}
