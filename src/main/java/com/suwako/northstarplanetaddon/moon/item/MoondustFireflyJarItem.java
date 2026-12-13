package com.suwako.northstarplanetaddon.moon.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * 月尘萤瓶 —— a captured Moondust Firefly in a bottle.
 *
 * <p>The item itself is intentionally inert: the light is provided by
 * {@link com.suwako.northstarplanetaddon.moon.world.MoondustFireflyJarLightHandler}, which places a
 * level-10 {@code minecraft:light} block at the holder's feet while the jar is in either hand and
 * removes it as soon as they move or put the jar away. That keeps the light server-authoritative and
 * working in multiplayer without an OptiFine/Sodium dynamic-lights dependency.</p>
 */
public class MoondustFireflyJarItem extends BlockItem {

    public MoondustFireflyJarItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("item.northstar_planet_addon.moondust_firefly_jar.tooltip")
                .withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
