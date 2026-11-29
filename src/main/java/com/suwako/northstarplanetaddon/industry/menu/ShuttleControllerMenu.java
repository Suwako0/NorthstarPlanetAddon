package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * 自动航线控制器界面。
 *
 * <p>服务端校验：{@link #stillValid(Player)} 要求玩家仍在该方块附近且方块实体存在；
 * 每个操作还会在 {@code ShuttleControllerService} 里二次校验距离与航线状态。</p>
 */
public class ShuttleControllerMenu extends AbstractContainerMenu {

    private final BlockPos pos;

    public ShuttleControllerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public ShuttleControllerMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.SHUTTLE_CONTROLLER.get(), containerId);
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
        return player.level().getBlockEntity(pos) instanceof ShuttleControllerBlockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
