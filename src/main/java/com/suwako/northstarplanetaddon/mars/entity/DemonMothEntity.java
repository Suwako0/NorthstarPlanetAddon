package com.suwako.northstarplanetaddon.mars.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import com.suwako.northstarplanetaddon.mars.registry.ModEffects;
import com.suwako.northstarplanetaddon.mars.registry.ModItems;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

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

    /** 玩家魂灵召唤的友方个体：不攻击玩家、自动索敌敌对生物、12 秒后消散。 */
    public static final int ALLY_LIFETIME_TICKS = 12 * 20;
    /** 友方恶魔蛾把「正在攻击主人的实体」视为优先目标的搜索半径（格，与幻翼 32 格索敌范围一致）。 */
    private static final double ALLY_PRIORITY_RANGE = 32.0D;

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

    /** 是否为玩家魂灵召唤的友方个体。 */
    private boolean allySummoned;
    /** 友方个体的主人 UUID（玩家魂灵召唤时写入）。 */
    @Nullable
    private UUID allyOwner;
    /** 召唤时缓存的主人引用：主人未登记进世界玩家列表（如测试 mock）或跨维度查询失败时兜底。 */
    @Nullable
    private transient Player allyOwnerRef;
    /** 友方个体的剩余存在 tick（从召唤出来那一刻开始倒数）。 */
    private int allyLifeTicks;
    /** 目标切换后强制保持「无目标」的服务端 tick 数：让原版幻翼的俯冲状态机彻底停下并重新锚定新目标。 */
    private int allyRetargetDelay;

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

    /**
     * 保留原版幻翼的飞行 / 俯冲 AI，再额外加一个「友方索敌」目标：
     * 野生个体该目标不启用（照旧只扑玩家）；被玩家魂灵召唤的友方个体启用，
     * 并在 {@link #canAttack(LivingEntity, TargetingConditions)} 里把玩家从原版目标里全部排除。
     */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.targetSelector.addGoal(0, new AllyTargetGoal());
    }

    /**
     * 友方恶魔蛾的自动索敌，优先级从高到低：
     * <ol>
     *   <li><b>正在锁定 / 攻击主人的实体</b>（主人 {@code getLastHurtByMob()}，以及目标就是主人的生物；
     *       包括 PvP 里攻击主人的其他玩家，不要求它是 {@link Enemy}）；</li>
     *   <li>附近最近的敌对生物（{@link Enemy} 等）。</li>
     * </ol>
     */
    private final class AllyTargetGoal extends Goal {

        private int nextScanTick;
        /** 运行中（已有目标时）重新扫描「目标为主人的生物」的节流计数。 */
        private int targeterScanTick;

        @Override
        public boolean canUse() {
            if (!DemonMothEntity.this.allySummoned) {
                return false;
            }
            // 刚清空目标后必须让「目标为空」的状态完整保留 2 个服务端 tick：
            // 原版幻翼的索敌目标在同一 tick 内被重新填上时，它的俯冲状态机（PhantomAttackStrategyGoal）
            // 根本看不到目标清空，会继续绕着旧目标的上空盘旋，新目标形同虚设。
            if (DemonMothEntity.this.allyRetargetDelay > 0) {
                DemonMothEntity.this.allyRetargetDelay--;
                return false;
            }
            Player owner = DemonMothEntity.this.getAllyOwner();
            LivingEntity current = DemonMothEntity.this.getTarget();

            // 每 tick 都先查「主人最近被谁伤害」（便宜），主人被攻击时立刻转火，不等 20 tick 扫描节流
            if (owner != null) {
                LivingEntity attacker = DemonMothEntity.this.findOwnerAttacker(owner, false);
                if (attacker != null) {
                    if (current != null && current != attacker) {
                        DemonMothEntity.this.setTarget(null);
                        DemonMothEntity.this.allyRetargetDelay = 2;
                        this.nextScanTick = 0;
                        return false;
                    }
                    DemonMothEntity.this.setTarget(attacker);
                    return true;
                }
                // 主人已经不再被攻击：之前锁定的「非敌对但攻击过主人」的目标立即作废
                if (current != null && !DemonMothEntity.this.isValidAllyTarget(current)) {
                    DemonMothEntity.this.setTarget(null);
                    DemonMothEntity.this.allyRetargetDelay = 2;
                    this.nextScanTick = 0;
                    return false;
                }
            }

            if (this.nextScanTick > 0) {
                this.nextScanTick--;
                return false;
            }
            this.nextScanTick = 20;

            // 20 tick 一次的完整扫描：额外覆盖「目标已经锁定主人、但还没真正出手」的生物
            if (owner != null) {
                LivingEntity attacker = DemonMothEntity.this.findOwnerAttacker(owner, true);
                if (attacker != null) {
                    if (current != null && current != attacker) {
                        DemonMothEntity.this.setTarget(null);
                        DemonMothEntity.this.allyRetargetDelay = 2;
                        this.nextScanTick = 0;
                        return false;
                    }
                    DemonMothEntity.this.setTarget(attacker);
                    return true;
                }
            }
            if (current != null && DemonMothEntity.this.isValidAllyTarget(current)) {
                return false;
            }
            List<Mob> candidates = DemonMothEntity.this.level().getEntitiesOfClass(Mob.class,
                    DemonMothEntity.this.getBoundingBox().inflate(24.0D, 16.0D, 24.0D),
                    candidate -> candidate != DemonMothEntity.this
                            && DemonMothEntity.this.isValidAllyTarget(candidate));
            if (candidates.isEmpty()) {
                return false;
            }
            candidates.sort(Comparator.comparingDouble(DemonMothEntity.this::distanceToSqr));
            DemonMothEntity.this.setTarget(candidates.get(0));
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (!DemonMothEntity.this.allySummoned) {
                return false;
            }
            LivingEntity current = DemonMothEntity.this.getTarget();
            Player owner = DemonMothEntity.this.getAllyOwner();
            if (owner != null) {
                // 每 tick 都检查主人最近被谁伤害（便宜）；「目标锁定主人但还没出手」的生物每 10 tick 扫一次
                if (--this.targeterScanTick <= 0) {
                    this.targeterScanTick = 10;
                }
                LivingEntity attacker = DemonMothEntity.this.findOwnerAttacker(owner, this.targeterScanTick == 10);
                if (attacker != null) {
                    // 主人正在被攻击：无论当前目标是谁，立刻转火到攻击主人的实体
                    if (current != attacker) {
                        DemonMothEntity.this.setTarget(null);
                        DemonMothEntity.this.allyRetargetDelay = 2;
                        return false;
                    }
                    return true;
                }
            }
            if (current != null && !DemonMothEntity.this.isValidAllyTarget(current)) {
                DemonMothEntity.this.setTarget(null);
                DemonMothEntity.this.allyRetargetDelay = 2;
                return false;
            }
            return DemonMothEntity.this.isValidAllyTarget(current);
        }

        @Override
        public void stop() {
            // 目标失效被停下后，下一次 canUse 立刻重新索敌（不额外等 20 tick 的扫描间隔）
            this.nextScanTick = 0;
        }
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
        if (this.allySummoned && !level().isClientSide) {
            Player owner = getAllyOwner();
            if (owner == null || !owner.isAlive() || owner.isSpectator()) {
                discard();
                return;
            }
        }
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.allySummoned && --this.allyLifeTicks <= 0) {
            // 友方召唤物：从召唤出来起最多存在 12 秒，到期直接消散（不掉落）
            this.discard();
            return;
        }
        if (this.allySummoned && !this.hasEffect(MobEffects.GLOWING)) {
            // 友方标识：整段存续期间保持发光效果（被意外清除时补回，例如被奶桶 / 其它效果移除）
            this.addEffect(new MobEffectInstance(MobEffects.GLOWING, ALLY_LIFETIME_TICKS, 0, false, false));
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
        // 友方魂灵召唤的恶魔蛾属于玩家阵营：不对任何玩家撒腐蚀鳞粉，避免误伤主人
        if (!this.allySummoned) {
            for (Player player : level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(SPRAY_RADIUS))) {
                if (player.isCreative() || player.hasEffect(ModEffects.CORROSION_RESISTANCE)) {
                    continue;
                }
                player.addEffect(new MobEffectInstance(ModEffects.CORROSION, 120, 0), this);
                sprayed = true;
            }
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

    /**
     * 免掉一切环境伤害：白天黑夜都不掉血。野生个体的生物 / 玩家攻击照旧有效（仍然可以杀死）；
     * <b>玩家魂灵召唤的友方个体额外免疫一切玩家来源的伤害</b>（近战、箭矢、玩家投掷物等，
     * 判定口径为伤害源的造成者或直接造成者是玩家），非玩家来源（其它生物、环境）照常生效。
     */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (this.allySummoned
                && (source.getEntity() instanceof Player || source.getDirectEntity() instanceof Player)) {
            return true;
        }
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
        if (this.allySummoned) {
            return this.isValidAllyTarget(target) && super.canAttack(target);
        }
        return !(target instanceof AresEntity) && super.canAttack(target);
    }

    /**
     * 原版幻翼的索敌目标（{@code PhantomAttackPlayerTargetGoal}）以及飞行/俯冲目标判定的
     * 持续条件，都会调用这个重载。友方个体在这里只放行「敌人」与「正在攻击主人的实体」：
     * 主人本人、无关玩家、友方恶魔蛾一律返回 {@code false}，所以原版「只扑玩家」的索敌
     * 不会乱打路人；而 PvP 中正在攻击主人的玩家会被放行，成为优先目标。
     */
    @Override
    public boolean canAttack(LivingEntity target, TargetingConditions conditions) {
        if (this.allySummoned) {
            return this.isValidAllyTarget(target) && super.canAttack(target, conditions);
        }
        return super.canAttack(target, conditions);
    }

    /**
     * 友方恶魔蛾的合法攻击目标：
     * <ul>
     *   <li>敌对生物（{@link Enemy}），外加不以 {@code Enemy} 标记自己的两个 Boss（阿瑞斯、梦眠月鹿）；</li>
     *   <li>正在锁定 / 攻击主人的任何实体（{@link #isAttackingOwner}）—— 包括 PvP 中攻击主人的其他玩家、
     *       以及其它阵营的宠物 / 中立生物。</li>
     * </ul>
     * 主人本人、主人自己的宠物、其它友方恶魔蛾一律不是目标。
     */
    private boolean isValidAllyTarget(@Nullable LivingEntity target) {
        if (target == null || target == this || !target.isAlive() || target.level() != level()
                || target instanceof SulfurCloneEntity || target.getUUID().equals(allyOwner)) {
            return false;
        }
        if (target instanceof DemonMothEntity other && other.allySummoned) {
            return false;
        }
        Player owner = this.getAllyOwner();
        if (owner == null || owner.isAlliedTo(target) || target.isAlliedTo(owner)) return false;
        if (target instanceof Player player) {
            // 主人本人永远不是目标；只有正在攻击主人的其他玩家（PvP）才是
            if (player.isCreative() || player.isSpectator() || !owner.canHarmPlayer(player)) {
                return false;
            }
            return isAttackingOwner(player, owner);
        }
        if (target instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        if (target instanceof Enemy || target instanceof AresEntity || target instanceof MoonDeerEntity) {
            return true;
        }
        // 非敌对生物 / 其它玩家阵营的宠物：只有它在锁定或刚攻击过主人时才打
        return isAttackingOwner(target, owner);
    }

    /** 该实体是不是正在锁定 / 攻击主人的那个「优先目标」。 */
    private static boolean isAttackingOwner(LivingEntity candidate, @Nullable Player owner) {
        if (owner == null) {
            return false;
        }
        if (owner.getLastHurtByMob() == candidate) {
            return true;
        }
        return candidate instanceof Mob mob && mob.getTarget() == owner;
    }

    /**
     * 寻找正在攻击主人的实体：
     * <ol>
     *   <li>主人最近一次受伤的来源（{@code getLastHurtByMob}），覆盖近战 / 弓箭 / PvP 玩家；</li>
     *   <li>{@code scanTargeting} 为真时，再扫描主人周围 24 格内「目标就是主人」的生物
     *       （还没出手但已经锁定主人的僵尸 / 骷髅 / 其它阵营宠物）。</li>
     * </ol>
     */
    @Nullable
    private LivingEntity findOwnerAttacker(Player owner, boolean scanTargeting) {
        LivingEntity lastAttacker = owner.getLastHurtByMob();
        if (lastAttacker != null && lastAttacker != owner && lastAttacker != this
                && lastAttacker.distanceToSqr(owner) <= ALLY_PRIORITY_RANGE * ALLY_PRIORITY_RANGE
                && this.isValidAllyTarget(lastAttacker)) {
            return lastAttacker;
        }
        if (!scanTargeting) {
            return null;
        }
        List<Mob> targeting = this.level().getEntitiesOfClass(Mob.class,
                owner.getBoundingBox().inflate(ALLY_PRIORITY_RANGE, 16.0D, ALLY_PRIORITY_RANGE),
                mob -> mob != this && mob.getTarget() == owner && this.isValidAllyTarget(mob));
        if (targeting.isEmpty()) {
            return null;
        }
        targeting.sort(Comparator.comparingDouble(owner::distanceToSqr));
        return targeting.get(0);
    }

    /** 友方恶魔蛾的主人（玩家）；主人不在线 / 不在当前维度时为 {@code null}。 */
    @Nullable
    private Player getAllyOwner() {
        if (this.allyOwner == null) {
            return null;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            Player online = serverLevel.getPlayerByUUID(this.allyOwner);
            if (online != null) {
                this.allyOwnerRef = online;
                return online;
            }
        }
        // 回退：只认同一维度里的缓存引用（主人换维度后旧维度的恶魔蛾不再按旧坐标找人）
        if (this.allyOwnerRef != null && this.allyOwner.equals(this.allyOwnerRef.getUUID())
                && this.allyOwnerRef.level() == this.level()) {
            return this.allyOwnerRef;
        }
        return null;
    }

    // ------------------------------------------------------------------ v1.10：Boss 召唤物不掉落

    /** 临时友军不随区块保存，避免重载后突破单人数量上限。 */
    @Override
    public boolean shouldBeSaved() {
        return !allySummoned && super.shouldBeSaved();
    }

    /** 存档标记键：由阿瑞斯召唤出来的个体。 */
    private static final String TAG_SUMMONED = "SummonedByAres";

    @Override
    public boolean saveAsPassenger(CompoundTag tag) {
        return !allySummoned && super.saveAsPassenger(tag);
    }
    /** 存档标记键：由玩家魂灵召唤出来的友方个体。 */
    private static final String TAG_ALLY_SUMMONED = "AllySummoned";
    private static final String TAG_ALLY_OWNER = "AllyOwner";
    private static final String TAG_ALLY_LIFE = "AllyLifeTicks";

    /** 由阿瑞斯召唤出来的个体：掉落与经验一律为无。 */
    private boolean summoned;

    public void markSummoned() {
        this.summoned = true;
    }

    public boolean isSummoned() {
        return this.summoned;
    }

    /**
     * 把这只恶魔蛾标记为玩家魂灵召唤的友方个体：
     * 主人 = 玩家，存在时间 12 秒，不掉落、不给经验，行为切到友方索敌。
     */
    public void markAllySummoned(Player owner) {
        this.allySummoned = true;
        this.setPersistenceRequired();
        this.allyOwner = owner.getUUID();
        this.allyOwnerRef = owner;
        this.allyLifeTicks = ALLY_LIFETIME_TICKS;
        this.markSummoned();
        // 友方标识：发光效果，便于在混战中与野生恶魔蛾区分
        this.addEffect(new MobEffectInstance(MobEffects.GLOWING, ALLY_LIFETIME_TICKS, 0, false, false));
    }

    /** 是否为玩家魂灵召唤的友方个体。 */
    public boolean isAllySummoned() {
        return this.allySummoned;
    }

    /** 友方个体的主人 UUID；野生 / 阿瑞斯召唤物为 {@code null}。 */
    @Nullable
    public UUID getAllyOwnerUuid() {
        return this.allyOwner;
    }

    /** 友方个体剩余存在 tick（未到期前 > 0）；野生 / 阿瑞斯召唤物恒为 0。 */
    public int getAllyLifeTicks() {
        return this.allyLifeTicks;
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
        compound.putBoolean(TAG_ALLY_SUMMONED, this.allySummoned);
        if (this.allyOwner != null) {
            compound.putUUID(TAG_ALLY_OWNER, this.allyOwner);
        }
        compound.putInt(TAG_ALLY_LIFE, this.allyLifeTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        this.summoned = compound.getBoolean(TAG_SUMMONED);
        this.allySummoned = compound.getBoolean(TAG_ALLY_SUMMONED);
        this.allyOwner = compound.hasUUID(TAG_ALLY_OWNER) ? compound.getUUID(TAG_ALLY_OWNER) : null;
        this.allyLifeTicks = compound.getInt(TAG_ALLY_LIFE);
        if (this.allySummoned && this.allyLifeTicks <= 0) {
            // 旧数据 / 缺字段时兜底：不因为负数立刻消失
            this.allyLifeTicks = ALLY_LIFETIME_TICKS;
        }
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
        // 友军保护：野生的 / 阿瑞斯召唤的恶魔蛾绝不伤害阿瑞斯；
        // 玩家魂灵召唤的友方个体例外 —— 阿瑞斯是它的敌对目标。
        if (!this.allySummoned && target instanceof AresEntity) {
            return false;
        }
        if (allySummoned && (!(target instanceof LivingEntity victim) || !isValidAllyTarget(victim))) {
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
