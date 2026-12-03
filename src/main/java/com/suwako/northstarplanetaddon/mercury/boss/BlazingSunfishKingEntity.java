package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.entity.BlazingSunfishEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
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
 * 破防对它只表示「护甲归零 + 受伤 ×1.5」，在 {@link #hurt} 里直接算。</p>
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

    private static final EntityDataAccessor<Integer> DATA_EXPOSED =
            SynchedEntityData.defineId(BlazingSunfishKingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_REGEN_BLOCKED =
            SynchedEntityData.defineId(BlazingSunfishKingEntity.class, EntityDataSerializers.INT);

    private int exposedTicks;
    private int regenBlockedTicks;

    public BlazingSunfishKingEntity(EntityType<? extends BlazingSunfishKingEntity> type, Level level) {
        super(type, level);
        this.xpReward = 80;
        // 精英：比普通炽烈太阳鱼大一圈，属性在 createAttributes 里覆盖
        this.setPersistenceRequired();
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
        return this.exposedTicks > 0;
    }

    public int getExposedTicks() {
        return this.exposedTicks;
    }

    public boolean isRegenBlocked() {
        return this.regenBlockedTicks > 0;
    }

    // ================================================================== 伤害
    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 处决类伤害（/kill → genericKill）原样放行：×1.5 会把 Float.MAX_VALUE 乘成 Infinity
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        // 破防：受伤 ×1.5（护甲由属性承载，破防期由这里补足「护甲归零」的体感）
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
