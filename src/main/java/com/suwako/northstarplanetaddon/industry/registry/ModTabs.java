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
                        output.accept(ModItems.SHUTTLE_CONTROLLER.get());
                        output.accept(ModItems.REFUELING_DOCK.get());
                    })
                    .build());

    private ModTabs() {
    }
}
