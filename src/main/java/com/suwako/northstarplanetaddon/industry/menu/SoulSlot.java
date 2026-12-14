package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloyGear;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.item.SoulItem;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/**
 * 宇宙合金装备的「魂灵插槽」：一个不存在的容器格，读写都直接落在装备物品的
 * 魂灵数据组件上（经 {@link CosmicAlloySouls} 转成物品栈）。
 *
 * <p>为什么不用方块实体 / 外部容器：装备可能在背包、箱子、装备栏甚至掉落物里，
 * 把魂灵写进装备自己的组件，数据就永远跟着装备走，详情 tooltip 也能在任何地方读到。</p>
 *
 * <p>槽位语义：</p>
 * <ul>
 *   <li>只接受 {@link SoulItem}，且槽里已有魂灵时不能再放第二个（{@code maxStackSize = 1}）；</li>
     *   <li>{@link #getItem()} 每次按组件里的注册名新建物品栈，外部不能绕过 {@link #set} 偷改装备；</li>
 *   <li>{@link #set} / {@link #remove} 会写回装备组件并通知背包变脏（触发保存与同步）。</li>
 * </ul>
 */
public class SoulSlot extends Slot {

    /** 提供被镶嵌的装备栈（按本次读取，装备被挪走 / 替换后自然读到新值）。 */
    private final Supplier<ItemStack> armorSupplier;
    /** 组件变化后的通知（背包置脏）。 */
    private final Runnable onChanged;

    public SoulSlot(Supplier<ItemStack> armorSupplier, Runnable onChanged, int x, int y) {
        // 父类要求一个 Container；这里只是占位，所有读写都被下面的覆写拦下。
        super(new SimpleContainer(1), 0, x, y);
        this.armorSupplier = armorSupplier;
        this.onChanged = onChanged;
    }

    private ItemStack armor() {
        return armorSupplier.get();
    }

    @Override
    public ItemStack getItem() {
        ItemStack armor = armor();
        if (!CosmicAlloyGear.isArmor(armor)) {
            return ItemStack.EMPTY;
        }
        return CosmicAlloySouls.soulOf(armor);
    }

    @Override
    public boolean hasItem() {
        return !getItem().isEmpty();
    }

    @Override
    public void set(ItemStack stack) {
        ItemStack armor = armor();
        if (!CosmicAlloyGear.isArmor(armor)) {
            return;
        }
        // 魂灵不可堆叠进插槽：永远只保留 1 个；空栈 = 清空。
        CosmicAlloySouls.setSoul(armor, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        setChanged();
    }

    @Override
    public void setByPlayer(ItemStack stack) {
        set(stack);
    }

    @Override
    public void setByPlayer(ItemStack stack, ItemStack oldStack) {
        set(stack);
    }

    @Override
    public ItemStack remove(int amount) {
        ItemStack current = getItem();
        if (current.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = current.copyWithCount(Math.min(amount, current.getCount()));
        ItemStack remaining = current.copy();
        remaining.shrink(taken.getCount());
        set(remaining);
        return taken;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return stack.getItem() instanceof SoulItem && getItem().isEmpty();
    }

    @Override
    public boolean mayPickup(Player player) {
        return true;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return 1;
    }

    @Override
    public void setChanged() {
        onChanged.run();
    }

    @Override
    public boolean isSameInventory(Slot other) {
        // 每个魂灵插槽都绑定在各自的装备栈上，彼此不是同一个容器。
        return other == this;
    }
}
