package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.network.OrbitalOreHighlightPayload;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.PacketDistributor;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 通用轨道支援载荷空投实体（规格书 §1.4 之后的扩展载荷，美术参考
 * {@code docs/ORBITAL-PAYLOAD-ART-PROMPTS.md} §2~§6）。
 *
 * <p>一套下落/落成状态机服务 5 种载荷，按 {@link Kind} 区分外形与生效逻辑：</p>
 * <ul>
 *   <li>{@link Kind#CLUSTER_MISSILE}：半空落地后六连子母弹爆裂，范围清场（零方块破坏）；</li>
 *   <li>{@link Kind#SHELTER_POD}：落地展开临时庇护体系，周期治疗并清除负面效果；</li>
 *   <li>{@link Kind#SUPPLY_POD}：落地开启货舱，抛出跨星补给物资；</li>
 *   <li>{@link Kind#WEATHER_ROD}：高空悬停，驱散雷雨 / 沙尘使区域放晴；</li>
 *   <li>{@link Kind#SCANNER_POD}：落地发出声呐脉冲，给周围敌对目标挂发光标记。</li>
 * </ul>
 */
public class OrbitalPayloadDropEntity extends Entity implements GeoEntity {

    /** 5 种支援载荷：资源基名与下落方式；全部数值从 {@code IndustryConfig.orbital.*} 读取。 */
    public enum Kind {
        CLUSTER_MISSILE("orbital_cluster_missile", true),
        SHELTER_POD("orbital_shelter_pod", true),
        SUPPLY_POD("orbital_supply_pod", true),
        WEATHER_ROD("orbital_weather_rod", false),
        SCANNER_POD("orbital_scanner_pod", true);

        public final String id;
        /** {@code true} = 从空中砸落；{@code false} = 直接在高空悬停（气象干预弹）。 */
        public final boolean falls;

        Kind(String id, boolean falls) {
            this.id = id;
            this.falls = falls;
        }

        public ResourceLocation payloadId() {
            return IndustryModule.id(this.id);
        }

        /** 定位信标呼叫冷却（tick，来自配置）。 */
        public int cooldownTicks() {
            return switch (this) {
                case CLUSTER_MISSILE -> IndustryConfig.orbitalClusterCooldownTicks();
                case SHELTER_POD -> IndustryConfig.orbitalShelterCooldownTicks();
                case SUPPLY_POD -> IndustryConfig.orbitalSupplyCooldownTicks();
                case WEATHER_ROD -> IndustryConfig.orbitalWeatherCooldownTicks();
                case SCANNER_POD -> IndustryConfig.orbitalScannerCooldownTicks();
            };
        }

        /** 空投下落视觉起点高度（格，来自配置）。 */
        public double dropHeight() {
            return switch (this) {
                case CLUSTER_MISSILE -> IndustryConfig.orbitalClusterDropHeight();
                case SHELTER_POD -> IndustryConfig.orbitalShelterDropHeight();
                case SUPPLY_POD -> IndustryConfig.orbitalSupplyDropHeight();
                case WEATHER_ROD -> 0.0D;
                case SCANNER_POD -> IndustryConfig.orbitalScannerDropHeight();
            };
        }

        /** 空投下落耗时（tick，来自配置）。 */
        public int fallTicks() {
            return switch (this) {
                case CLUSTER_MISSILE -> IndustryConfig.orbitalClusterFallTicks();
                case SHELTER_POD -> IndustryConfig.orbitalShelterFallTicks();
                case SUPPLY_POD -> IndustryConfig.orbitalSupplyFallTicks();
                case WEATHER_ROD -> 0;
                case SCANNER_POD -> IndustryConfig.orbitalScannerFallTicks();
            };
        }

        /** 落成后存活时长（tick，来自配置）；集束弹保证覆盖全部子母弹爆裂。 */
        public int lifeTicks() {
            return switch (this) {
                case CLUSTER_MISSILE -> Math.max(IndustryConfig.orbitalClusterLifeTicks(),
                        IndustryConfig.orbitalClusterFirstBurstTicks()
                                + Math.max(0, IndustryConfig.orbitalClusterBurstCount() - 1)
                                * Math.max(1, IndustryConfig.orbitalClusterBurstIntervalTicks()) + 2);
                case SHELTER_POD -> IndustryConfig.orbitalShelterLifeTicks();
                case SUPPLY_POD -> IndustryConfig.orbitalSupplyLifeTicks();
                case WEATHER_ROD -> IndustryConfig.orbitalWeatherLifeTicks();
                case SCANNER_POD -> IndustryConfig.orbitalScannerLifeTicks();
            };
        }

        @Nullable
        public static Kind byPayloadId(ResourceLocation payloadId) {
            if (payloadId == null) {
                return null;
            }
            for (Kind kind : values()) {
                if (kind.payloadId().equals(payloadId)) {
                    return kind;
                }
            }
            return null;
        }

        public static Kind of(EntityType<?> type) {
            if (type == ModEntities.ORBITAL_CLUSTER_MISSILE.get()) {
                return CLUSTER_MISSILE;
            }
            if (type == ModEntities.ORBITAL_SHELTER_POD.get()) {
                return SHELTER_POD;
            }
            if (type == ModEntities.ORBITAL_SUPPLY_POD.get()) {
                return SUPPLY_POD;
            }
            if (type == ModEntities.ORBITAL_WEATHER_ROD.get()) {
                return WEATHER_ROD;
            }
            if (type == ModEntities.ORBITAL_SCANNER_POD.get()) {
                return SCANNER_POD;
            }
            return CLUSTER_MISSILE;
        }
    }

    /** 下落中：渲染器把它抬在 {@code dropHeight} 之上并逐 tick 加速砸落。 */
    public static final int STATE_FALLING = 0;
    /** 落成后生效中。 */
    public static final int STATE_DEPLOYED = 1;

    private static final ResourceLocation ANIMATION_RESOURCE =
            IndustryModule.id("animations/entity/orbital_payloads.animation.json");
    private static final RawAnimation ANIM_FALLING = RawAnimation.begin().thenLoop("falling");
    private static final RawAnimation ANIM_DEPLOYED = RawAnimation.begin().thenLoop("deployed");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(OrbitalPayloadDropEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(OrbitalPayloadDropEntity.class, EntityDataSerializers.INT);
    /** 下落时长与下落高度同步给客户端渲染器（服务端配置在远端客户端读不到）。 */
    private static final EntityDataAccessor<Integer> DATA_FALL_TICKS =
            SynchedEntityData.defineId(OrbitalPayloadDropEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_DROP_HEIGHT =
            SynchedEntityData.defineId(OrbitalPayloadDropEntity.class, EntityDataSerializers.FLOAT);
    /** 庇护场半径同步给客户端（渲染器画防护罩用；远端客户端读不到服务端配置）。 */
    private static final EntityDataAccessor<Float> DATA_SHELTER_RADIUS =
            SynchedEntityData.defineId(OrbitalPayloadDropEntity.class, EntityDataSerializers.FLOAT);

    private static final String TAG_STATE = "DropState";
    private static final String TAG_STATE_TICKS = "DropStateTicks";
    private static final String TAG_OWNER = "OwnerUUID";

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private Kind kind = Kind.CLUSTER_MISSILE;
    @Nullable
    private UUID ownerUuid;
    private boolean lootDropped;
    /** 最近一次声呐勘探结果（遗迹 + 矿脉）；供播报与测试读取。 */
    private OrbitalScannerSurvey.Result lastSurvey = OrbitalScannerSurvey.Result.EMPTY;

    public OrbitalPayloadDropEntity(EntityType<? extends OrbitalPayloadDropEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.kind = Kind.of(type);
    }

    /** 供 Ponder 演示场景直接进入部署展开态（含庇护穹顶半径可视化）。 */
    public void configureForPonder(float shelterRadius) {
        this.entityData.set(DATA_STATE, STATE_DEPLOYED);
        this.entityData.set(DATA_STATE_TICKS, 20);
        this.entityData.set(DATA_SHELTER_RADIUS, shelterRadius);
    }

    /** 在轨道定位信标解析出的落点生成支援载荷实体。 */
    public static OrbitalPayloadDropEntity create(ServerLevel level, Kind kind, Vec3 target, @Nullable UUID ownerUuid) {
        EntityType<? extends OrbitalPayloadDropEntity> type = switch (kind) {
            case CLUSTER_MISSILE -> ModEntities.ORBITAL_CLUSTER_MISSILE.get();
            case SHELTER_POD -> ModEntities.ORBITAL_SHELTER_POD.get();
            case SUPPLY_POD -> ModEntities.ORBITAL_SUPPLY_POD.get();
            case WEATHER_ROD -> ModEntities.ORBITAL_WEATHER_ROD.get();
            case SCANNER_POD -> ModEntities.ORBITAL_SCANNER_POD.get();
        };
        OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(type, level);
        double y = kind.falls ? target.y : target.y + IndustryConfig.orbitalWeatherHoverHeight();
        // 固定朝向：大气层广播里的横滚角让每一发看起来都不太一样。
        float yaw = level.getRandom().nextFloat() * 360.0F;
        entity.setPos(target.x, y, target.z);
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.ownerUuid = ownerUuid;
        entity.entityData.set(DATA_FALL_TICKS, kind.fallTicks());
        entity.entityData.set(DATA_DROP_HEIGHT, (float) kind.dropHeight());
        entity.entityData.set(DATA_SHELTER_RADIUS, (float) IndustryConfig.orbitalShelterRadius());
        entity.setState(kind.falls ? STATE_FALLING : STATE_DEPLOYED, 0);
        return entity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, STATE_FALLING);
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_FALL_TICKS, 0);
        builder.define(DATA_DROP_HEIGHT, 0.0F);
        builder.define(DATA_SHELTER_RADIUS, 0.0F);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        if (this.level().isClientSide || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        int state = this.getDropState();
        int ticks = this.getStateTicks();
        if (state == STATE_FALLING) {
            int next = ticks + 1;
            int fallTicks = Math.max(1, this.getFallTicks());
            emitFallTrail(serverLevel, ticks, fallTicks);
            if (next >= fallTicks) {
                this.setState(STATE_DEPLOYED, 0);
                this.onLanded(serverLevel);
            } else {
                this.entityData.set(DATA_STATE_TICKS, next);
            }
            return;
        }

        int next = ticks + 1;
        if (next >= this.kind.lifeTicks()) {
            this.finishAndDiscard(serverLevel);
            return;
        }
        this.entityData.set(DATA_STATE_TICKS, next);
        this.tickDeployed(serverLevel, next);
    }

    /** 下落途中的拖尾特效：按渲染器的视觉高度抛出火花、辉光与烟。 */
    private void emitFallTrail(ServerLevel serverLevel, int ticks, int fallTicks) {
        double progress = Mth.clamp(ticks / (double) fallTicks, 0.0D, 1.0D);
        double visualY = this.getY() + this.getDropHeight() * (1.0D - progress * progress);
        switch (this.kind) {
            case CLUSTER_MISSILE -> {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(0xFFF4D2, 0xFF6A1E, 0.26F, 0.04F, 14, 0.03F),
                        this.getX(), visualY + 1.2D, this.getZ(), 3, 0.35D, 0.35D, 0.35D, 0.02D);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.LARGE_SMOKE,
                        this.getX(), visualY + 1.6D, this.getZ(), 2, 0.2D, 0.2D, 0.2D, 0.01D);
            }
            case SHELTER_POD -> VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glow(0x5CE6E0, 0x3BA6E8, 0.2F, 0.03F, 12, 0.02F),
                    this.getX(), visualY + 1.2D, this.getZ(), 3, 0.3D, 0.3D, 0.3D, 0.02D);
            case SUPPLY_POD -> {
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.END_ROD,
                        this.getX(), visualY + 1.4D, this.getZ(), 2, 0.2D, 0.2D, 0.2D, 0.01D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(0xFFE59E, 0xB68B3C, 0.18F, 0.03F, 12, 0.02F),
                        this.getX(), visualY + 1.2D, this.getZ(), 2, 0.25D, 0.25D, 0.25D, 0.02D);
            }
            case SCANNER_POD -> VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.spark(0xFFF0A8, 0xFFC13B, 0.2F, 0.03F, 12, 0.02F),
                    this.getX(), visualY + 1.2D, this.getZ(), 3, 0.25D, 0.25D, 0.25D, 0.02D);
            case WEATHER_ROD -> {
                // 不落地，无下落拖尾
            }
        }
    }

    // ------------------------------------------------------------------ 落成逻辑

    private void onLanded(ServerLevel serverLevel) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        switch (this.kind) {
            case CLUSTER_MISSILE -> {
                double radius = IndustryConfig.orbitalClusterRadius();
                float waveRadius = (float) Math.max(2.5D, radius * 1.75D);
                float plumeHeight = (float) Math.max(8.0D, radius * 2.2D);
                VfxNetwork.thermobaricBlast(serverLevel, x, y + 0.15D, z,
                        waveRadius, plumeHeight, 34, 0xFF5A16, 0xC8E03B, 0.85F, 42.0F);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.EXPLOSION_EMITTER,
                        x, y + 0.8D, z, 2, 0.6D, 0.3D, 0.6D, 0.0D);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.FLAME,
                        x, y + 0.6D, z, 48, waveRadius * 0.38D, 1.2D, waveRadius * 0.38D, 0.08D);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        x, y + 1.8D, z, 26, waveRadius * 0.32D, 1.8D, waveRadius * 0.32D, 0.04D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(0xFFF7DC, 0xFF5A16, 0.36F, 0.05F, 28, 0.04F),
                        x, y + 1.0D, z, 42, waveRadius * 0.42D, 1.2D, waveRadius * 0.42D, 0.16D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.glow(0xC8E03B, 0xFF6A1E, 0.30F, 0.05F, 22, 0.03F),
                        x, y + 1.5D, z, 24, waveRadius * 0.35D, 1.0D, waveRadius * 0.35D, 0.10D);
                serverLevel.playSound(null, x, y, z,
                        SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.2F, 0.50F);
            }
            case SHELTER_POD -> {
                double radius = IndustryConfig.orbitalShelterRadius();
                this.entityData.set(DATA_SHELTER_RADIUS, (float) radius);
                OrbitalShelterField.register(this.getUUID(), serverLevel, this.position(), radius,
                        this.kind.lifeTicks());
                this.cleanseShelterPlayers(serverLevel, radius);
                VfxNetwork.shockwave(serverLevel, x, y + 0.15D, z,
                        1.0F, (float) radius, 1.2F, 18, 0x5CE6E0, 0x3BA6E8, 0.4F, 28.0F);
                VfxNetwork.shieldRipple(serverLevel, x, y + 1.0D, z,
                        (float) radius, 40, 0x5CE6E0, 0x3BA6E8);
                serverLevel.playSound(null, x, y, z,
                        SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.2F, 1.4F);
            }
            case SUPPLY_POD -> {
                serverLevel.playSound(null, x, y, z,
                        SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.4F, 0.85F);
                VfxNetwork.shockwave(serverLevel, x, y + 0.15D, z,
                        1.0F, 5.0F, 1.0F, 14, 0xB68B3C, 0x52E06A, 0.3F, 22.0F);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.CLOUD,
                        x, y + 0.6D, z, 16, 1.6D, 0.4D, 1.6D, 0.04D);
                VfxNetwork.targetBeacon(serverLevel, x, y + 0.01D, z,
                        2.0F, 14.0F, 60, 0xB68B3C, 0x52E06A);
                this.dropLoot(serverLevel);
            }
            case SCANNER_POD -> {
                serverLevel.playSound(null, x, y, z,
                        SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.4F, 1.2F);
                VfxNetwork.shockwave(serverLevel, x, y + 0.2D, z,
                        1.0F, 12.0F, 1.0F, 20, 0xFFC13B, 0xFFF0A8, 0.3F, 30.0F);
                VfxNetwork.forceParticles(serverLevel, ParticleTypes.END_ROD,
                        x, y + 0.5D, z, 14, 0.6D, 1.2D, 0.6D, 0.03D);
            }
            case WEATHER_ROD -> {
                serverLevel.playSound(null, x, y, z,
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.4F, 1.4F);
            }
        }
    }

    private void tickDeployed(ServerLevel serverLevel, int ticks) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        switch (this.kind) {
            case CLUSTER_MISSILE -> {
                // 落点周围多连子母弹爆裂（除玩家外所有存活生物均受伤害，零方块破坏）
                int burstCount = IndustryConfig.orbitalClusterBurstCount();
                int firstBurst = IndustryConfig.orbitalClusterFirstBurstTicks();
                int interval = Math.max(1, IndustryConfig.orbitalClusterBurstIntervalTicks());
                int lastBurst = firstBurst + (burstCount - 1) * interval;
                if (ticks >= firstBurst && ticks <= lastBurst && (ticks - firstBurst) % interval == 0) {
                    double hitRadius = IndustryConfig.orbitalClusterRadius();
                    double damage = IndustryConfig.orbitalClusterDamage();
                    double scatterMin = Math.max(0.0D, IndustryConfig.orbitalClusterScatterMin());
                    double scatterMax = Math.max(scatterMin, IndustryConfig.orbitalClusterScatterMax());
                    double angle = this.random.nextDouble() * Math.PI * 2.0D;
                    double dist = scatterMin + this.random.nextDouble() * Math.max(0.0D, scatterMax - scatterMin);
                    double bx = x + Math.cos(angle) * dist;
                    double bz = z + Math.sin(angle) * dist;
                    VfxNetwork.clusterSubmunition(serverLevel, x, z, bx, y + 0.15D, bz,
                            (float) Math.max(1.4D, hitRadius * 1.15D), 22,
                            0xFF5A16, 0xC8E03B, 0.48F, (float) Math.max(16.0D, hitRadius * 5.5D));
                    VfxNetwork.forceParticles(serverLevel, ParticleTypes.EXPLOSION,
                            bx, y + 0.7D, bz, 2, 0.35D, 0.25D, 0.35D, 0.0D);
                    VfxNetwork.forceParticles(serverLevel, ParticleTypes.FLAME,
                            bx, y + 0.5D, bz, 24, hitRadius * 0.34D, 0.7D, hitRadius * 0.34D, 0.07D);
                    VfxNetwork.forceParticles(serverLevel, ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            bx, y + 1.0D, bz, 10, hitRadius * 0.28D, 0.8D, hitRadius * 0.28D, 0.03D);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.spark(0xFFF7DC, 0xFF5A16, 0.34F, 0.04F, 20, 0.03F),
                            bx, y + 1.1D, bz, 26, 1.8D, 1.0D, 1.8D, 0.18D);
                    serverLevel.playSound(null, bx, y, bz,
                            SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.05F, 1.05F);
                    AABB box = new AABB(bx - hitRadius, y - 2.0D, bz - hitRadius,
                            bx + hitRadius, y + 4.5D, bz + hitRadius);
                    DamageSource source = serverLevel.damageSources().explosion(this,
                            this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null);
                    if (damage > 0.0D) {
                        for (LivingEntity target : serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                                t -> t.isAlive() && !(t instanceof Player)
                                        && Math.hypot(t.getX() - bx, t.getZ() - bz) <= hitRadius)) {
                            target.hurt(source, (float) damage);
                        }
                    }
                }
            }
            case SHELTER_POD -> {
                double radius = IndustryConfig.orbitalShelterRadius();
                double radiusSqr = radius * radius;
                this.entityData.set(DATA_SHELTER_RADIUS, (float) radius);
                // 登记庇护场：酸雨 / 沙尘暴 / 太阳风暴 / 缺氧窒息保护都查这里
                OrbitalShelterField.register(this.getUUID(), serverLevel, this.position(), radius,
                        this.kind.lifeTicks() - ticks);
                // 逐 tick 实时驱除穹顶内玩家的负面状态（含原版/模组 HARMFUL 效果、金星腐蚀持久累积、着火与冻伤），
                // 避免等待治疗间隔或被金星腐蚀每秒重挂导致驱散看起来不生效。
                this.cleanseShelterPlayers(serverLevel, radius);
                int healInterval = IndustryConfig.orbitalShelterHealIntervalTicks();
                if (ticks % healInterval == 0) {
                    float healAmount = (float) IndustryConfig.orbitalShelterHealAmount();
                    AABB healBox = new AABB(this.position(), this.position()).inflate(radius);
                    for (Player player : serverLevel.getEntitiesOfClass(Player.class, healBox,
                            p -> p.isAlive() && !p.isSpectator()
                                    && p.position().distanceToSqr(this.position()) <= radiusSqr)) {
                        if (healAmount > 0.0F && player.getHealth() < player.getMaxHealth()) {
                            player.heal(healAmount);
                            VfxNetwork.forceParticles(serverLevel, ParticleTypes.HEART,
                                    player.getX(), player.getY() + 1.4D, player.getZ(), 1,
                                    0.3D, 0.3D, 0.3D, 0.01D);
                        }
                    }
                }
                if (ticks % 40 == 0) {
                    VfxNetwork.shockwave(serverLevel, x, y + 0.2D, z,
                            1.0F, (float) radius, 0.8F, 14, 0x5CE6E0, 0x3BA6E8, 0.0F, 0.0F);
                    VfxNetwork.shieldRipple(serverLevel, x, y + 1.0D, z,
                            (float) radius, 30, 0x5CE6E0, 0x3BA6E8);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.glow(0x5CE6E0, 0x3BA6E8, 0.24F, 0.04F, 12, 0.02F),
                            x, y + 1.2D, z, 8, 2.4D, 1.2D, 2.4D, 0.02D);
                }
            }
            case SUPPLY_POD -> {
                if (ticks % 30 == 0) {
                    VfxNetwork.forceParticles(serverLevel, ParticleTypes.END_ROD,
                            x, y + 2.0D, z, 2, 0.4D, 0.3D, 0.4D, 0.01D);
                }
            }
            case WEATHER_ROD -> {
                if (ticks == 1) {
                    VfxNetwork.cloudBurst(serverLevel, x, y, z,
                            12.0F, 16.0F, 30, 0x8FE8FF, 0xE0F9FF, 0.0F, 0.0F);
                }
                if (ticks % 20 == 0) {
                    List<OrbitalWeatherIntervention.ClearedWeather> cleared =
                            OrbitalWeatherIntervention.clear(serverLevel);
                    if (!cleared.isEmpty()) {
                        double notify = IndustryConfig.orbitalWeatherNotifyRadius();
                        VfxNetwork.cloudBurst(serverLevel, x, y - 4.0D, z,
                                16.0F, 18.0F, 34, 0x8FE8FF, 0xE0F9FF, 0.0F, 0.0F);
                        for (ServerPlayer player : serverLevel.getPlayers(p -> p.distanceToSqr(this) <= notify * notify)) {
                            for (OrbitalWeatherIntervention.ClearedWeather weather : cleared) {
                                player.displayClientMessage(
                                        Component.translatable(weather.messageKey)
                                                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                            }
                        }
                    }
                }
                if (ticks % 40 == 0) {
                    VfxNetwork.shockwave(serverLevel, x, y - 6.0D, z,
                            2.0F, 22.0F, 1.0F, 18, 0x8FE8FF, 0xE0F9FF, 0.0F, 0.0F);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.glow(0x8FE8FF, 0xE0F9FF, 0.26F, 0.04F, 12, -0.01F),
                            x, y, z, 12, 4.0D, 0.6D, 4.0D, 0.02D);
                }
            }
            case SCANNER_POD -> {
                if (ticks % IndustryConfig.orbitalScannerPingIntervalTicks() == 0) {
                    double horizontal = IndustryConfig.orbitalScannerHorizontalRadius();
                    double vertical = IndustryConfig.orbitalScannerVerticalRange();
                    int glowTicks = IndustryConfig.orbitalScannerGlowTicks();
                    double notify = IndustryConfig.orbitalScannerNotifyRadius();
                    VfxNetwork.shockwave(serverLevel, x, y + 0.2D, z,
                            1.0F, (float) Math.max(4.0D, horizontal * 0.45D), 0.8F, 16,
                            0xFFC13B, 0xFFF0A8, 0.0F, 0.0F);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.glow(0xFFC13B, 0xFFF0A8, 0.22F, 0.03F, 12, 0.01F),
                            x, y + 0.5D, z, 10, horizontal * 0.25D, 0.3D, horizontal * 0.25D, 0.02D);
                    AABB box = new AABB(x - horizontal, y - vertical, z - horizontal,
                            x + horizontal, y + vertical, z + horizontal);
                    for (LivingEntity target : serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                            t -> t.isAlive() && t instanceof Enemy && !(t instanceof Player)
                                    && Math.hypot(t.getX() - x, t.getZ() - z) <= horizontal)) {
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, glowTicks, 0, false, false));
                    }
                    for (ServerPlayer player : serverLevel.getPlayers(p -> p.distanceToSqr(this) <= notify * notify)) {
                        player.displayClientMessage(
                                Component.translatable("message.northstar_planet_addon.orbital_scanner_ping",
                                                Math.round(x), Math.round(y), Math.round(z))
                                        .withStyle(net.minecraft.ChatFormatting.GOLD), true);
                    }
                }
                int surveyInterval = IndustryConfig.orbitalScannerSurveyIntervalTicks();
                if (ticks == 1 || ticks % surveyInterval == 0) {
                    this.runScannerSurvey(serverLevel);
                }
            }
        }
    }

    /** 驱除庇护穹顶范围内玩家的全部负面效果（药水减益 + 金星腐蚀持久化计数 + 着火 + 冻伤）。 */
    private void cleanseShelterPlayers(ServerLevel serverLevel, double radius) {
        double radiusSqr = radius * radius;
        AABB box = new AABB(this.position(), this.position()).inflate(radius);
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, box,
                p -> p.isAlive() && !p.isSpectator()
                        && p.position().distanceToSqr(this.position()) <= radiusSqr)) {
            List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> toRemove = new ArrayList<>();
            for (MobEffectInstance effect : player.getActiveEffects()) {
                if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    toRemove.add(effect.getEffect());
                }
            }
            for (var effectHolder : toRemove) {
                player.removeEffect(effectHolder);
            }
            CompoundTag data = player.getPersistentData();
            if (data.getInt(com.suwako.northstarplanetaddon.venus.event.PlayerEvents.CORROSION_KEY) > 0) {
                data.putInt(com.suwako.northstarplanetaddon.venus.event.PlayerEvents.CORROSION_KEY, 0);
                data.putFloat("northstar_planet_addon:corrosion_accum", 0.0F);
            }
            if (player.isOnFire()) {
                player.clearFire();
            }
            if (player.getTicksFrozen() > 0) {
                player.setTicksFrozen(0);
            }
        }
    }

    /**
     * 遗迹 + 矿脉勘探：结果写入 {@link #lastSurvey}，在遗迹处画一道信标光柱，
     * 并把探测到的全部矿石方块坐标发往附近客户端做 3D 穿墙透视高亮（不再向聊天栏输出矿脉坐标）。
     */
    private void runScannerSurvey(ServerLevel serverLevel) {
        this.lastSurvey = OrbitalScannerSurvey.survey(serverLevel, this.position());
        for (OrbitalScannerSurvey.RuinSpot ruin : this.lastSurvey.ruins()) {
            VfxNetwork.targetBeacon(serverLevel,
                    ruin.pos().getX() + 0.5D, ruin.pos().getY(), ruin.pos().getZ() + 0.5D,
                    2.5F, 16.0F, 60, 0xFFC13B, 0xFFF0A8);
        }

        List<BlockPos> orePositions = new ArrayList<>();
        List<Integer> oreColors = new ArrayList<>();
        for (OrbitalScannerSurvey.OreVein vein : this.lastSurvey.veins()) {
            int color = OrbitalScannerSurvey.highlightColorFor(vein.block());
            for (BlockPos orePos : vein.blocks()) {
                orePositions.add(orePos);
                oreColors.add(color);
            }
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.spark(0xFFF0A8, color, 0.24F, 0.04F, 14, 0.02F),
                    vein.pos().getX() + 0.5D, vein.pos().getY() + 0.5D, vein.pos().getZ() + 0.5D,
                    6, 0.5D, 0.5D, 0.5D, 0.03D);
        }

        int highlightTicks = IndustryConfig.orbitalScannerSurveyIntervalTicks() + 40;
        OrbitalOreHighlightPayload highlightPayload = orePositions.isEmpty()
                ? null
                : new OrbitalOreHighlightPayload(orePositions, oreColors, highlightTicks);

        double notify = IndustryConfig.orbitalScannerNotifyRadius();
        for (ServerPlayer player : serverLevel.getPlayers(p -> p.distanceToSqr(this) <= notify * notify)) {
            if (highlightPayload != null) {
                PacketDistributor.sendToPlayer(player, highlightPayload);
                player.displayClientMessage(
                        Component.translatable("message.northstar_planet_addon.orbital_scanner_veins_highlighted",
                                        this.lastSurvey.veins().size(), orePositions.size())
                                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
            }
            for (OrbitalScannerSurvey.RuinSpot ruin : this.lastSurvey.ruins()) {
                player.displayClientMessage(
                        Component.translatable("message.northstar_planet_addon.orbital_scanner_ruin",
                                        OrbitalScannerSurvey.structureName(ruin.structureId()),
                                        Math.round(ruin.distance()),
                                        ruin.pos().getX(), ruin.pos().getY(), ruin.pos().getZ())
                                .withStyle(net.minecraft.ChatFormatting.GOLD), false);
            }
            if (this.lastSurvey.isEmpty()) {
                player.displayClientMessage(
                        Component.translatable("message.northstar_planet_addon.orbital_scanner_none")
                                .withStyle(net.minecraft.ChatFormatting.GRAY), true);
            }
        }
    }

    private void dropLoot(ServerLevel serverLevel) {
        if (this.lootDropped) {
            return;
        }
        this.lootDropped = true;
        List<ItemStack> drops = new ArrayList<>();
        // 补给舱只投送维持生存与修复的材料：氧气补充、食物补充、修复耐久材料（不再投送合金）
        addDrop(drops, com.suwako.northstarplanetaddon.common.ModRefs.item("northstar:oxygen_bucket"),
                IndustryConfig.orbitalSupplyOxygenTanks());
        addDrop(drops, com.suwako.northstarplanetaddon.common.ModRefs.item("northstar:martian_strawberry"),
                IndustryConfig.orbitalSupplyMartianStrawberries());
        addDrop(drops, com.suwako.northstarplanetaddon.venus.registry.ModItems.ACID_VEGETABLE.get(),
                IndustryConfig.orbitalSupplyAcidVegetables());
        addDrop(drops, com.suwako.northstarplanetaddon.venus.registry.ModItems.CLOUD_ALGAE_JELLY.get(),
                IndustryConfig.orbitalSupplyCloudAlgaeJellies());
        addDrop(drops, net.minecraft.world.item.Items.IRON_INGOT, IndustryConfig.orbitalSupplyIronIngots());
        addDrop(drops, com.suwako.northstarplanetaddon.common.ModRefs.item("northstar:titanium_ingot"),
                IndustryConfig.orbitalSupplyTitaniumIngots());
        double scatter = IndustryConfig.orbitalSupplyScatterRadius();
        int index = 0;
        for (ItemStack stack : drops) {
            double angle = (index++ * Math.PI * 2.0D) / drops.size();
            ItemEntity item = new ItemEntity(serverLevel,
                    this.getX() + Math.cos(angle) * scatter,
                    this.getY() + 1.4D,
                    this.getZ() + Math.sin(angle) * scatter,
                    stack);
            item.setDeltaMovement(Math.cos(angle) * 0.12D, 0.22D, Math.sin(angle) * 0.12D);
            serverLevel.addFreshEntity(item);
        }
    }

    /** 按配置数量加入一种补给掉落（物品缺失 / 数量为 0 时跳过）。 */
    private static void addDrop(List<ItemStack> drops, net.minecraft.world.item.Item item, int count) {
        if (item == null || item == net.minecraft.world.item.Items.AIR || count <= 0) {
            return;
        }
        drops.add(new ItemStack(item, count));
    }

    private void finishAndDiscard(ServerLevel serverLevel) {
        OrbitalShelterField.unregister(this.getUUID());
        VfxNetwork.forceParticles(serverLevel, ParticleTypes.SMOKE,
                this.getX(), this.getY() + 1.0D, this.getZ(), 14, 0.6D, 0.8D, 0.6D, 0.03D);
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.WOOD_FALL, SoundSource.BLOCKS, 0.8F, 1.2F);
        this.discard();
    }

    // ------------------------------------------------------------------ 物理 / 免疫契约

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void remove(RemovalReason reason) {
        OrbitalShelterField.unregister(this.getUUID());
        super.remove(reason);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.discard();
            return true;
        }
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        if (this.kind == Kind.SHELTER_POD) {
            // 庇护罩半径可达数十格：视锥剔除盒必须按护罩半径外扩，否则抬头/远景会被提前剔除
            double radius = Math.max(3.5D, this.getShelterRadius() + 1.0D);
            return this.getBoundingBox().inflate(radius, Math.max(4.0D, radius), radius);
        }
        return this.getBoundingBox().inflate(3.5D, 4.0D, 3.5D);
    }

    // ------------------------------------------------------------------ 状态访问

    public Kind getKind() {
        return this.kind;
    }

    public int getDropState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    /** 最近一次声呐勘探结果（遗迹 + 矿脉）；未勘探过时为 {@link OrbitalScannerSurvey.Result#EMPTY}。 */
    public OrbitalScannerSurvey.Result getLastSurvey() {
        return this.lastSurvey;
    }

    /** 下落时长（tick，由服务端配置同步而来）。 */
    public int getFallTicks() {
        return this.entityData.get(DATA_FALL_TICKS);
    }

    /** 下落视觉起点高度（格，由服务端配置同步而来）。 */
    public float getDropHeight() {
        return this.entityData.get(DATA_DROP_HEIGHT);
    }

    /** 庇护场半径（格，由服务端配置同步而来；渲染器画防护罩用）。 */
    public float getShelterRadius() {
        return this.entityData.get(DATA_SHELTER_RADIUS);
    }

    public boolean isDeployed() {
        return this.getDropState() == STATE_DEPLOYED;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public void setOwnerUuid(@Nullable UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    private void setState(int state, int ticks) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, ticks);
    }

    // ------------------------------------------------------------------ GeckoLib 资源

    public ResourceLocation geoResource() {
        return IndustryModule.id("geo/entity/" + this.kind.id + ".geo.json");
    }

    public ResourceLocation textureResource() {
        return IndustryModule.id("textures/entity/" + this.kind.id + ".png");
    }

    public ResourceLocation kindAnimationResource() {
        return IndustryModule.id("animations/entity/" + this.kind.id + ".animation.json");
    }

    public static ResourceLocation animationResource() {
        return ANIMATION_RESOURCE;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<OrbitalPayloadDropEntity> state) {
        if (this.getDropState() == STATE_FALLING) {
            state.getController().setAnimation(ANIM_FALLING);
        } else {
            state.getController().setAnimation(ANIM_DEPLOYED);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animCache;
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int state = tag.getInt(TAG_STATE);
        if (state != STATE_FALLING && state != STATE_DEPLOYED) {
            state = STATE_FALLING;
        }
        this.setState(state, Math.max(0, tag.getInt(TAG_STATE_TICKS)));
        this.ownerUuid = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        this.entityData.set(DATA_FALL_TICKS, this.kind.fallTicks());
        this.entityData.set(DATA_DROP_HEIGHT, (float) this.kind.dropHeight());
        this.entityData.set(DATA_SHELTER_RADIUS, (float) IndustryConfig.orbitalShelterRadius());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt(TAG_STATE, this.getDropState());
        tag.putInt(TAG_STATE_TICKS, this.getStateTicks());
        if (this.ownerUuid != null) {
            tag.putUUID(TAG_OWNER, this.ownerUuid);
        }
    }
}
