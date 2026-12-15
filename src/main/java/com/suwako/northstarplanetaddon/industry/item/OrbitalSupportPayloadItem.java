package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 通用轨道支援载荷物品（集束温压弹 / 应急庇护舱 / 补给空投舱 / 气象干预弹 / 声呐勘探柱）。
 *
 * <p>堆叠上限 16、不损耐久；送入露天 3×3 轨道发射井入库后，由轨道定位信标呼叫部署。</p>
 */
public class OrbitalSupportPayloadItem extends Item {

    private final String tooltipKey;

    public OrbitalSupportPayloadItem(Rarity rarity, String tooltipKey) {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(rarity));
        this.tooltipKey = tooltipKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.tooltipKey).withStyle(ChatFormatting.GRAY));
    }
}
