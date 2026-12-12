package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 真空装置界面：转速 / 空间大小 / 状态 / 开关。
 *
 * <p>没有物品槽；数值通过 {@code addDataSlots} 同步（服务端读方块实体，客户端读数据槽 / 客户端方块实体）。
 * 开关按钮走 {@code ServerboundContainerButtonClickPacket → clickMenuButton}，不新增网络包。</p>
 */
public class VacuumPumpMenu extends AbstractContainerMenu {

    /** 按钮 id：翻转开关。 */
    public static final int BUTTON_TOGGLE = 0;

    /** 数据槽索引（与 {@link #read} 一一对应）。 */
    public static final int DATA_STATUS = 0;
    public static final int DATA_SPACE = 1;
    public static final int DATA_SPEED = 2;
    public static final int DATA_ENABLED = 3;
    /** 当前转速对应的空间上限（格）。 */
    public static final int DATA_CAPACITY = 4;
    /** 本机档位单独的上限（不含同空间其它装置的叠加）。 */
    public static final int DATA_BASE_CAPACITY = 5;
    public static final int DATA_COUNT = 6;

    private final BlockPos pos;
    private final ContainerData data;

    public VacuumPumpMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public VacuumPumpMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.VACUUM_PUMP.get(), containerId);
        this.pos = pos;
        this.data = new ContainerData() {
            private final int[] values = new int[DATA_COUNT];

            @Override
            public int get(int index) {
                // 服务端读方块实体（权威值），客户端读推送过来的数据槽（原版 DataSlot 语义）。
                // 客户端直接读方块实体的字段是错的：那些字段只有 sendData() 才会同步，
                // 而本机每 tick 显示的状态/空间/容量并不全部在同步包里，读出来是上一次的旧值。
                if (!inventory.player.level().isClientSide()) {
                    BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
                    if (blockEntity instanceof VacuumPumpBlockEntity pump) {
                        return read(pump, index);
                    }
                }
                return index >= 0 && index < values.length ? values[index] : 0;
            }

            @Override
            public void set(int index, int value) {
                if (index >= 0 && index < values.length) {
                    values[index] = value;
                }
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
        addDataSlots(this.data);
    }

    private static int read(VacuumPumpBlockEntity pump, int index) {
        return switch (index) {
            case DATA_STATUS -> pump.status().ordinal();
            case DATA_SPACE -> pump.spaceSize();
            case DATA_SPEED -> Math.round(pump.getSpeed());
            case DATA_ENABLED -> pump.isEnabled() ? 1 : 0;
            case DATA_CAPACITY -> pump.currentCapacity();
            case DATA_BASE_CAPACITY -> pump.baseCapacity();
            default -> 0;
        };
    }

    public BlockPos pos() {
        return pos;
    }

    public VacuumStatus status() {
        VacuumStatus[] values = VacuumStatus.values();
        int ordinal = data.get(DATA_STATUS);
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : VacuumStatus.OFF;
    }

    public int spaceSize() {
        return data.get(DATA_SPACE);
    }

    public int speed() {
        return data.get(DATA_SPEED);
    }

    /** 当前转速对应的空间上限（格），含同密闭空间其它装置的叠加。 */
    public int capacity() {
        return data.get(DATA_CAPACITY);
    }

    /** 本机档位单独的上限（不含叠加）。 */
    public int baseCapacity() {
        return data.get(DATA_BASE_CAPACITY);
    }

    public boolean enabled() {
        return data.get(DATA_ENABLED) != 0;
    }

    /** 开关按钮：{@code buttonId == 0} 时翻转开关。 */
    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId != BUTTON_TOGGLE) {
            return false;
        }
        if (!stillValid(player)) {
            return false;
        }
        if (!(player.level().getBlockEntity(pos) instanceof VacuumPumpBlockEntity pump)) {
            return false;
        }
        pump.toggleEnabled();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return player.level().getBlockEntity(pos) instanceof VacuumPumpBlockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
