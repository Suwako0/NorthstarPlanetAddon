package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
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

        /** 轨道发射井 3×3×3 井壁建材标签（基座层 8 格 + 上面两层井壁外圈 8 格）。 */
        public static final TagKey<Block> SILO_CASING =
                TagKey.create(Registries.BLOCK, IndustryModule.id("silo_casing"));

        private Blocks() {
        }
    }

    public static final class Items {

        /** 轨道穿甲弹头的制导核心材料标签（日冕鳞 / 星核碎片 / 沙螳螂颚）。 */
        public static final TagKey<Item> ORBITAL_ROD_CORES =
                TagKey.create(Registries.ITEM, IndustryModule.id("orbital_rod_cores"));

        /** 可送入轨道发射井的轨道载荷物品标签（本期：穿甲弹头 + 照明弹）。 */
        public static final TagKey<Item> ORBITAL_PAYLOADS =
                TagKey.create(Registries.ITEM, IndustryModule.id("orbital_payloads"));

        private Items() {
        }
    }
}
