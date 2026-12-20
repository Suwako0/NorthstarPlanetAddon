package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * 轨道发射井与全部 8 种轨道弹头 Ponder 思索场景的共享文本键。
 */
public final class OrbitalPonderText {

    // ---------------------------------------------------------------- 轨道发射井使用方式
    public static final ResourceLocation SILO_1 = id("orbital_silo_1");
    public static final ResourceLocation SILO_2 = id("orbital_silo_2");
    public static final ResourceLocation SILO_3 = id("orbital_silo_3");
    public static final ResourceLocation SILO_4 = id("orbital_silo_4");
    public static final ResourceLocation SILO_5 = id("orbital_silo_5");
    public static final ResourceLocation SILO_6 = id("orbital_silo_6");

    // ---------------------------------------------------------------- 8 款弹头效果演示
    public static final ResourceLocation PIERCER_1 = id("orbital_piercer_1");
    public static final ResourceLocation PIERCER_2 = id("orbital_piercer_2");

    public static final ResourceLocation FLARE_1 = id("orbital_flare_1");
    public static final ResourceLocation FLARE_2 = id("orbital_flare_2");

    public static final ResourceLocation CLUSTER_1 = id("orbital_cluster_1");
    public static final ResourceLocation CLUSTER_2 = id("orbital_cluster_2");

    public static final ResourceLocation SHELTER_1 = id("orbital_shelter_1");
    public static final ResourceLocation SHELTER_2 = id("orbital_shelter_2");

    public static final ResourceLocation SUPPLY_1 = id("orbital_supply_1");
    public static final ResourceLocation SUPPLY_2 = id("orbital_supply_2");

    public static final ResourceLocation WEATHER_1 = id("orbital_weather_1");
    public static final ResourceLocation WEATHER_2 = id("orbital_weather_2");

    public static final ResourceLocation SCANNER_1 = id("orbital_scanner_1");
    public static final ResourceLocation SCANNER_2 = id("orbital_scanner_2");

    public static final ResourceLocation SENTRY_1 = id("orbital_sentry_1");
    public static final ResourceLocation SENTRY_2 = id("orbital_sentry_2");

    public static void registerDefaults(SharedTextRegistrationHelper helper) {
        helper.registerSharedText("orbital_silo_1",
                "Place the Orbital Silo core at the center bottom of a 3×3×3 hollow shaft built from Orbital Silo Walls.");
        helper.registerSharedText("orbital_silo_2",
                "Keep the 1×1 central launch shaft (y+1 and y+2) completely empty, and make sure the top opening (y+3) has direct view of the sky.");
        helper.registerSharedText("orbital_silo_3",
                "Supply at least 64 RPM rotational power from underneath (or any non-top face) to arm the launch rotor.");
        helper.registerSharedText("orbital_silo_4",
                "Insert any orbital warhead by right-clicking the core or feeding via hoppers/chutes/funnels. After a 2-second charge, it launches into cross-dimensional global orbital stock.");
        helper.registerSharedText("orbital_silo_5",
                "Hold the Orbital Designator and Sneak + Right-Click to open the Radial Selection Wheel to pick a warhead and inspect all orbital stocks.");
        helper.registerSharedText("orbital_silo_6",
                "Aim within 32 blocks and Right-Click with the Orbital Designator to call down the selected warhead in any dimension.");

        helper.registerSharedText("orbital_piercer_1",
                "Orbital Piercer Rod: locks on for 2 seconds before slamming down as a 9-block cosmic-alloy monolith, dealing impact damage without breaking blocks.");
        helper.registerSharedText("orbital_piercer_2",
                "Interrupts Venus Boss recovery phases to open a 150% vulnerable window, and casts a protective shadow behind the pillar during full-arena Nova blasts.");

        helper.registerSharedText("orbital_flare_1",
                "Orbital Flare Pod: deploys its solar-sail canopy high overhead (or beneath cave ceilings) and floods a wide area with maximum light.");
        helper.registerSharedText("orbital_flare_2",
                "Periodically emits optical scan pulses that apply Glowing to nearby hostiles without breaking blocks or leaving light residue.");

        helper.registerSharedText("orbital_cluster_1",
                "Orbital Cluster Thermobaric Missile: detonates on impact with a thermobaric fireball, then launches six arcing sub-munitions across the area.");
        helper.registerSharedText("orbital_cluster_2",
                "Damages all non-player living entities (both hostile and neutral mobs) with zero block destruction.");

        helper.registerSharedText("orbital_shelter_1",
                "Orbital Emergency Shelter Pod: unfolds hydraulic landing legs and projects a visible cyan energy dome across the shelter radius.");
        helper.registerSharedText("orbital_shelter_2",
                "Continuously heals players inside, clears harmful status effects, and shields against acid rain, sandstorms, solar storms, and suffocation.");

        helper.registerSharedText("orbital_supply_1",
                "Orbital Supply Drop Pod: touches down and swings open all four armored cargo hatches with an active recovery beacon.");
        helper.registerSharedText("orbital_supply_2",
                "Ejects cross-planet survival supplies: oxygen buckets, planetary food rations, and iron/titanium repair ingots.");

        helper.registerSharedText("orbital_weather_1",
                "Orbital Weather Intervention Rod: deploys high in the sky with three counter-rotating ion dispersal rings.");
        helper.registerSharedText("orbital_weather_2",
                "Seeds clouds and clears rain, thunderstorms, Mars sandstorms, Mercury solar storms, and Venus acid monsoons.");

        helper.registerSharedText("orbital_scanner_1",
                "Orbital Sonar Scanner Pod: drives its seismic thumper into the crust while sweeping its 360° phased-array radar dish.");
        helper.registerSharedText("orbital_scanner_2",
                "Tags nearby hostiles with Glowing, locates nearby structures, and directly X-ray highlights discovered ore blocks through terrain.");

        helper.registerSharedText("orbital_sentry_1",
                "Orbital Sentry Gun: deploys an autonomous rail-gatling tripod turret that tracks and suppresses nearby hostile mobs.");
        helper.registerSharedText("orbital_sentry_2",
                "Zero block damage and does not interrupt Boss recovery; automatically recovers itself once its 300-round belt or lifetime expires.");
    }

    private static ResourceLocation id(String path) {
        return IndustryModule.id(path);
    }

    private OrbitalPonderText() {
    }
}
