package com.suwako.northstarplanetaddon.industry.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloyGear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 宇宙合金工具（剑 / 镐 / 斧 / 锹 / 锄）的「宇宙引力」tooltip。
 *
 * <p>这五件物品注册的是原版 {@code SwordItem / PickaxeItem / ...}，本身没有可以覆写的
 * {@code appendHoverText}；为了不把它们换成自定义类（那会连带改动攻击力与挖掘逻辑），
 * 说明文案走客户端 {@code ItemTooltipEvent} 追加一行。</p>
 *
 * <p>判定口径复用 {@link CosmicAlloyGear#isTool}：和真正生效的引力事件用的是同一份判定，
 * 不会出现「tooltip 写了但实际不生效」。本类只在 {@code Dist.CLIENT} 加载。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class CosmicAlloyTooltips {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!CosmicAlloyGear.isTool(event.getItemStack())) {
            return;
        }
        event.getToolTip().add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.tool")
                .withStyle(ChatFormatting.GRAY));
    }

    private CosmicAlloyTooltips() {
    }
}
