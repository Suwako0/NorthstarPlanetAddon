package com.suwako.northstarplanetaddon.venus.registry;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 创造模式物品栏。 */
public final class ModTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, VenusModule.NAMESPACE);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            CREATIVE_MODE_TABS.register("venus", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.northstar_planet_addon.venus"))
                    .icon(() -> new ItemStack(ModItems.PHOSPHOROS_CORE.get()))
                    .displayItems((params, output) -> {
                        // 按注册顺序输出，配方里出现的顺序即玩家看到的顺序
                        ModItems.ITEMS.getEntries().forEach(entry -> output.accept(entry.get()));
                        // 金星 BOSS 魂灵（黯淡的魂灵由对应 Boss 掉落，注入月华萃取液后觉醒）
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_CLOUD_WHALE_SOUL.get());
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.CLOUD_WHALE_SOUL.get());
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_FORGE_HEART_SOUL.get());
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.FORGE_HEART_SOUL.get());
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SULFUR_FLAME_SOUL.get());
                        output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.SULFUR_FLAME_SOUL.get());
                    })
                    .build());

    private ModTabs() {
    }
}
