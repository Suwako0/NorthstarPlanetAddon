package com.suwako.northstarplanetaddon.industry;

import com.mojang.logging.LogUtils;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import com.suwako.northstarplanetaddon.industry.registry.ModTabs;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleTickHandler;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * 北极星星球附属 - 工业 / Northstar Planet Addon - Industry。
 *
 * <p>本模块提供「自动往返火箭」工业线：</p>
 * <ul>
 *   <li>{@code refueling_dock}（火箭加注接口）—— 停靠检测 + 燃料缓存与转移，两端各放一个；</li>
 *   <li>{@code shuttle_controller}（自动航线控制器）—— A↔B 航线配置与状态显示；</li>
 *   <li>服务端航线数据、状态机、Northstar 火箭适配层（见 {@code industry.shuttle}）。</li>
 * </ul>
 *
 * <p>核心约束（与 {@code northstar_auto_shuttle_technical_spec.md} 一致）：</p>
 * <ul>
 *   <li>飞行、导航、推进器、燃料消耗、跨维度与着陆全部由 Northstar 原生逻辑负责，
 *       本模块只观察状态并调用原生入口；</li>
 *   <li>燃料需求一律调用 Northstar 原生 {@code RocketContraption#calculateRequiredFuel}，
 *       不复制公式；</li>
 *   <li>所有状态与转移都在服务端执行，客户端只显示；</li>
 *   <li>不强制加载区块、不模拟离线飞行，端点区块卸载期间自动化暂停。</li>
 * </ul>
 */
public final class IndustryModule {

    /** 统一的注册命名空间（= 模组 ID）。 */
    public static final String NAMESPACE = com.suwako.northstarplanetaddon.NorthstarPlanetAddon.MODID;

    /** 本模块在统一命名空间里的前缀（创造模式标签页 ID、语言键用）。 */
    public static final String MODULE = "industry";

    public static final Logger LOGGER = LogUtils.getLogger();

    private IndustryModule() {
    }

    /** 由 {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon} 在模组构造期间调用一次。 */
    public static void init(IEventBus modBus, ModContainer container) {
        // ---------------------------------------------------------- 注册表
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModTabs.CREATIVE_TABS.register(modBus);

        // ---------------------------------------------------------- 配置
        // 服务端配置：航线数据与燃料转移只发生在服务端，客户端不需要读这些值。
        container.registerConfig(ModConfig.Type.SERVER, IndustryConfig.SPEC,
                "northstar_planet_addon-industry-server.toml");

        // ---------------------------------------------------------- 游戏总线
        // 航线状态机：每 tick 轻量推进、每 dockDetectionIntervalTicks 做一次停靠扫描。
        NeoForge.EVENT_BUS.register(ShuttleTickHandler.class);

        LOGGER.info("[industry] 自动往返火箭工业线已装载：火箭加注接口 + 自动航线控制器");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }
}
