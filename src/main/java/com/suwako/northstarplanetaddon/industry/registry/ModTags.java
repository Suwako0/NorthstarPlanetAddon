package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * 工业线的标签键。
 *
 * <p>宇宙合金工具 {@code getIncorrectBlocksForDrops()} 返回「本模组空标签」
 * （{@code #northstar_planet_addon:incorrect_for_cosmic_alloy_tool}）——空即什么都能挖，
 * 等价于等级 5 &gt; 下界合金 4。</p>
 */
public final class ModTags {

    private ModTags() {
    }

    public static final class Blocks {

        public static final TagKey<Block> INCORRECT_FOR_COSMIC_ALLOY_TOOL =
                TagKey.create(Registries.BLOCK, IndustryModule.id("incorrect_for_cosmic_alloy_tool"));

        private Blocks() {
        }
    }
}
