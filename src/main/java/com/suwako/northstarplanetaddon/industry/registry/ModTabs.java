package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 创造模式物品栏 —— 「北极星星球附属 - 工业」。
 *
 * <p>四个星球模块各自有一个页签（月球 / 水星 / 火星 / 金星）；工业线单独一个页签，
 * 以后所有工业方块（加注接口、航线控制器、以及后续的机器）都往这里加。</p>
 */
public final class ModTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, IndustryModule.NAMESPACE);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> INDUSTRY =
            CREATIVE_TABS.register("industry", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.northstar_planet_addon.industry"))
                    .icon(() -> new ItemStack(ModItems.SHUTTLE_CONTROLLER.get()))
                    .displayItems((parameters, output) -> {
                        // 既有条目（不要删）
                        output.accept(ModItems.SHUTTLE_CONTROLLER.get());
                        output.accept(ModItems.REFUELING_DOCK.get());
                        output.accept(ModItems.ROCKET_LOADING_PLATFORM.get());

                        // 真空线
                        output.accept(ModItems.VACUUM_PUMP.get());
                        output.accept(ModItems.VACUUM_SENSOR.get());

                        // 加工线
                        output.accept(ModItems.TITANIUM_CENTRIFUGE.get());
                        output.accept(ModItems.PURE_MINER.get());

                        // 轨道发射系统
                        output.accept(ModItems.ORBITAL_SILO.get());
                        output.accept(ModItems.ORBITAL_SILO_WALL.get());
                        output.accept(ModItems.ORBITAL_PIERCER_ROD.get());
                        output.accept(ModItems.ORBITAL_FLARE_POD.get());
                        output.accept(ModItems.ORBITAL_CLUSTER_MISSILE.get());
                        output.accept(ModItems.ORBITAL_SHELTER_POD.get());
                        output.accept(ModItems.ORBITAL_SUPPLY_POD.get());
                        output.accept(ModItems.ORBITAL_WEATHER_ROD.get());
        output.accept(ModItems.ORBITAL_SCANNER_POD.get());
        output.accept(ModItems.ORBITAL_SENTRY_GUN.get());
        output.accept(ModItems.ORBITAL_DESIGNATOR.get());

                        // 材料
                        output.accept(ModItems.COSMIC_ALLOY_BLOCK.get());
                        output.accept(ModItems.COSMIC_ALLOY_INGOT.get());
                        output.accept(ModItems.COSMIC_ALLOY_NUGGET.get());
                        output.accept(ModItems.LUNAR_SILICATE_RESIDUE.get());

                        // 钻头
                        output.accept(ModItems.IRON_DRILL_BIT.get());
                        output.accept(ModItems.GOLD_DRILL_BIT.get());
                        output.accept(ModItems.COSMIC_ALLOY_DRILL_BIT.get());

                        // 宇宙合金护甲
                        output.accept(ModItems.COSMIC_ALLOY_HELMET.get());
                        output.accept(ModItems.COSMIC_ALLOY_CHESTPLATE.get());
                        output.accept(ModItems.COSMIC_ALLOY_LEGGINGS.get());
                        output.accept(ModItems.COSMIC_ALLOY_BOOTS.get());

                        // 宇宙合金工具
                        output.accept(ModItems.COSMIC_ALLOY_SWORD.get());
                        output.accept(ModItems.COSMIC_ALLOY_PICKAXE.get());
                        output.accept(ModItems.COSMIC_ALLOY_AXE.get());
                        output.accept(ModItems.COSMIC_ALLOY_SHOVEL.get());
                        output.accept(ModItems.COSMIC_ALLOY_HOE.get());
                    })
                    .build());

    private ModTabs() {
    }
}
