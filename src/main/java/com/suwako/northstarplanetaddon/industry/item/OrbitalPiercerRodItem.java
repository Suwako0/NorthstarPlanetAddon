package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 轨道穿甲弹头：全系统唯一的轨道空投弹药。
 *
 * <p>送入任意维度露天轨道发射井入轨后，由轨道定位信标呼叫空投，
 * 用于打断金星 Boss 回血并落地充当一次性实体掩体柱。</p>
 */
public class OrbitalPiercerRodItem extends Item {

    public OrbitalPiercerRodItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.RARE));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.orbital_piercer_rod")
                .withStyle(ChatFormatting.GRAY));
    }
}
