package com.suwako.northstarplanetaddon.industry;

import com.mojang.logging.LogUtils;
import com.suwako.northstarplanetaddon.industry.alloy.ModAlloyMaterials;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.registry.ModArmPoints;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import com.suwako.northstarplanetaddon.industry.registry.ModComponents;
import com.suwako.northstarplanetaddon.industry.registry.ModDataComponents;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModFluidTypes;
import com.suwako.northstarplanetaddon.industry.registry.ModFluids;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import com.suwako.northstarplanetaddon.industry.registry.ModMobEffects;
import com.suwako.northstarplanetaddon.industry.registry.ModRecipes;
import com.suwako.northstarplanetaddon.industry.registry.ModTabs;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleChunkLoader;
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
 * <p>本模块提供两条工业线：</p>
 * <ul>
 *   <li><b>自动往返火箭</b>：{@code refueling_dock}（火箭加注接口）+ {@code shuttle_controller}
 *       （自动航线控制器）+ 服务端航线数据 / 状态机 / Northstar 适配层（{@code industry.shuttle}）；</li>
 *   <li><b>真空与加工</b>：真空装置 / 真空传感器 / 钛离心机 / 纯净集矿器，宇宙合金材料与装备。</li>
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
        // 顺序按依赖方向：流体类型 → 流体 → 方块 → 护甲材质 → 物品 → 方块实体 → 菜单 → 配方 → 页签。
        ModFluidTypes.FLUID_TYPES.register(modBus);
        ModFluids.FLUIDS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModAlloyMaterials.ARMOR_MATERIALS.register(modBus);
        ModComponents.DATA_COMPONENTS.register(modBus);
        ModDataComponents.DATA_COMPONENTS.register(modBus);
        ModMobEffects.MOB_EFFECTS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modBus);
        ModEntities.ENTITY_TYPES.register(modBus);
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(ModEntities.SULFUR_CLONE.get(),
                        com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity.createAttributes().build()));
        ModMenus.MENUS.register(modBus);
        ModRecipes.RECIPE_TYPES.register(modBus);
        ModRecipes.RECIPE_SERIALIZER.register(modBus);
        ModTabs.CREATIVE_TABS.register(modBus);
        // Create 的内建注册表（机械动力臂交互点类型）：纯净集矿器要能被动力臂绑定（PLAN §4.5）。
        ModArmPoints.register(modBus);

        // ---------------------------------------------------------- 区块票据控制器
        // 自动航线的端点强加载走 NeoForge 的 TicketController（按航线独立命名空间 + owner），
        // 不再与玩家 /forceload 或别的航线共用同一份 "forced" 票据。
        modBus.addListener(ShuttleChunkLoader::onRegisterTicketControllers);

        // ---------------------------------------------------------- 配置
        // 服务端配置：航线数据与燃料转移只发生在服务端，客户端不需要读这些值。
        container.registerConfig(ModConfig.Type.SERVER, IndustryConfig.SPEC,
                "northstar_planet_addon-industry-server.toml");

        // ---------------------------------------------------------- 游戏总线
        // 航线状态机：每 tick 轻量推进、每 dockDetectionIntervalTicks 做一次停靠扫描。
        NeoForge.EVENT_BUS.register(ShuttleTickHandler.class);

        LOGGER.info("[industry] 工业线已装载：自动往返火箭 + 真空/加工线");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }
}
