package com.suwako.northstarplanetaddon.moon.registry;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonDustProjectileEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonRabbitEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonlightBoltEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonShellCrabEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoondustFireflyEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types added by the mod. */
public final class NMAEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MoonModule.NAMESPACE);

    /** 月兔 — a small, peaceful lunar rabbit. */
    public static final DeferredHolder<EntityType<?>, EntityType<MoonRabbitEntity>> MOON_RABBIT =
            ENTITY_TYPES.register("moon_rabbit", () -> EntityType.Builder
                    .of(MoonRabbitEntity::new, MobCategory.CREATURE)
                    // Measured off MoonRabbitModel: feet at model y=24, head top 1.0 block up, ear tips
                    // 1.54 blocks up. The box covers body + head; only the thin ear tips sit above it,
                    // the same overshoot vanilla's rabbit has (0.5 box over a taller model).
                    // eyeHeight 0.75 = the eyes at model y=12.
                    .sized(0.6F, 1.15F)
                    .eyeHeight(0.75F)
                    .clientTrackingRange(10)
                    .build("moon_rabbit"));

    /** 月壳蟹 — a heavily armoured, peaceful lunar crab. */
    public static final DeferredHolder<EntityType<?>, EntityType<MoonShellCrabEntity>> MOON_SHELL_CRAB =
            ENTITY_TYPES.register("moon_shell_crab", () -> EntityType.Builder
                    .of(MoonShellCrabEntity::new, MobCategory.CREATURE)
                    // Measured off MoonShellCrabModel: 22 model px wide with the claws (1.375 blocks),
                    // body carapace 14 px (0.875), flat cake face 7.75 px up (0.48) and the eye stalk
                    // tips 8.5 px (0.53). The box covers shell, cake and legs; the claw tips overhang.
                    .sized(1.05F, 0.55F)
                    .eyeHeight(0.45F)
                    .clientTrackingRange(10)
                    .build("moon_shell_crab"));

    /**
     * 月尘萤 — a 0.3-block ambient firefly. Its model is authored at 0.55 blocks and scaled by 0.55
     * in {@code MoondustFireflyRenderer}; the box covers the body, while the wings intentionally
     * overhang it (the same trade-off vanilla's bat makes).
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MoondustFireflyEntity>> MOONDUST_FIREFLY =
            ENTITY_TYPES.register("moondust_firefly", () -> EntityType.Builder
                    .of(MoondustFireflyEntity::new, MobCategory.AMBIENT)
                    .sized(0.3F, 0.35F)
                    .eyeHeight(0.25F)
                    .clientTrackingRange(8)
                    .build("moondust_firefly"));

    /**
     * 梦眠月鹿 Boss. The box spans the whole creature's height and antler spread (1.8 x 2.9 blocks, eye
     * height 2.6 = the deer's own eyes, measured off the model), so the neck and head sit inside it;
     * the chest front, neck, head, both antler racks, the haunch and the tail additionally carry their
     * own hit parts, which is what makes the long body and the antlers clickable from the side.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<MoonDeerEntity>> MOON_DEER =
            ENTITY_TYPES.register("lunar_deer", () -> EntityType.Builder
                    .of(MoonDeerEntity::new, MobCategory.CREATURE)
                    .sized(1.8F, 2.9F)
                    .eyeHeight(2.6F)
                    .clientTrackingRange(64)
                    .build("lunar_deer"));

    /** Particle-rendered lunar dust projectile thrown by a Moon Shell Crab. */
    public static final DeferredHolder<EntityType<?>, EntityType<MoonDustProjectileEntity>> MOON_DUST_PROJECTILE =
            ENTITY_TYPES.register("moon_dust_projectile", () -> EntityType.Builder
                    .<MoonDustProjectileEntity>of((type, level) -> new MoonDustProjectileEntity(type, level), MobCategory.MISC)
                    .sized(0.18F, 0.18F)
                    .clientTrackingRange(32)
                    .updateInterval(1)
                    .build("moon_dust_projectile"));

    /** Invisible entity shell for the Moon Deer's particle-rendered moonlight bolts. */
    public static final DeferredHolder<EntityType<?>, EntityType<MoonlightBoltEntity>> MOONLIGHT_BOLT =
            ENTITY_TYPES.register("moonlight_bolt", () -> EntityType.Builder
                    .<MoonlightBoltEntity>of((type, level) -> new MoonlightBoltEntity(type, level), MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("moonlight_bolt"));

    private NMAEntityTypes() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
