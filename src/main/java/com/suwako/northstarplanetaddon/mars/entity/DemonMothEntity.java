package com.suwako.northstarplanetaddon.mars.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.mars.registry.ModEffects;
import com.suwako.northstarplanetaddon.mars.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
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
 * 火星恶魔蛾。
 *
 * <p>服务端逻辑：继承原版幻翼（复用其飞行 AI 与碰撞箱缩放），叠加鳞粉效果与「优先扑向
 * 运转中的机械方块」的取敌行为。**不再腐蚀机械结构**（鳞粉只作用于生物）。</p>
 *
 * <p>客户端表现：由 GeckoLib 驱动，模型 {@code geo/entity/demon_moth.geo.json}
 * （29 根骨骼 / 97 个立方体，四片两层翅板，翼展约 4.6 格、体长约 3 格，128x256 贴图），
 * 动画 {@code animations/entity/demon_moth.animation.json}：
 * {@code idle}（悬停：慢扇翅 + 腹部与触角飘动）、{@code fly}（赶路：0.4 s 快扇）、
 * {@code attack}（0.7 s 俯冲撕咬：先抬头蓄力，再压头俯冲，翅尖滞后）。</p>
 *
 * <ul>
 *     <li>生成：火山高地群系，夜晚；</li>
 *     <li>掉落：恶魔蛾翼膜 1-2、暗红鳞粉 0-2；</li>
 *     <li>对抗：穿 3 件以上火星钢护甲获得「耐腐蚀」，免疫鳞粉腐蚀。</li>
 * </ul>
 */
public class DemonMothEntity extends Phantom implements GeoEntity {

    /** 鳞粉喷洒间隔（tick）。 */
    private static final int SPRAY_INTERVAL = 40;

    /** 鳞粉作用半径（格）。 */
    private static final double SPRAY_RADIUS = 6.0D;

    /** 每 tick 位移超过 0.02 格就算「在飞」，否则算「悬停」。 */
    private static final double MOVE_EPS_SQR = 0.0004D;

    /** 生成时把本体抬到的巡航高度（格）。 */
    private static final double SPAWN_LIFT = 18.0D;

    private static final byte ACTION_NONE = 0;
    private static final byte ACTION_ATTACK = 1;
    /** attack 动画长度 0.7 s = 14 tick。 */
    private static final int ATTACK_ANIMATION_TICKS = 14;
    /** 俯冲中重复触发攻击动画的最小间隔，避免每 tick 重播。 */
    private static final int DIVE_REPEAT_COOLDOWN = 30;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation ANIM_ATTACK =
            RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);

    private static final EntityDataAccessor<Byte> DATA_ACTION =
            SynchedEntityData.defineId(DemonMothEntity.class, EntityDataSerializers.BYTE);

    /**
     * 动画副状态（同步字段）：0 = 悬停，1 = 巡航。
     *
     * <p>必须由服务端算好再同步：客户端实体的 {@code deltaMovement} 被自己的移动控制反复改写，
     * 渲染控制器拿它判断「有没有在动」会恒为某一侧 —— 实测表现就是永远播悬停、翅膀不扇。</p>
     */
    private static final EntityDataAccessor<Byte> DATA_MOVING =
            SynchedEntityData.defineId(DemonMothEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 仅服务端使用的动作倒计时。 */
    private int actionTicks;

    /** 下一次允许触发俯冲动画的 tick。 */
    private int nextDiveTick;

    public DemonMothEntity(EntityType<? extends Phantom> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    // ------------------------------------------------------------------ 同步数据 / 动画

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_MOVING, (byte) 0);
    }

    public byte getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    /** 上一 tick 是否真的在位移（服务端判定、同步给客户端驱动动画）。 */
    public boolean isMoving() {
        return this.entityData.get(DATA_MOVING) != 0;
    }

    private void startAction(byte action, int ticks) {
        this.entityData.set(DATA_ACTION, action);
        this.actionTicks = ticks;
    }

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // 单控制器：idle / fly / attack 抢的是同一批骨骼（body + 四翅 + 腹节），
        // 拆成两个控制器会互相覆盖（实测表现是攻击时翅不动、或者只有一半骨骼在动）。
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }

    private PlayState mainController(AnimationState<DemonMothEntity> state) {
        if (this.getAction() == ACTION_ATTACK) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_ATTACK);
            return PlayState.CONTINUE;
        }
        if (this.entityData.get(DATA_MOVING) != 0) {
            state.getController().setAnimationSpeed(1.15D).setAnimation(ANIM_FLY);
        } else {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_IDLE);
        }
        return PlayState.CONTINUE;
    }

    // ------------------------------------------------------------------ 行为

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        // 幻翼的盘旋锚点在 finalizeSpawn 里由父类写成「当前位置 +5 格」。用刷怪蛋贴地生成时，
        // 它就会永远在离地 1~10 格转圈，看着像贴着地面爬。先把本体抬到巡航高度，
        // 再让父类按新位置定锚点（super 里 anchorPoint = blockPosition().above(5)）。
        this.liftToCruise(level);
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        // 大型飞行生物：幻翼体型 3（更大的碰撞箱）
        this.setPhantomSize(3);
        return data;
    }

    /** 在生成点上方找到一段够它活动的空气（顶上 3 格要通），再抬上去；室内低矮时退而求其次。 */
    private void liftToCruise(LevelAccessor level) {
        for (int dy = (int) SPAWN_LIFT; dy >= 4; dy--) {
            BlockPos pos = this.blockPosition().above(dy);
            if (level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above(1)) && level.isEmptyBlock(pos.above(2))) {
                this.setPos(this.getX(), this.getY() + dy, this.getZ());
                return;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.actionTicks > 0 && --this.actionTicks == 0) {
            this.entityData.set(DATA_ACTION, ACTION_NONE);
        }
        // 用「本 tick 实际位移」判定巡飞/悬停，并同步给客户端（渲染控制器只读这个字段）。
        double mx = this.getX() - this.xo;
        double my = this.getY() - this.yo;
        double mz = this.getZ() - this.zo;
        byte moving = mx * mx + my * my + mz * mz > MOVE_EPS_SQR ? (byte) 1 : (byte) 0;
        if (this.entityData.get(DATA_MOVING) != moving) {
            this.entityData.set(DATA_MOVING, moving);
        }
        if (this.actionTicks == 0 && this.tickCount >= this.nextDiveTick) {
            this.maybeDive(serverLevel);
        }
        if (this.tickCount % SPRAY_INTERVAL == 0) {
            this.sprayScales(serverLevel);
        }
    }

    /**
     * 俯冲识别：幻翼的 AI 不暴露「正在俯冲」的状态，这里用「有目标 + 已在目标附近 + 正在下降」
     * 三个条件合成一个可读的俯冲起手，让 attack 动画在撞到玩家之前就演出来。
     */
    private void maybeDive(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        if (this.distanceToSqr(target) > 36.0D || this.getDeltaMovement().y > -0.04D) {
            return;
        }
        this.startAction(ACTION_ATTACK, ATTACK_ANIMATION_TICKS);
        this.nextDiveTick = this.tickCount + DIVE_REPEAT_COOLDOWN;
        level.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP,
                SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** 鳞粉是五格宽的薄翅抖下来的，判定盒只有本体；给准星一点余量，否则只能打身体。 */
    @Override
    public float getPickRadius() {
        return 2.0F;
    }

    /** 分泌鳞粉：只作用于生物（机械腐蚀已按需求移除）。 */
    private void sprayScales(ServerLevel level) {
        BlockPos pos = this.blockPosition();

        boolean sprayed = false;
        for (Player player : level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(SPRAY_RADIUS))) {
            if (player.isCreative() || player.hasEffect(ModEffects.CORROSION_RESISTANCE)) {
                continue;
            }
            player.addEffect(new MobEffectInstance(ModEffects.CORROSION, 120, 0), this);
            sprayed = true;
        }
        if (sprayed) {
            level.playSound(null, pos, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.HOSTILE, 0.7F, 0.6F);
            // 暗红鳞粉：三簇火花从翅下抖落，让「被鳞粉糊了一脸」这件事在画面上看得见。
            for (int burst = 0; burst < 3; burst++) {
                double x = this.getX() + (this.random.nextDouble() - 0.5D) * 3.0D;
                double y = this.getY() + 0.45D + this.random.nextDouble() * 0.35D;
                double z = this.getZ() + (this.random.nextDouble() - 0.5D) * 3.0D;
                level.sendParticles(
                        TechParticleOptions.spark(0xC0394B, 0x3E0A16, 0.35F, 0.9F, 18, 0.02F),
                        x, y, z, 6, 0.3D, 0.15D, 0.3D, 0.02D);
            }
        }

        // 旧的「扑向运转中的机械方块」是把 moveControl 的目标设到机械上方 2 格，
        // 但幻翼的 PhantomMoveControl 只读它自己的 moveTargetPoint，setWantedPosition 完全无效；
        // 就算有效，2 格也是贴地高度。Behavior 现在交给原版幻翼的盘旋/俯冲 AI，
        // 巡航天花板由上面的 SPAWN_LIFT + 幻翼自己的锚点逻辑（地表 +10~29）保证。
    }

    /**
     * 白天不燃烧 —— 这是「自动掉血」的根因。
     *
     * <p>{@code Phantom.tick()} 里有
     * {@code if (this.isAlive() && this.isSunBurnTick()) this.igniteForSeconds(8.0F);}，
     * 而 {@link Mob#isSunBurnTick()} 的默认实现是「白天 + 光照够 + 没淋雨」就返回 true。
     * 火星有自己的昼夜循环，所以幻翼在火星白天会被点燃并持续受火焰伤害。这里直接返回 false。</p>
     */
    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    /** 免疫火焰/岩浆本身（即使被别的来源点燃也不掉血）。 */
    @Override
    public boolean fireImmune() {
        return true;
    }

    /** 免掉一切环境伤害：白天黑夜都不掉血。<b>玩家与生物的攻击照旧有效</b>（仍然可以杀死）。 */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FREEZING)
                // 为了让 Boss（阿瑞斯）自毁时的 level.explode(...) 不伤害恶魔蛾 —— Explosion 是
                // 逐个对范围内实体造成伤害、无法按实体类型过滤，所以只能在这里整体豁免爆炸伤害。
                // 副作用：对 TNT、苦力怕等一切爆炸伤害也一并免疫。
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.FALL)
                || super.isInvulnerableTo(source);
    }

    /** 不与 Boss 互相仇恨：阿瑞斯视为友军（目标选择 / HurtByTargetGoal 都走这条判定）。 */
    @Override
    public boolean canAttack(LivingEntity target) {
        return !(target instanceof AresEntity) && super.canAttack(target);
    }

    // ------------------------------------------------------------------ v1.10：Boss 召唤物不掉落

    /** 存档标记键：由阿瑞斯召唤出来的个体。 */
    private static final String TAG_SUMMONED = "SummonedByAres";

    /** 由阿瑞斯召唤出来的个体：掉落与经验一律为无。 */
    private boolean summoned;

    public void markSummoned() {
        this.summoned = true;
    }

    public boolean isSummoned() {
        return this.summoned;
    }

    @Override
    public boolean shouldDropExperience() {
        return !this.summoned && super.shouldDropExperience();
    }

    /**
     * WP-5.2：{@code summoned} 必须进存档。
     *
     * <p>旧实现只把它放在内存里：Boss 战打到一半服务器重启 / 玩家退档，读档后这些由阿瑞斯召唤的
     * 恶魔蛾就变成「野生个体」，掉落翼膜与鳞粉、还能给经验 —— 也就是刷物品的漏洞。</p>
     */
    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putBoolean(TAG_SUMMONED, this.summoned);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        this.summoned = compound.getBoolean(TAG_SUMMONED);
    }

    @Override
    protected void dropFromLootTable(DamageSource source, boolean hitByPlayer) {
        if (this.summoned) {
            return;   // v1.10：召唤物不掉落任何战利品
        }
        super.dropFromLootTable(source, hitByPlayer);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        // 友军保护：即使被 AI / 外部逻辑强行指派，也绝不伤害阿瑞斯
        if (target instanceof AresEntity) {
            return false;
        }
        boolean hurt = super.doHurtTarget(target);
        if (hurt) {
            if (!this.level().isClientSide) {
                this.startAction(ACTION_ATTACK, ATTACK_ANIMATION_TICKS);
            }
            if (target instanceof LivingEntity living
                    && !living.hasEffect(ModEffects.CORROSION_RESISTANCE)) {
                living.addEffect(new MobEffectInstance(ModEffects.CORROSION, 100, 0), this);
            }
        }
        return hurt;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        if (this.summoned) {
            return;   // v1.10：Boss 的召唤物掉落为无
        }
        super.dropCustomDeathLoot(level, source, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.DEMON_MOTH_WING_MEMBRANE.get(), 1 + this.random.nextInt(2)));
        // 暗红鳞粉 0-2
        int dust = this.random.nextInt(3);
        if (dust > 0) {
            this.spawnAtLocation(new ItemStack(ModItems.DARK_RED_SCALE_DUST.get(), dust));
        }
    }

    @Override
    protected int getBaseExperienceReward() {
        return this.summoned ? 0 : Mth.nextInt(this.random, 5, 10);   // v1.10：召唤物无经验
    }
}
