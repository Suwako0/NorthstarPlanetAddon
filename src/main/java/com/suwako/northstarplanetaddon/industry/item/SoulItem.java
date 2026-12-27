package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 魂灵：特殊道具，只能放进宇宙合金装备的「魂灵插槽」。
 *
 * <p>魂灵的<b>实际强化逻辑</b>由 {@code industry.soul} 下的效果类在服务端实现，并且只在
 * 装备真正穿在身上时生效；获取途径为击败对应 BOSS 获得 {@link DimSoulItem}（黯淡的魂灵），
 * 再通过机械动力注液器注入月华萃取液觉醒为完整魂灵。</p>
 */
public class SoulItem extends Item {

    /** 掉落该魂灵的 BOSS 名称翻译键（tooltip 里显示「来源」）。 */
    private final String bossTranslationKey;
    /** 已实装效果的说明翻译键；{@code null} = 效果尚未实装。 */
    @Nullable
    private final String effectTranslationKey;

    public SoulItem(Properties properties, String bossTranslationKey) {
        this(properties, bossTranslationKey, null);
    }

    public SoulItem(Properties properties, String bossTranslationKey,
                    @Nullable String effectTranslationKey) {
        super(properties);
        this.bossTranslationKey = bossTranslationKey;
        this.effectTranslationKey = effectTranslationKey;
    }

    public String bossTranslationKey() {
        return bossTranslationKey;
    }

    @Nullable
    public String effectTranslationKey() {
        return effectTranslationKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.source",
                        Component.translatable(bossTranslationKey))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.slot")
                .withStyle(ChatFormatting.GRAY));
        if (effectTranslationKey != null) {
            tooltip.add(Component.translatable(effectTranslationKey)
                    .withStyle(ChatFormatting.GOLD));
        } else {
            // 效果尚未实装：明确告知玩家，避免以为是「装上却没生效」的 bug。
            tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.dormant")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }
}
