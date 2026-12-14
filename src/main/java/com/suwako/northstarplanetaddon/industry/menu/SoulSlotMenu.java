package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloyGear;
import com.suwako.northstarplanetaddon.industry.item.SoulItem;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 宇宙合金装备的魂灵插槽界面。
 *
 * <p>只做两件事：</p>
 * <ul>
 *   <li>槽位 0 = 魂灵槽（{@link SoulSlot}，读写装备上的 {@code ModComponents.SOUL}）；</li>
 *   <li>槽位 1..36 = 玩家背包（3×9 主背包 + 9 格快捷栏），用于把魂灵从背包放进 / 取出。</li>
 * </ul>
 *
 * <p>装备本身不进菜单，只记录它在玩家背包里的下标（由打开界面时的交互手决定：
 * 主手 = 快捷栏选中格，副手 = 40）。每次读写都从背包里取当前栈，
 * 装备被挪到别处时 {@link #stillValid} 会让界面自动关闭，不会出现「对着旧副本镶嵌」。</p>
 */
public class SoulSlotMenu extends AbstractContainerMenu {

    /** 槽位下标。 */
    public static final int SLOT_SOUL = 0;
    public static final int PLAYER_INV_START = 1;
    public static final int PLAYER_INV_END = PLAYER_INV_START + 36;

    /** 魂灵槽在界面里的坐标（相对面板左上角），与 {@code SoulSlotScreen} 保持一致。 */
    public static final int SOUL_SLOT_X = 100;
    public static final int SOUL_SLOT_Y = 28;
    /** 玩家背包（3×9）与快捷栏坐标，与原版箱子界面一致。 */
    public static final int INV_X = 8;
    public static final int INV_Y = 100;
    public static final int HOTBAR_Y = 158;

    private final Inventory inventory;
    /** 装备在玩家背包（{@code Inventory#getContainerSize()} 范围内）中的下标。 */
    private final int armorInventoryIndex;

    public SoulSlotMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readVarInt());
    }

    public SoulSlotMenu(int containerId, Inventory inventory, int armorInventoryIndex) {
        super(ModMenus.SOUL_SLOT.get(), containerId);
        this.inventory = inventory;
        this.armorInventoryIndex = armorInventoryIndex;

        this.addSlot(new SoulSlot(this::armorStack, inventory::setChanged, SOUL_SLOT_X, SOUL_SLOT_Y));

        // 玩家背包：3×9 主背包 + 1×9 快捷栏。
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    /** 被镶嵌的装备栈（背包里那个位置当前实际放着的物品；不在 / 被换走时为 {@link ItemStack#EMPTY}）。 */
    public ItemStack armorStack() {
        if (armorInventoryIndex < 0 || armorInventoryIndex >= this.inventory.getContainerSize()) {
            return ItemStack.EMPTY;
        }
        return this.inventory.getItem(armorInventoryIndex);
    }

    /** 界面左侧的装备预览（副本，仅供渲染）。 */
    public ItemStack armorPreview() {
        return armorStack().copy();
    }

    public int armorInventoryIndex() {
        return armorInventoryIndex;
    }

    @Override
    public boolean stillValid(Player player) {
        return CosmicAlloyGear.isArmor(armorStack());
    }

    /**
     * Shift 点击搬运：魂灵槽 → 玩家背包；背包里的魂灵 → 魂灵槽；其余物品只在背包内挪动。
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index == SLOT_SOUL) {
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof SoulItem && !this.slots.get(SLOT_SOUL).hasItem()) {
            if (!this.moveItemStackTo(stack, SLOT_SOUL, SLOT_SOUL + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 普通物品 / 插槽已满时的魂灵：这里没有别的容器可去，Shift 点击不做任何事。
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }
}
