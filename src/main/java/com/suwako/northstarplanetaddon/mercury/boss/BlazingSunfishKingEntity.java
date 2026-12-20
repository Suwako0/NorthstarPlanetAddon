package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.entity.BlazingSunfishEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * 灼阳鱼王 —— 水星精英战（设计案第 5 章）。
 *
 * <p>复用 {@link BlazingSunfishEntity} 的全部资产与 AI（模型 / 动画 / 俯冲 / 日冕吐息），只做三件事：</p>
 * <ol>
 *   <li>放大到 1.8 倍（渲染器 {@code SunfishKingRenderer} 负责），120 血 / 护甲 4；</li>
 *   <li><b>风暴庇护</b>：身在水星的太阳风暴里就每秒回 2 HP —— 把它引出风暴区才打得动；</li>
 *   <li><b>断光</b>：白天用反射镜对准它 → 打断风暴庇护 + 破防 8 秒；液氧冷却弹命中 → 冻僵 4 秒
 *       （等同破防，但不打断回血）。</li>
 * </ol>
 *
 * <p>它不是 {@code AbstractBossEntity}：没有护甲板、没有 Boss 血条、不进 DPS 窗口。
 * 破防对它只表示「护甲归零 + 受伤 ×1.5」。</p>
 *
 * <h2>WP-4.1 的三处修正</h2>
 * <ul>
 *   <li><b>不再吃沐浴阳光休战</b>：{@link #respectsSunbath()} 返回 false。原来玩家只要站在太阳底下
 *       它就永远不还手，「风暴庇护 + 玩家搬阳光」两条规则叠在一起能把这场战斗变成不可进行。</li>
 *   <li><b>破防期真的把护甲清零</b>：用临时 {@link AttributeModifier} 把 {@code ARMOR} 减到 0
 *       （原来只在 {@link #hurt} 里乘 1.5，护甲 4 依然在减伤，「破防」名不副实）。</li>
 *   <li><b>不再永久持存</b>：去掉 {@code setPersistenceRequired()}，改成「脱战
 *       {@value #DESPAWN_AFTER_IDLE_TICKS} tick（3 分钟）后自然消失」—— 否则一次风暴刷出来的鱼王
 *       会永远漂在某片空域里，下一次风暴永远刷不出新的。</li>
 * </ul>
 */
public class BlazingSunfishKingEntity extends BlazingSunfishEntity {

    /** 生命 120 / 护甲 4（设计案 5.1）。 */
    private static final double KING_HEALTH = 120.0D;
    private static final double KING_ARMOR = 4.0D;

    /** 风暴庇护：每秒回 2 HP。 */
    private static final int REGEN_INTERVAL = 20;
    private static final float REGEN_HEAL = 2.0F;

    /** 破防 / 断光时长：8 秒。 */
    public static final int EXPOSED_TICKS = 160;

    /** 冻僵时长：4 秒。 */
    public static final int FROZEN_TICKS = 80;

    /** 脱战多久（tick）允许自然消失：3 分钟。 */
    private static final int DESPAWN_AFTER_IDLE_TICKS = 20 * 180;

    /** 破防期护甲归零用的具名修饰符（临时修饰符，不写进存档）。 */
    private static final ResourceLocation EXPOSED_ARMOR_ID =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "sunfish_king_exposed_armor");

    private static final EntityDataAccessor<Integer> DATA_EXPOSED =
            SynchedEntityData.defineId(BlazingSunfishKingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_REGEN_BLOCKED =
            SynchedEntityData.defineId(BlazingSunfishKingEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Long> ATTACK_START =
            SynchedEntityData.defineId(BlazingSunfishKingEntity.class, EntityDataSerializers.LONG);

    @Override
    public void setAttackMode(com.suwako.northstarplanetaddon.mercury.entity.SunfishAttackMode mode) {
        if (mode != getAttackMode()) entityData.set(ATTACK_START, level().getGameTime());
        super.setAttackMode(mode);
    }

    public float attackAge(float partialTick) {
        return Math.max(0, level().getGameTime() - entityData.get(ATTACK_START) + partialTick + 1);
    }

    private int exposedTicks;
    private int regenBlockedTicks;
    /** 连续多少 tick 没有目标：到 {@link #DESPAWN_AFTER_IDLE_TICKS} 就消失。 */
    private int idleTicks;

    public BlazingSunfishKingEntity(EntityType<? extends BlazingSunfishKingEntity> type, Level level) {
        super(type, level);
        this.xpReward = 80;
        // 精英：比普通炽烈太阳鱼大一圈，属性在 createAttributes 里覆盖。
        // 刻意不调用 setPersistenceRequired()：风暴刷出来的鱼王必须能在脱战后消失（见类注释）。
    }

    /**
     * 精英战不吃「沐浴阳光」免战：白天躲太阳是它的回血手段，不是玩家的免疫手段。
     */
    @Override
    protected boolean respectsSunbath() {
        return false;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return BlazingSunfishEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, KING_HEALTH)
                .add(Attributes.ARMOR, KING_ARMOR)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.FLYING_SPEED, 0.35D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK_START, 0L);
        builder.define(DATA_EXPOSED, 0);
        builder.define(DATA_REGEN_BLOCKED, 0);
    }

    // ================================================================== tick
    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) {
            return;
        }
        if (this.exposedTicks > 0) {
            this.exposedTicks--;
        }
        if (this.regenBlockedTicks > 0) {
            this.regenBlockedTicks--;
        }
        this.entityData.set(DATA_EXPOSED, this.exposedTicks);
        this.entityData.set(DATA_REGEN_BLOCKED, this.regenBlockedTicks);
        this.syncExposedArmor();

        // 风暴庇护：只在「水星 + 风暴生效 + 未被断光」时每秒回 2 HP
        if (this.tickCount % REGEN_INTERVAL == 0 && this.getHealth() < this.getMaxHealth()
                && this.regenBlockedTicks <= 0 && this.isInSolarStorm()) {
            this.heal(REGEN_HEAL);
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.END_ROD,
                        this.getX(), this.getY() + 0.6D, this.getZ(), 6, 0.5D, 0.4D, 0.5D, 0.02D);
            }
        }
        // 破防期：身上冒橙色裂纹粒子
        if (this.exposedTicks > 0 && this.level() instanceof ServerLevel server && this.tickCount % 4 == 0) {
            server.sendParticles(ParticleTypes.CRIT,
                    this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                    6, this.getBbWidth() * 0.4D, this.getBbHeight() * 0.3D, this.getBbWidth() * 0.4D, 0.05D);
        }
        this.tickIdleDespawn();
    }

    /**
     * 破防期把护甲真的减到 0（WP-4.1）。
     *
     * <p>用 {@link AttributeModifier.Operation#ADD_VALUE} 的临时修饰符扣掉全部护甲，退出破防时移除。
     * 临时修饰符不写进存档，所以断线重连 / 存档重载后状态由 {@code exposedTicks} 重新推导，
     * 不会残留一个永久 −4 护甲的幽灵修饰符。</p>
     */
    private void syncExposedArmor() {
        AttributeInstance armor = this.getAttribute(Attributes.ARMOR);
        if (armor == null) {
            return;
        }
        boolean shouldZero = this.exposedTicks > 0;
        boolean hasModifier = armor.hasModifier(EXPOSED_ARMOR_ID);
        if (shouldZero && !hasModifier) {
            // 按当前基准值精确归零：写成常量 -4 在属性被外部（数据包 / 事件）改过时会变成负护甲，
            // 反而放大伤害。
            double reduction = Math.max(0.0D, Math.min(KING_ARMOR, armor.getBaseValue()));
            if (reduction <= 0.0D) {
                return;
            }
            armor.addTransientModifier(new AttributeModifier(
                    EXPOSED_ARMOR_ID, -reduction, AttributeModifier.Operation.ADD_VALUE));
        } else if (!shouldZero && hasModifier) {
            armor.removeModifier(EXPOSED_ARMOR_ID);
        }
    }

    /**
     * 脱战消失：连续 {@value #DESPAWN_AFTER_IDLE_TICKS} tick（3 分钟）没有目标就移除自己。
     *
     * <p>它不再是「永久持存」的生物：一次风暴最多刷一只，风暴结束后它要么被打死、要么漂到
     * 下一场风暴里挡住刷新名额 —— 所以给一条超时退场。</p>
     */
    private void tickIdleDespawn() {
        if (this.getTarget() != null) {
            this.idleTicks = 0;
            return;
        }
        if (++this.idleTicks < DESPAWN_AFTER_IDLE_TICKS) {
            return;
        }
        this.idleTicks = 0;
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD,
                    this.getX(), this.getY() + 0.6D, this.getZ(), 24, 0.8D, 0.5D, 0.8D, 0.06D);
        }
        this.discard();
    }

    private boolean isInSolarStorm() {
        if (!(this.level() instanceof ServerLevel server)) {
            return false;
        }
        if (!server.dimension().equals(SolarStormManager.MERCURY)) {
            return false;
        }
        return SolarStormManager.state(server.getServer()).isActive();
    }

    // ================================================================== 破防入口
    /** 反射镜断光：打断风暴庇护 + 破防 8 秒。 */
    public void breakByMirror() {
        this.exposedTicks = EXPOSED_TICKS;
        this.regenBlockedTicks = EXPOSED_TICKS;
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(), MNASounds.SUNFISH_KING_BREAK.get(),
                    SoundSource.HOSTILE, 1.4F, 1.3F);
            server.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                    SoundSource.HOSTILE, 1.0F, 0.8F);
            server.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY() + 0.8D, this.getZ(),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.8D, this.getZ(),
                    40, 0.5D, 0.5D, 0.5D, 0.3D);
        }
    }

    /** 液氧冷却弹命中：冻僵 4 秒（等同破防，但不打断回血）。 */
    public void freeze() {
        this.exposedTicks = Math.max(this.exposedTicks, FROZEN_TICKS);
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FROZEN_TICKS, 5, false, true));
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, 0.7F);
            server.sendParticles(ParticleTypes.SNOWFLAKE,
                    this.getX(), this.getY() + 0.7D, this.getZ(), 40, 0.6D, 0.5D, 0.6D, 0.05D);
        }
    }

    public boolean isExposed() {
        return getExposedTicks() > 0;
    }

    public int getExposedTicks() {
        return level().isClientSide ? entityData.get(DATA_EXPOSED) : exposedTicks;
    }

    public boolean isRegenBlocked() {
        return (level().isClientSide ? entityData.get(DATA_REGEN_BLOCKED) : regenBlockedTicks) > 0;
    }

    // ================================================================== 伤害
    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 处决类伤害（/kill → genericKill）原样放行：×1.5 会把 Float.MAX_VALUE 乘成 Infinity
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        // 破防：护甲已由 syncExposedArmor() 用临时修饰符减到 0，这里只补「受伤 ×1.5」
        if (this.exposedTicks > 0) {
            amount *= 1.5F;
        }
        return super.hurt(source, amount);
    }

    // ================================================================== 存档
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MercuryExposedTicks", this.exposedTicks);
        tag.putInt("MercuryRegenBlocked", this.regenBlockedTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.exposedTicks = tag.getInt("MercuryExposedTicks");
        this.regenBlockedTicks = tag.getInt("MercuryRegenBlocked");
    }

    @Override
    public boolean fireImmune() {
        return true;
    }
}
