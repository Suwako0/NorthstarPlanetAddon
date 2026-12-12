package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.CentrifugeStatus;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * 钛离心机界面：输入槽 + 输出槽 + 进度 / 转速 / 罐内流体 / 状态文案。
 *
 * <p>槽位（索引顺序即 {@link #quickMoveStack} 的分支依据）：</p>
 * <ul>
 *   <li>0 = 输入槽（{@code SlotItemHandler} 走方块实体的输入 {@code ItemStackHandler}，
 *       所以只有「有离心配方的物品」放得进去）；</li>
 *   <li>1 = 输出槽（同一套 handler，但 {@code isItemValid=false}，玩家只能拿不能放）；</li>
 *   <li>2..37 = 玩家背包（27 格主背包 + 9 格快捷栏）。</li>
 * </ul>
 *
 * <p>数值同步沿用 {@link VacuumPumpMenu} 的做法：{@code addDataSlots} + 服务端读方块实体。
 * 进度需要每 tick 变，所以走 {@code ContainerData}（原版每 tick 只推送变化的值），
 * 而不是让方块实体每 tick {@code sendData()} 广播整台机器。</p>
 */
public class TitaniumCentrifugeMenu extends AbstractContainerMenu {

    /** 槽位索引。 */
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int PLAYER_INV_START = 2;
    public static final int PLAYER_INV_END = PLAYER_INV_START + 36;

    /** 数据槽索引（与 {@link #read} 一一对应）。 */
    public static final int DATA_PROGRESS = 0;
    public static final int DATA_PROCESSING_TIME = 1;
    public static final int DATA_STATUS = 2;
    /**
     * 罐内液体量与容量各占<b>两个</b>数据槽（高 16 位 + 低 16 位）。
     *
     * <p>原版 {@code AbstractContainerMenu#addDataSlots} 的网络同步用的是 {@code short}：
     * 单个槽最大只能到 32767（无符号 65535）。罐容量可配到 64000 mB、液体量也可能超过 32767，
     * 单槽同步会被截断成负数/错值，界面显示就乱了。这里拆成两半，支持到 65535×65535。</p>
     */
    public static final int DATA_TANK_LOW = 3;
    public static final int DATA_TANK_HIGH = 4;
    public static final int DATA_TANK_CAPACITY_LOW = 5;
    public static final int DATA_TANK_CAPACITY_HIGH = 6;
    public static final int DATA_SOLID_COUNT = 7;
    public static final int DATA_SPEED = 8;
    public static final int DATA_HAS_RECIPE = 9;
    public static final int DATA_REQUIRES_VACUUM = 10;
    public static final int DATA_COUNT = 11;

    /** 机器槽位在界面里的坐标（相对面板左上角，与 TitaniumCentrifugeScreen 保持一致）。 */
    private static final int INPUT_X = 100;
    private static final int INPUT_Y = 16;
    private static final int OUTPUT_X = 140;
    private static final int OUTPUT_Y = 16;

    private final BlockPos pos;
    private final Inventory inventory;
    private final ContainerData data;

    public TitaniumCentrifugeMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public TitaniumCentrifugeMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.TITANIUM_CENTRIFUGE.get(), containerId);
        this.pos = pos;
        this.inventory = inventory;

        TitaniumCentrifugeBlockEntity centrifuge = blockEntity(inventory);
        // 客户端在方块实体还没收到同步包时也要能把界面开出来：用空 handler 顶一下（界面很快会被同步覆盖）。
        IItemHandler inputHandler = centrifuge != null ? centrifuge.inputInv() : new ItemStackHandler(1);
        IItemHandler outputHandler = centrifuge != null ? centrifuge.outputInv() : new ItemStackHandler(1);

        addSlot(new SlotItemHandler(inputHandler, 0, INPUT_X, INPUT_Y));
        addSlot(new SlotItemHandler(outputHandler, 0, OUTPUT_X, OUTPUT_Y));

        // 玩家背包：3×9 主背包 + 1×9 快捷栏（坐标与原版箱子界面一致）。
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }

        this.data = new ContainerData() {
            private final int[] values = new int[DATA_COUNT];

            @Override
            public int get(int index) {
                // 服务端读方块实体（权威值），客户端读推送过来的值（原版 DataSlot 语义）。
                if (!TitaniumCentrifugeMenu.this.inventory.player.level().isClientSide()) {
                    TitaniumCentrifugeBlockEntity server = blockEntity(TitaniumCentrifugeMenu.this.inventory);
                    if (server != null) {
                        return read(server, index);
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

    private TitaniumCentrifugeBlockEntity blockEntity(Inventory inventory) {
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        return blockEntity instanceof TitaniumCentrifugeBlockEntity centrifuge ? centrifuge : null;
    }

    private static int read(TitaniumCentrifugeBlockEntity centrifuge, int index) {
        return switch (index) {
            case DATA_PROGRESS -> centrifuge.progress();
            case DATA_PROCESSING_TIME -> centrifuge.processingTime();
            case DATA_STATUS -> centrifuge.status().ordinal();
            case DATA_TANK_LOW -> centrifuge.outputTank().getFluidAmount() & 0xFFFF;
            case DATA_TANK_HIGH -> (centrifuge.outputTank().getFluidAmount() >>> 16) & 0xFFFF;
            case DATA_TANK_CAPACITY_LOW -> centrifuge.outputTank().getCapacity() & 0xFFFF;
            case DATA_TANK_CAPACITY_HIGH -> (centrifuge.outputTank().getCapacity() >>> 16) & 0xFFFF;
            case DATA_SOLID_COUNT -> centrifuge.outputInv().getStackInSlot(0).getCount();
            case DATA_SPEED -> Math.round(centrifuge.getSpeed());
            case DATA_HAS_RECIPE -> centrifuge.hasRecipe() ? 1 : 0;
            case DATA_REQUIRES_VACUUM -> centrifuge.requiresVacuumRecipe() ? 1 : 0;
            default -> 0;
        };
    }

    public BlockPos pos() {
        return pos;
    }

    public int progress() {
        return data.get(DATA_PROGRESS);
    }

    public int processingTime() {
        return data.get(DATA_PROCESSING_TIME);
    }

    /** 加工进度（0..1），处理时间为 0 时返回 0。 */
    public float progressFraction() {
        int total = processingTime();
        if (total <= 0) {
            return 0.0F;
        }
        return Math.min(1.0F, Math.max(0.0F, progress() / (float) total));
    }

    public CentrifugeStatus status() {
        return CentrifugeStatus.byOrdinal(data.get(DATA_STATUS));
    }

    /** 罐内液体量（由高低 16 位拼回，见 {@link #DATA_TANK_LOW} 的说明）。 */
    public int tankAmount() {
        return (data.get(DATA_TANK_LOW) & 0xFFFF) | ((data.get(DATA_TANK_HIGH) & 0xFFFF) << 16);
    }

    /** 罐容量（同样高低 16 位拼接，支持到 64000 mB）。 */
    public int tankCapacity() {
        return Math.max(0, (data.get(DATA_TANK_CAPACITY_LOW) & 0xFFFF)
                | ((data.get(DATA_TANK_CAPACITY_HIGH) & 0xFFFF) << 16));
    }

    public int solidCount() {
        return data.get(DATA_SOLID_COUNT);
    }

    public int speed() {
        return data.get(DATA_SPEED);
    }

    public boolean hasRecipe() {
        return data.get(DATA_HAS_RECIPE) != 0;
    }

    public boolean requiresVacuum() {
        return data.get(DATA_REQUIRES_VACUUM) != 0;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return player.level().getBlockEntity(pos) instanceof TitaniumCentrifugeBlockEntity;
    }

    /**
     * Shift 点击搬运：输出槽 → 背包；输入槽 → 背包；背包 → 输入槽（只有配方认得的物品能进去）。
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index == SLOT_OUTPUT) {
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (index == SLOT_INPUT) {
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveItemStackTo(stack, SLOT_INPUT, SLOT_INPUT + 1, false)) {
                return ItemStack.EMPTY;
            }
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
