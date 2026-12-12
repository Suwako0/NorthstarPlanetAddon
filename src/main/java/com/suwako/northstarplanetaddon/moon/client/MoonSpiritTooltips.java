package com.suwako.northstarplanetaddon.moon.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.moon.item.MoonSpiritElixirItem;
import com.suwako.northstarplanetaddon.moon.state.MoonSpiritState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 月灵丹药 tooltip 里的「当前 X/5」进度。
 *
 * <p>为什么单独放客户端事件：1.21.1 的 {@code Item#appendHoverText} 只拿到
 * {@code Item.TooltipContext}，拿不到玩家；而进度是<b>按玩家</b>存的附件
 * （{@link MoonSpiritState}）。{@code ItemTooltipEvent} 是唯一同时有「物品 + 玩家」的官方钩子。</p>
 *
 * <p>本类只在 {@code Dist.CLIENT} 加载，服务端不会碰任何 {@code net.minecraft.client.*}。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class MoonSpiritTooltips {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof MoonSpiritElixirItem)) {
            return;
        }
        Player player = event.getEntity();
        if (player == null) {
            return;
        }
        MoonSpiritState state = MoonSpiritElixirItem.state(player);
        event.getToolTip().add(Component.translatable(
                        "tooltip.northstar_planet_addon.moon_spirit_elixir.progress",
                        Math.min(state.uses(), MoonSpiritState.MAX_USES), MoonSpiritState.MAX_USES)
                .withStyle(ChatFormatting.AQUA));

        // 被石坛挡住时要明确告诉玩家「去哪一步」：只说「不能吃」玩家会以为是 bug。
        boolean atMax = state.uses() >= MoonSpiritState.MAX_USES;
        event.getToolTip().add(Component.translatable(atMax
                                ? "item.northstar_planet_addon.moon_spirit_elixir.at_max"
                                : state.canConsume()
                                ? "tooltip.northstar_planet_addon.moon_spirit_elixir.ready"
                                : "tooltip.northstar_planet_addon.moon_spirit_elixir.needs_altar")
                .withStyle(atMax ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN));
    }

    private MoonSpiritTooltips() {
    }
}
