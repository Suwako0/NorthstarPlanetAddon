package com.suwako.northstarplanetaddon.common;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * 对 Northstar Redux 本体物品 / 方块的运行期引用。
 *
 * <p>本项目不编译依赖 Northstar（{@code libs/} 里的 jar 只是运行期 link），所以不能直接
 * {@code import} 它的类。统一在这里按注册名查表，并为缺失情况返回空气 —— 这样即便对方改 id
 * 也只丢功能，不会崩服务端。不要在静态初始化阶段调用：那时注册表还没 freeze。</p>
 */
public final class ModRefs {

    /** 北极星的火星草莓（本模组原来的 {@code mars_strawberry} 已删除，统一用这个）。 */
    public static Item martianStrawberry() {
        return item("northstar:martian_strawberry");
    }

    /** 北极星的钨板（本模组原来的 {@code tungsten_plate} 已删除，统一用这个）。 */
    public static Item tungstenSheet() {
        return item("northstar:tungsten_sheet");
    }

    /** 北极星的钨块（本模组原来的 {@code tungsten_block} 已删除，统一用这个）。 */
    public static Block tungstenBlock() {
        return block("northstar:tungsten_block");
    }

    public static Item item(String id) {
        Item found = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return found == null ? Items.AIR : found;
    }

    public static Block block(String id) {
        Block found = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        return found == null ? Blocks.AIR : found;
    }

    private ModRefs() {
    }
}
