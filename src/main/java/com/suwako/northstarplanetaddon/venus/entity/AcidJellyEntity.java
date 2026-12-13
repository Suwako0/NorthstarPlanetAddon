package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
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

import javax.annotation.Nullable;

/**
 * 酸潮水母（Acid Tide Jelly）—— 金星酸海 / 云海上空漂浮的机械水母。
 *
 * <p>几何来自 Blockbench 工程 {@code build/scratch/models/acid_jelly.bbmodel}：八边形双层伞盖 + 发光呼吸环 +
 * 八根伞骨 + 四条分节触手，19 根骨骼 / 162 个方块。动画 {@code idle / float / spray / hurt / death}。</p>
 *
 * <h2>行为</h2>
 * <ul>
 *   <li><b>悬停</b>：不受重力，自己按「下方地表高度 + 1.6~2.4 格」维持浮空高度，叠加正弦轻微起伏；</li>
 *   <li><b>巡游</b>：无目标时在出生点 12 格内随机取点漂过去，到点停顿 1~3 秒；</li>
 *   <li><b>追击</b>：锁定 24 格内的玩家，保持 3 格间距平行漂移；贴到 2 格内改为下压并每 20 tick 撞一次；</li>
 *   <li><b>喷酸</b>：3~16 格且视线通畅时每 3~5 秒喷一发酸囊（{@link AcidGlobEntity}），
 *       酸雨季（{@link AcidMonsoonManager#isAcidRaining}）冷却减半；</li>
 *   <li><b>接触</b>：2.2 格内每 20 tick 造成 4 点酸伤并挂 {@code 腐蚀} 200 tick；</li>
 *   <li><b>死亡</b>：原地炸一圈酸液，2.5 格内的活物吃 2 点酸伤 + 腐蚀 100 tick。</li>
 * </ul>
 *
 * <h2>生成条件（{@link #checkSpawnRules}）</h2>
 * <ul>
 *   <li>只在金星的两个维度（{@code northstar:venus} / {@code northstar_planet_addon:venus_clouds}）；</li>
 *   <li>y 50~160，且自身与上方 2 格必须是空气（悬浮生物不能卡在方块里）；</li>
 *   <li>下方 12 格内必须有落脚面（酸液面或地面），否则是虚空/云海空洞；</li>
 *   <li>自然生成以外的来源（刷怪蛋 / 指令 / Boss 召唤）直接放行。</li>
 * </ul>
 */
public class AcidJellyEntity extends Monster implements GeoEntity {

    // ------------------------------------------------------------------ 战斗数值
    /** 接触伤害。 */
    public static final float CONTACT_DAMAGE = 4.0F;
    /** 接触附带的腐蚀时长（10s）。 */
    public static final int CORROSION_TICKS = 200;
    /** 喷酸射程。 */
    public static final double SPIT_RANGE = 16.0D;
    /** 喷酸最小距离（再近就直接撞，不喷）。 */
    private static final double SPIT_MIN_RANGE = 2.6D;
    /** 接触判定半径。 */
    private static final double TOUCH_RANGE = 2.2D;

    // ------------------------------------------------------------------ 移动
    /**
     * 追击水平速度（每 tick 的转向加速度，不是最终速度）。
     *
     * <p>稳态速度 ≈ 该值 /(1 − 0.86 × 0.91)，约 0.17 格/tick（3.4 格/s）——比疾跑玩家慢，
     * 12 血的怪不该追得人跑不掉；它的威胁在 3~16 格的喷酸，不在速度。</p>
     */
    private static final double CHASE_SPEED = 0.038D;
    /** 巡游水平速度（稳态约 0.12 格/tick）。 */
    private static final double WANDER_SPEED = 0.026D;
    /** 巡游半径。 */
    private static final int WANDER_RADIUS = 12;
    /** 悬浮高度范围：地表上方 1.6~2.4 格。 */
    private static final double HOVER_MIN = 1.6D;
    private static final double HOVER_MAX = 2.4D;

    // ------------------------------------------------------------------ 动画
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLOAT = RawAnimation.begin().thenLoop("float");
    private static final RawAnimation ANIM_SPRAY = RawAnimation.begin().then("spray", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 动作 id：0 = 无，1 = 喷酸，2 = 受击。客户端动画控制器按它切片段。 */
    public static final int ACTION_NONE = 0;
    public static final int ACTION_SPRAY = 1;
    public static final int ACTION_HURT = 2;

    private static final EntityDataAccessor<Byte> DATA_ACTION = SynchedEntityData.defineId(
            AcidJellyEntity.class, EntityDataSerializers.BYTE);

    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            VenusModule.id("entities/acid_jelly"));

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 浮动高度（地表到脚底），每只略有不同。 */
    private double hoverHeight;
    @Nullable
    private Vec3 wanderTarget;
    private int wanderTicks;
    private int sprayCooldown;
    private int sprayWindup;
    private int actionTicks;

    public AcidJellyEntity(EntityType<? extends AcidJellyEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 3;
        this.hoverHeight = HOVER_MIN + this.random.nextDouble() * (HOVER_MAX - HOVER_MIN);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 12.0D)
                .add(Attributes.ATTACK_DAMAGE, CONTACT_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.15D)
                .add(Attributes.FLYING_SPEED, 0.15D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.SAFE_FALL_DISTANCE, 999.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, (byte) ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        // 只保留「看」和「选目标」：位移由本类自己算（悬浮生物走地面寻路会一直报 no route）。
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== 客户端动画

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / float / spray / hurt / death 抢的是同一批骨骼，拆开会互相覆盖。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<AcidJellyEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        int action = this.getAction();
        if (action == ACTION_SPRAY) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_SPRAY);
            return PlayState.CONTINUE;
        }
        if (action == ACTION_HURT) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_HURT);
            return PlayState.CONTINUE;
        }
        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 4.0E-4D;
        state.getController().setAnimationSpeed(1.0D).setAnimation(moving ? ANIM_FLOAT : ANIM_IDLE);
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
        if (this.sprayWindup > 0 && --this.sprayWindup <= 0) {
            this.fireAcidGlob();
        }
        this.tickHover();
        this.tickAttack();
    }

    /** 悬浮位移：自己算速度，不用寻路。 */
    private void tickHover() {
        Vec3 pos = this.position();
        Vec3 steering = Vec3.ZERO;
        LivingEntity target = this.getTarget();
        Vec3 aimPoint;

        if (target != null && target.isAlive()) {
            aimPoint = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
            Vec3 flat = new Vec3(aimPoint.x - pos.x, 0.0D, aimPoint.z - pos.z);
            double dist = flat.length();
            if (dist > 3.2D) {
                steering = steering.add(flat.normalize().scale(CHASE_SPEED));
            } else if (dist < 1.8D && dist > 1.0E-3D) {
                steering = steering.add(flat.normalize().scale(-CHASE_SPEED * 0.55D));
            }
            // 竖直方向追到目标身体高度（贴脸时整体下压，方便接触伤害生效）
            double heightBias = dist < 3.0D ? 0.0D : 0.35D;
            double targetY = aimPoint.y + heightBias;
            steering = steering.add(0.0D, Mth.clamp((targetY - pos.y) * 0.05D, -0.045D, 0.045D), 0.0D);
        } else {
            if (this.wanderTarget == null || --this.wanderTicks <= 0
                    || pos.distanceToSqr(this.wanderTarget) < 4.0D) {
                this.pickWanderTarget();
            }
            aimPoint = this.wanderTarget;
            Vec3 flat = new Vec3(aimPoint.x - pos.x, 0.0D, aimPoint.z - pos.z);
            if (flat.length() > 1.5D) {
                steering = steering.add(flat.normalize().scale(WANDER_SPEED));
            }
            double anchorY = this.groundBelow() + this.hoverHeight
                    + Math.sin((this.tickCount + this.getId() * 7) * 0.05D) * 0.16D;
            steering = steering.add(0.0D, Mth.clamp((anchorY - pos.y) * 0.05D, -0.03D, 0.03D), 0.0D);
        }

        Vec3 movement = this.getDeltaMovement().scale(0.86D).add(steering);
        // 限速，免得被爆炸/水流甩飞
        if (movement.horizontalDistanceSqr() > 0.09D) {
            Vec3 flat = new Vec3(movement.x, 0.0D, movement.z).normalize().scale(0.3D);
            movement = new Vec3(flat.x, movement.y, flat.z);
        }
        this.setDeltaMovement(movement);

        // 朝向：有目标看目标，否则看漂移方向
        Vec3 look = target != null && target.isAlive() ? aimPoint
                : (movement.horizontalDistanceSqr() > 1.0E-4D
                        ? pos.add(movement.x * 20.0D, 0.0D, movement.z * 20.0D)
                        : null);
        if (look != null) {
            this.faceTowards(look);
        }
    }

    /** 把身体与头一起转向某个点（模型面向 -Z，所以 yaw 要 -90）。 */
    private void faceTowards(Vec3 point) {
        double dx = point.x - this.getX();
        double dz = point.z - this.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return;
        }
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYHeadRot(yaw);
        this.yHeadRotO = yaw;
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
    }

    /** 取脚下地表（含酸液面）的高度；脚下 12 格内没有东西就退回自身下方 8 格。 */
    private double groundBelow() {
        int x = Mth.floor(this.getX());
        int z = Mth.floor(this.getZ());
        int top = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        double fallback = this.getY() - 8.0D;
        return Math.max(top, fallback);
    }

    private void pickWanderTarget() {
        BlockPos home = this.blockPosition();
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 3.0D + this.random.nextDouble() * (WANDER_RADIUS - 3.0D);
        double x = home.getX() + 0.5D + Math.cos(angle) * radius;
        double z = home.getZ() + 0.5D + Math.sin(angle) * radius;
        double y = this.groundBelow() + this.hoverHeight;
        this.wanderTarget = new Vec3(x, y, z);
        this.wanderTicks = 80 + this.random.nextInt(120);
    }

    // ================================================================== 攻击

    private void tickAttack() {
        if (this.sprayCooldown > 0) {
            this.sprayCooldown--;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.sprayWindup > 0) {
            return;
        }
        double dist = this.distanceTo(target);
        if (dist <= TOUCH_RANGE) {
            if (this.tickCount % 20 == 0) {
                this.contactHit(target);
            }
            return;
        }
        if (dist > SPIT_MIN_RANGE && dist <= SPIT_RANGE && this.sprayCooldown <= 0
                && this.hasLineOfSight(target)) {
            this.setAction(ACTION_SPRAY, 24);
            this.sprayWindup = 11;
            boolean raining = AcidMonsoonManager.isAcidRaining(this.level());
            this.sprayCooldown = (raining ? 30 : 60) + this.random.nextInt(20);
            this.playSound(SoundEvents.SLIME_SQUISH, 1.1F, 0.65F);
        }
    }

    private void contactHit(LivingEntity target) {
        if (target.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(this.level(), this),
                CONTACT_DAMAGE)) {
            target.addEffect(new MobEffectInstance(ModEffects.CORROSION, CORROSION_TICKS, 0));
            this.playSound(SoundEvents.SLIME_ATTACK, 1.0F, 0.7F);
        }
    }

    /** 喷出一发酸囊；飞向目标身体中心，带一点下坠，命中后炸一圈。 */
    private void fireAcidGlob() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        Vec3 origin = this.position().add(0.0D, 1.25D, 0.0D);
        Vec3 aim = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D).subtract(origin);
        AcidGlobEntity glob = new AcidGlobEntity(server, this);
        glob.setPos(origin.x, origin.y, origin.z);
        glob.shoot(aim.x, aim.y, aim.z, 1.15F, 3.0F);
        server.addFreshEntity(glob);
        server.playSound(null, this.blockPosition(), SoundEvents.SLIME_ATTACK, this.getSoundSource(), 1.2F, 0.55F);
        server.sendParticles(com.suwako.northstarplanetaddon.fx.TechParticleOptions.acidDroplet(
                        0x8BE04A, 0x2E5B1E, 0.35F, 0.15F, 10, 0.04F),
                origin.x, origin.y, origin.z, 6, 0.12D, 0.12D, 0.12D, 0.02D);
    }

    // ================================================================== 死亡 / 掉落

    @Override
    protected boolean shouldDropLoot() {
        // 阿佛洛狄忒召唤出来的个体不掉战利品：否则每次召唤都在免费发酸囊与硫晶。
        return !this.getTags().contains(
                com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity.SUMMON_TAG);
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return LOOT;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ITEM_SLIME,
                    this.getX(), this.getY() + 0.6D, this.getZ(), 24, 0.55D, 0.4D, 0.55D, 0.06D);
            server.sendParticles(com.suwako.northstarplanetaddon.fx.TechParticleOptions.acidDroplet(
                            0x8BE04A, 0x2E5B1E, 0.5F, 0.2F, 16, 0.06F),
                    this.getX(), this.getY() + 0.6D, this.getZ(), 18, 0.6D, 0.5D, 0.6D, 0.05D);
            // 死亡爆酸：2.5 格内的活物吃 2 点酸伤 + 腐蚀
            AABB burst = new AABB(this.getBoundingBox().getCenter(), this.getBoundingBox().getCenter())
                    .inflate(2.5D);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, burst,
                    e -> e != this && e.isAlive() && !(e instanceof AcidJellyEntity))) {
                victim.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(server, this), 2.0F);
                victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 100, 0));
            }
        }
        super.die(source);
    }

    // ================================================================== 生成条件

    /**
     * 自然生成条件：金星维度 + 开阔空气 + 下方有落脚面。
     *
     * <p>刷怪蛋 / 指令 / Boss 召唤一律放行，否则 {@code /summon} 在别的维度会静默失败。</p>
     */
    public static boolean checkSpawnRules(EntityType<AcidJellyEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!AcidMonsoonManager.isVenusDimension(level.getLevel())) {
            return false;
        }
        if (pos.getY() < 50 || pos.getY() > 160) {
            return false;
        }
        // 悬浮生物：自身与上方两格必须都是空气
        if (!level.getBlockState(pos).isAir()
                || !level.getBlockState(pos.above()).isAir()
                || !level.getBlockState(pos.above(2)).isAir()) {
            return false;
        }
        // 下方 12 格内要有落脚面（酸液面 / 地面 / 云岛），否则是虚空
        for (int dy = 1; dy <= 12; dy++) {
            if (!level.getBlockState(pos.below(dy)).isAir()) {
                return true;
            }
        }
        return false;
    }

    // ================================================================== 其他

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("HoverHeight", this.hoverHeight);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HoverHeight")) {
            this.hoverHeight = Mth.clamp(tag.getDouble("HoverHeight"), HOVER_MIN, HOVER_MAX);
        }
    }

    /** 触手垂到判定箱外，剔除盒要外扩，否则贴脸时整只消失。 */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.35D);
    }

    /** 悬浮生物被玩家推着走会很怪。 */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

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
    public int getAmbientSoundInterval() {
        return 120;
    }

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide) {
            this.setAction(ACTION_HURT, 9);
        }
        return hurt;
    }
}
