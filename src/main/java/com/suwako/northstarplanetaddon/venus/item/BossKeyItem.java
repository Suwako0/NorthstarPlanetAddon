package com.suwako.northstarplanetaddon.venus.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 唤醒建筑内休眠 Boss 的钥匙物品。
 *
 * <p>它本身没有右键方块的通用效果：压力阀 / 硫心只在对各自休眠 Boss 右键时被
 * {@code AbstractBossEntity#mobInteract} 识别并消耗。这样 Boss 的出生点就由结构里
 * 预置的休眠实体唯一决定，玩家不能把 Boss 召唤到建筑外的任意位置。</p>
 */
public final class BossKeyItem extends Item {

    private final String tooltipKey;

    public BossKeyItem(Properties properties, String tooltipKey) {
        super(properties.stacksTo(1));
        this.tooltipKey = tooltipKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable(this.tooltipKey).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
