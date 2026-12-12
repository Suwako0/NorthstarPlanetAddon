package com.suwako.northstarplanetaddon.moon.registry;

import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

import java.util.function.Supplier;

/**
 * 月华木船的 {@code Boat.Type} 枚举扩展。
 *
 * <p>原版 {@code Boat.Type} 是一个普通枚举；NeoForge 把它改成了可扩展枚举
 * （{@code IExtensibleEnum} + {@code @NamedEnum(1)} + {@code @NetworkedEnum(CLIENTBOUND)}），
 * 模组通过 {@code META-INF/enumextensions.json} 声明新常量，运行时由
 * {@code RuntimeEnumExtender} 往枚举的 {@code <clinit>} 里插字节码。</p>
 *
 * <p>走这条路而不是自己写 {@code Boat} 子类，是因为原版的拾取 / 掉落 / 撞击碎裂 /
 * 渲染器 / 模型层全部按 {@code Boat.Type} 分发，扩展枚举能一字不改地继承这些行为。</p>
 *
 * <p><b>本类必须保持独立、不要在这里放别的静态字段。</b>枚举常量被插入到
 * {@code Boat.Type.<clinit>} 里，届时会 {@code GETSTATIC} 本类字段，从而在本类初始化期间
 * 触发 {@code Boat.Type} 初始化 —— 把无关的模组类塞进来会造成过早加载甚至循环初始化。
 * 字段值本身只用 lambda 引用 {@link NMABlocks} / {@link NMAItems}，lambda 体在被调用前不会
 * 触发那两个类的初始化。</p>
 *
 * <p>参数顺序必须与 JSON 里的构造器描述符一致（不含枚举合成的 {@code String name, int ordinal}）：
 * <ol start="0">
 *   <li>{@code Supplier<Block>} planks —— 摔碎时掉落的方块</li>
 *   <li>{@code String} name —— {@code @NamedEnum(1)}，必须以模组 ID 为前缀</li>
 *   <li>{@code Supplier<Item>} boatItem —— 普通船被拾取时掉落的物品</li>
 *   <li>{@code Supplier<Item>} chestBoatItem —— 箱子船被拾取时掉落的物品</li>
 *   <li>{@code Supplier<Item>} stickItem —— 摔碎时掉落的木棍</li>
 *   <li>{@code boolean} raft —— 是否为竹筏式的筏子</li>
 * </ol>
 */
public final class NMABoatTypes {

    /**
     * 枚举常量的参数来源。{@code RuntimeEnumExtender} 会读取这个静态字段，
     * 逐个 {@code getParameter(idx)} 后 {@code unbox} 成构造器需要的类型。
     * <p>
     * 月华木运输船已经删除，所以 {@code chestBoatItem} 只能回退到原版的橡木运输船。
     * {@code ChestBoat.getDropItem()} 的 {@code default} 分支会直接调用这个 supplier，
     * 传 {@code null} 会在拾取 / 摔碎时抛 NPE，因此必须给一个真实存在的物品。
     * 正常游戏流程里已经拿不到月华木运输船，只有 {@code /summon} 手动指定类型才会走到这里。
     */
    public static final EnumProxy<Boat.Type> MOONLIGHT = new EnumProxy<>(
            Boat.Type.class,
            (Supplier<Block>) () -> NMABlocks.MOONLIGHT_PLANKS.get(),
            NMAWoodTypes.NAME,
            (Supplier<Item>) () -> NMAItems.MOONLIGHT_BOAT.get(),
            (Supplier<Item>) () -> Items.OAK_CHEST_BOAT,
            (Supplier<Item>) () -> Items.STICK,
            false);

    private NMABoatTypes() {
    }
}
