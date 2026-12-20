package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * 自动航线相关的 Ponder 分类（Ponder 索引里的一栏）。
 *
 * <p>Ponder 的分类是独立的注册表，不写 lang 就会显示原始键；对应的语言键是
 * {@code northstar_planet_addon.ponder.tag.shuttle_routes} 与
 * {@code northstar_planet_addon.ponder.tag.shuttle_routes.description}。</p>
 */
public final class IndustryPonderTags {

    /** “自动航线 / Shuttle Routes”分类。 */
    public static final ResourceLocation SHUTTLE_ROUTES = IndustryModule.id("shuttle_routes");

    /** “工业机器 / Industry Machines”分类。 */
    public static final ResourceLocation INDUSTRY_MACHINES = IndustryModule.id("industry_machines");

    /** “轨道打击 / Orbital Strike”分类。 */
    public static final ResourceLocation ORBITAL_STRIKE = IndustryModule.id("orbital_strike");

    public static void register(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(SHUTTLE_ROUTES)
                .addToIndex()
                .item(ModBlocks.SHUTTLE_CONTROLLER.get(), true, true)
                .title("Shuttle Routes")
                .description("Components that fly a rocket between two refueling docks.")
                .register();

        helper.addToTag(SHUTTLE_ROUTES)
                .add(IndustryModule.id("shuttle_controller"))
                .add(IndustryModule.id("refueling_dock"))
                .add(IndustryModule.id("rocket_loading_platform"));

        helper.registerTag(INDUSTRY_MACHINES)
                .addToIndex()
                .item(ModBlocks.VACUUM_PUMP.get(), true, true)
                .title("Industry Machines")
                .description("Vacuum Pump, Titanium Centrifuge and Pure Miner.")
                .register();

        helper.addToTag(INDUSTRY_MACHINES)
                .add(IndustryModule.id("vacuum_pump"))
                // 真空传感器是「工业机器」这一栏的配套件：它的 Ponder 就在真空装置那场里演，
                // 不登记进标签的话它在 Ponder 索引里根本没有入口。
                .add(IndustryModule.id("vacuum_sensor"))
                .add(IndustryModule.id("titanium_centrifuge"))
                .add(IndustryModule.id("pure_miner"));

        helper.registerTag(ORBITAL_STRIKE)
                .addToIndex()
                .item(ModBlocks.ORBITAL_SILO.get(), true, true)
                .title("Orbital Strike")
                .description("Orbital Silo launch shaft, Designator and all orbital warhead payloads.")
                .register();

        helper.addToTag(ORBITAL_STRIKE)
                .add(IndustryModule.id("orbital_silo"))
                .add(IndustryModule.id("orbital_silo_wall"))
                .add(IndustryModule.id("orbital_designator"))
                .add(IndustryModule.id("orbital_piercer_rod"))
                .add(IndustryModule.id("orbital_flare_pod"))
                .add(IndustryModule.id("orbital_cluster_missile"))
                .add(IndustryModule.id("orbital_shelter_pod"))
                .add(IndustryModule.id("orbital_supply_pod"))
                .add(IndustryModule.id("orbital_weather_rod"))
                .add(IndustryModule.id("orbital_scanner_pod"))
                .add(IndustryModule.id("orbital_sentry_gun"));
    }

    private IndustryPonderTags() {
    }
}
