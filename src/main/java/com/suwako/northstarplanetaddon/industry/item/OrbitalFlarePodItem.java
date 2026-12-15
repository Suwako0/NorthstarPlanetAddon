package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 轨道照明弹：中低门槛的战术支援载荷。
 *
 * <p>送入露天轨道发射井入轨后，由轨道定位信标呼叫部署于高空：大范围强照明并持续
 * 标记周围敌对生物（{@code Glowing}）。不可打断 Boss 回血，也不提供掩体。</p>
 */
public class OrbitalFlarePodItem extends Item {

    public OrbitalFlarePodItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.UNCOMMON));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.orbital_flare_pod")
                .withStyle(ChatFormatting.GRAY));
    }
}
