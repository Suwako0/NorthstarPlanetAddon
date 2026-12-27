package com.suwako.northstarplanetaddon.industry.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.function.Supplier;

/**
 * 黯淡的魂灵：BOSS 死亡后掉落的未觉醒魂灵。
 *
 * <p>不可直接镶嵌进宇宙合金装备的魂灵插槽；需在机械动力注液器中注入月华萃取液
 * （{@code northstar_planet_addon:lunar_extract}），方可转化为对应的完整 {@link SoulItem}。</p>
 */
public class DimSoulItem extends Item {

    private final String bossTranslationKey;
    private final Supplier<SoulItem> awakenedSoul;

    public DimSoulItem(Properties properties, String bossTranslationKey,
                       Supplier<SoulItem> awakenedSoul) {
        super(properties);
        this.bossTranslationKey = bossTranslationKey;
        this.awakenedSoul = awakenedSoul;
    }

    public String bossTranslationKey() {
        return bossTranslationKey;
    }

    public SoulItem awakenedSoul() {
        return awakenedSoul.get();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.source",
                        Component.translatable(bossTranslationKey))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.dim_soul.dormant")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.dim_soul.awaken",
                        Component.translatable(awakenedSoul.get().getDescriptionId()))
                .withStyle(ChatFormatting.AQUA));
    }
}
