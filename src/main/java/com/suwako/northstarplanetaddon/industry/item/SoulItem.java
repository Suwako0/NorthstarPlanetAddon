package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 魂灵：特殊道具，只能放进宇宙合金装备的「魂灵插槽」。
 *
 * <p>本阶段只实现「道具本身 + 插槽镶嵌 / 取下」这套交互；魂灵的<b>实际强化逻辑</b>与
 * <b>获取方式（BOSS 掉落 / 配方）</b>都留待后续版本，因此这里除了说明文案之外没有任何效果代码 ——
 * 后续接入效果时只需要读取装备上的 {@code ModComponents.SOUL} 即可。</p>
 */
public class SoulItem extends Item {

    /** 掉落该魂灵的 BOSS 名称翻译键（tooltip 里显示「来源」）。 */
    private final String bossTranslationKey;

    public SoulItem(Properties properties, String bossTranslationKey) {
        super(properties);
        this.bossTranslationKey = bossTranslationKey;
    }

    public String bossTranslationKey() {
        return bossTranslationKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.source",
                        Component.translatable(bossTranslationKey))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.slot")
                .withStyle(ChatFormatting.GRAY));
        // 效果尚未实装：明确告知玩家，避免以为是「装上却没生效」的 bug。
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.dormant")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
