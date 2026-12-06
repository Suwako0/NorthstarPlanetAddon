package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * 火箭装卸平台界面：9 格缓存 + 玩家背包。
 *
 * <p>9 格缓存双向开放：玩家可以直接放/取，漏斗与管道也通过方块实体的物品能力进出，
 * 所以界面里只是同一套 {@code ItemStackHandler} 的投影。</p>
 *
 * <p><b>界面上的文字（模式 / 等待 / 绑定 / 进度）全部来自
 * {@code RocketLoadingPlatformStatusPayload} 快照，不走 {@code ContainerData}。</b>
 * 槽位内容由原版槽位同步机制负责，两者互不干扰。</p>
 */
public class RocketLoadingPlatformMenu extends AbstractContainerMenu {

    /** 缓存 9 格（索引 0..8）。 */
    public static final int SLOT_CACHE_START = 0;
    public static final int SLOT_CACHE_END = SLOT_CACHE_START + RocketLoadingPlatformBlockEntity.CACHE_SIZE;
    public static final int PLAYER_INV_START = SLOT_CACHE_END;
    public static final int PLAYER_INV_END = PLAYER_INV_START + 36;

    /**
     * 槽位坐标（相对面板左上角），与 Screen 的底框一一对应。
     *
     * <p>面板 200×230 的竖向预算（自上而下，互不重叠）：</p>
     * <pre>
     *   5–14    标题
     *   16–32   模式按钮行
     *   34–50   等待/刷新按钮行
     *   54–103  五行状态文字（每行 10px）
     *   104–107 进度条
     *   110–119 「物品缓存」标签
     *   120–138 缓存 9 格
     *   142–151 「背包」标签
     *   152–206 背包 3×9
     *   210–228 快捷栏
     * </pre>
     */
    public static final int CACHE_X = 8;
    public static final int CACHE_Y = 120;
    public static final int CACHE_STEP = 18;
    public static final int CACHE_LABEL_Y = CACHE_Y - 10;

    public static final int INV_X = 8;
    public static final int INV_Y = 152;
    public static final int INV_LABEL_Y = INV_Y - 10;

    public static final int HOTBAR_Y = 210;

    private final BlockPos pos;

    public RocketLoadingPlatformMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public RocketLoadingPlatformMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.ROCKET_LOADING_PLATFORM.get(), containerId);
        this.pos = pos;

        RocketLoadingPlatformBlockEntity platform = blockEntity(inventory);
        // 客户端在方块实体同步包到达前也能开界面：用空 handler 顶一下，随后被同步覆盖。
        IItemHandler cache = platform != null
                ? platform.cache()
                : new ItemStackHandler(RocketLoadingPlatformBlockEntity.CACHE_SIZE);

        for (int i = 0; i < RocketLoadingPlatformBlockEntity.CACHE_SIZE; i++) {
            addSlot(new SlotItemHandler(cache, i, CACHE_X + i * CACHE_STEP, CACHE_Y));
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    /** 方块坐标（与其它工业菜单保持一致，界面/服务端都用它定位方块实体）。 */
    public BlockPos pos() {
        return pos;
    }

    private RocketLoadingPlatformBlockEntity blockEntity(Inventory inventory) {
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        return blockEntity instanceof RocketLoadingPlatformBlockEntity platform ? platform : null;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D * 64.0D) {
            return false;
        }
        return player.level().getBlockEntity(pos) instanceof RocketLoadingPlatformBlockEntity;
    }

    /** Shift 点击：缓存 ↔ 背包互搬。 */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index < PLAYER_INV_START) {
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, SLOT_CACHE_START, SLOT_CACHE_END, false)) {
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
