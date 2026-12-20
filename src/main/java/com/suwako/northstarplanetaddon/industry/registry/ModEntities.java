package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import com.suwako.northstarplanetaddon.industry.entity.MessengerShieldEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线实体类型。 */
public final class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, IndustryModule.NAMESPACE);

    /** 轨道穿甲柱：锁定 → 穿顶坠落 → 锚定 9 格巨型掩体柱（碰撞盒 2.2×6.0）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPiercerEntity>> ORBITAL_PIERCER =
            ENTITY_TYPES.register("orbital_piercer", () -> EntityType.Builder
                    .<OrbitalPiercerEntity>of(OrbitalPiercerEntity::new, MobCategory.MISC)
                    .sized(2.2F, 6.0F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_piercer"));

    /** 轨道照明弹：高空伞降照明 + 范围标敌信标（碰撞盒 1.2×2.4）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalFlareEntity>> ORBITAL_FLARE =
            ENTITY_TYPES.register("orbital_flare", () -> EntityType.Builder
                    .<OrbitalFlareEntity>of(OrbitalFlareEntity::new, MobCategory.MISC)
                    .sized(1.2F, 2.4F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_flare"));

    /** 轨道集束温压弹（4.5 格高 × 2.2 格宽）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPayloadDropEntity>> ORBITAL_CLUSTER_MISSILE =
            ENTITY_TYPES.register("orbital_cluster_missile", () -> EntityType.Builder
                    .<OrbitalPayloadDropEntity>of(OrbitalPayloadDropEntity::new, MobCategory.MISC)
                    .sized(2.2F, 4.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_cluster_missile"));

    /** 轨道应急庇护舱（4 格高 × 2.6 格宽）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPayloadDropEntity>> ORBITAL_SHELTER_POD =
            ENTITY_TYPES.register("orbital_shelter_pod", () -> EntityType.Builder
                    .<OrbitalPayloadDropEntity>of(OrbitalPayloadDropEntity::new, MobCategory.MISC)
                    .sized(2.6F, 4.0F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_shelter_pod"));

    /** 轨道补给空投舱（3.5 格高 × 2.2 格宽）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPayloadDropEntity>> ORBITAL_SUPPLY_POD =
            ENTITY_TYPES.register("orbital_supply_pod", () -> EntityType.Builder
                    .<OrbitalPayloadDropEntity>of(OrbitalPayloadDropEntity::new, MobCategory.MISC)
                    .sized(2.2F, 3.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_supply_pod"));

    /** 轨道气象干预弹（5.5 格高 × 2.0 格宽）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPayloadDropEntity>> ORBITAL_WEATHER_ROD =
            ENTITY_TYPES.register("orbital_weather_rod", () -> EntityType.Builder
                    .<OrbitalPayloadDropEntity>of(OrbitalPayloadDropEntity::new, MobCategory.MISC)
                    .sized(2.0F, 5.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_weather_rod"));

    /** 轨道声呐勘探柱（4.5 格高 × 2.0 格宽）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalPayloadDropEntity>> ORBITAL_SCANNER_POD =
            ENTITY_TYPES.register("orbital_scanner_pod", () -> EntityType.Builder
                    .<OrbitalPayloadDropEntity>of(OrbitalPayloadDropEntity::new, MobCategory.MISC)
                    .sized(2.0F, 4.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_scanner_pod"));

    /** 轨道哨戒机枪。 */
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalSentryGunEntity>> ORBITAL_SENTRY_GUN =
            ENTITY_TYPES.register("orbital_sentry_gun", () -> EntityType.Builder
                    .<OrbitalSentryGunEntity>of(OrbitalSentryGunEntity::new, MobCategory.MISC)
                    .sized(1.4F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("orbital_sentry_gun"));

    /** 信使魂灵防护罩（纯表现实体，跟随玩家；碰撞盒很小，模型由渲染器绘制）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MessengerShieldEntity>> MESSENGER_SHIELD =
            ENTITY_TYPES.register("messenger_shield", () -> EntityType.Builder
                    .<MessengerShieldEntity>of(MessengerShieldEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("messenger_shield"));

    public static final DeferredHolder<EntityType<?>, EntityType<SulfurCloneEntity>> SULFUR_CLONE =
            ENTITY_TYPES.register("sulfur_clone", () -> EntityType.Builder
                    .of(SulfurCloneEntity::new, MobCategory.MISC)
                    .sized(.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).updateInterval(2)
                    .noSave().noSummon().build("sulfur_clone"));

    private ModEntities() {
    }
}
