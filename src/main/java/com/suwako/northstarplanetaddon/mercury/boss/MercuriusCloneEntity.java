package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.entity.SolarStormImmune;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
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
import java.util.UUID;

/**
 * 墨丘利的分身 / 残影（设计案 3.3「双蛇分身」「残影」）。
 *
 * <p>HUD 上它们是两个真的墨丘利（同一个占位渲染器），区别只在血量与会不会打人：</p>
 * <ul>
 *   <li><b>双蛇分身</b>（P3 入场）：40 HP、普攻 6，会追着玩家打；全部清完后真身进入破防 3 秒；</li>
 *   <li><b>残影</b>（P2 起 HP &lt; 50%）：5 HP、不攻击，只负责把玩家的判断能力和弹道挡住。</li>
 * </ul>
 *
 * <p>分身与真身共用一套「被打就疼」的机制，但它们不是 {@code AbstractBossEntity}：不占护甲板、
 * 不进 DPS 窗口、不触发 Boss 血条 —— 否则清分身会变成一场独立的小 Boss 战。</p>
 *
 * <p>它们也是 {@link SolarStormImmune}：真身住在水星的太阳风暴里，分身是同一套躯体，
 * 被天气每秒灼烧会让「清分身换破防」这条机制在中途自己失效。</p>
 */
public class MercuriusCloneEntity extends Monster implements GeoEntity, SolarStormImmune {

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** 攻击型分身：40 HP / 6 攻击。 */
    private static final double CLONE_HEALTH = 40.0D;
    /** 残影：5 HP，不攻击。 */
    private static final double DECOY_HEALTH = 5.0D;

    @Nullable
    private UUID ownerId;
    private boolean decoy;

    public MercuriusCloneEntity(EntityType<? extends MercuriusCloneEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, CLONE_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.42D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D);
    }

    /** 由真身召唤时调用：绑定归属、设定血量档位。 */
    public void configure(MercuriusEntity owner, boolean decoy) {
        this.ownerId = owner.getUUID();
        this.decoy = decoy;
        double health = decoy ? DECOY_HEALTH : CLONE_HEALTH;
        var maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(health);
        }
        this.setHealth((float) health);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(7, new RandomStrollGoal(this, 0.8D));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ================================================================== GeckoLib 动画接线
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    /** 分身只会走路 / 打人 / 死，全部用真身那套动画。 */
    private PlayState mainController(AnimationState<MercuriusCloneEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        double speedSqr = this.getDeltaMovement().horizontalDistanceSqr();
        RawAnimation movement = speedSqr > 0.02D ? ANIM_RUN : (speedSqr > 4.0E-4D ? ANIM_WALK : ANIM_IDLE);
        state.getController().setAnimationSpeed(1.0D).setAnimation(movement);
        return PlayState.CONTINUE;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        // 残影不打架：目标一出现就丢掉
        if (this.decoy && this.getTarget() != null) {
            this.setTarget(null);
        }
        // 真身死了 / 被移除 → 分身跟着散
        if (this.ownerId != null && this.tickCount % 20 == 0) {
            MercuriusEntity owner = this.owner();
            if (owner == null || !owner.isAlive()) {
                this.discard();
            }
        }
    }

    @Nullable
    private MercuriusEntity owner() {
        if (this.ownerId == null || !(this.level() instanceof net.minecraft.server.level.ServerLevel server)) {
            return null;
        }
        return server.getEntity(this.ownerId) instanceof MercuriusEntity owner ? owner : null;
    }

    public boolean isDecoy() {
        return this.decoy;
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        // 残影没有攻击：碰上了也不掉血
        return !this.decoy && super.doHurtTarget(target);
    }

    @Override
    public void die(DamageSource source) {
        MercuriusEntity owner = this.owner();
        if (owner != null) {
            // 报的是「自己」的 UUID：真身的 summons 表以分身 UUID 为键，
            // 传 ownerId 等于让真身去删它自己的条目 —— 分身永远清不掉、破防永远不触发。
            owner.onSummonDied(this.getUUID(), this.decoy);
        }
        super.die(source);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("MercuryDecoy", this.decoy);
        if (this.ownerId != null) {
            tag.putUUID("MercuryOwner", this.ownerId);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.decoy = tag.getBoolean("MercuryDecoy");
        this.ownerId = tag.contains("MercuryOwner") ? tag.getUUID("MercuryOwner") : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITHER_SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
    }
}
