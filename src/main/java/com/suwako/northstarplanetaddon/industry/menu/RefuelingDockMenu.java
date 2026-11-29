package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * 加注接口界面。
 *
 * <p>没有物品槽：接口是纯流体设备，界面只做状态显示与绑定操作；
 * 所有数值通过 {@code ShuttleStatusPayload} 快照同步，服务端每 10 tick 推一次。</p>
 */
public class RefuelingDockMenu extends AbstractContainerMenu {

    private final BlockPos pos;

    public RefuelingDockMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public RefuelingDockMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.REFUELING_DOCK.get(), containerId);
        this.pos = pos;
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D * 64.0D) {
            return false;
        }
        return player.level().getBlockEntity(pos) instanceof RefuelingDockBlockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
