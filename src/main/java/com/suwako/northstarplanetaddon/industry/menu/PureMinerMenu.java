package com.suwako.northstarplanetaddon.industry.menu;

import com.suwako.northstarplanetaddon.industry.blockentity.PureMinerBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.MinerStatus;
import com.suwako.northstarplanetaddon.industry.miner.DrillBitItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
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
 * 纯净集矿器界面：钻头槽 + 3 格缓存 + 转速 / 状态 / 钻头耐久 / 进度。
 *
 * <p>槽位（索引顺序即 {@link #quickMoveStack} 的分支依据）：</p>
 * <ul>
 *   <li>0 = 钻头槽（{@code SlotItemHandler} 走方块实体的钻头 {@code ItemStackHandler}，
 *       所以只有钻头放得进去，且槽里已有钻头时放不进第二把）；</li>
 *   <li>1–3 = 输出缓存（同一套 handler，但 {@code isItemValid=false}，玩家只能拿不能放）；</li>
 *   <li>4..39 = 玩家背包（27 格主背包 + 9 格快捷栏）。</li>
 * </ul>
 *
 * <p>数值同步沿用 {@link TitaniumCentrifugeMenu} 的做法：{@code addDataSlots} +
 * 服务端读方块实体（进度每 tick 变，走 {@code ContainerData}，不让方块实体每 tick
 * {@code sendData()} 广播整台机器）。</p>
 */
public class PureMinerMenu extends AbstractContainerMenu {

    /** 槽位索引。 */
    public static final int SLOT_DRILL = 0;
    public static final int SLOT_CACHE_START = 1;
    public static final int SLOT_CACHE_END = SLOT_CACHE_START + PureMinerBlockEntity.CACHE_SIZE;
    public static final int PLAYER_INV_START = SLOT_CACHE_END;
    public static final int PLAYER_INV_END = PLAYER_INV_START + 36;

    /** 数据槽索引（与 {@link #read} 一一对应）。 */
    public static final int DATA_PROGRESS = 0;
    public static final int DATA_INTERVAL = 1;
    public static final int DATA_STATUS = 2;
    public static final int DATA_SPEED = 3;
    public static final int DATA_DRILL_DAMAGE = 4;
    public static final int DATA_DRILL_MAX_DAMAGE = 5;
    public static final int DATA_DRILL_TIER = 6;
    public static final int DATA_COUNT = 7;

    /** 机器槽位在界面里的坐标（相对面板左上角），与 {@code PureMinerScreen} 的底框一一对应。 */
    private static final int DRILL_X = 100;
    private static final int DRILL_Y = 16;
    private static final int CACHE_X = 100;
    private static final int CACHE_Y = 53;
    private static final int CACHE_STEP = 20;

    private final BlockPos pos;
    private final Inventory inventory;
    private final ContainerData data;

    public PureMinerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    public PureMinerMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(ModMenus.PURE_MINER.get(), containerId);
        this.pos = pos;
        this.inventory = inventory;

        PureMinerBlockEntity miner = blockEntity(inventory);
        // 客户端在方块实体还没收到同步包时也要能把界面开出来：用空 handler 顶一下（随后会被同步覆盖）。
        IItemHandler drillHandler = miner != null ? miner.drillInv() : new ItemStackHandler(1);
        IItemHandler cacheHandler = miner != null ? miner.cacheInv() : new ItemStackHandler(PureMinerBlockEntity.CACHE_SIZE);

        addSlot(new SlotItemHandler(drillHandler, 0, DRILL_X, DRILL_Y));
        for (int i = 0; i < PureMinerBlockEntity.CACHE_SIZE; i++) {
            addSlot(new SlotItemHandler(cacheHandler, i, CACHE_X + i * CACHE_STEP, CACHE_Y));
        }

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
                if (!PureMinerMenu.this.inventory.player.level().isClientSide()) {
                    PureMinerBlockEntity server = blockEntity(PureMinerMenu.this.inventory);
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

    private PureMinerBlockEntity blockEntity(Inventory inventory) {
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        return blockEntity instanceof PureMinerBlockEntity miner ? miner : null;
    }

    private static int read(PureMinerBlockEntity miner, int index) {
        return switch (index) {
            case DATA_PROGRESS -> miner.progress();
            case DATA_INTERVAL -> miner.intervalTicks();
            case DATA_STATUS -> miner.status().ordinal();
            case DATA_SPEED -> Math.round(miner.getSpeed());
            case DATA_DRILL_DAMAGE -> miner.drillDamage();
            case DATA_DRILL_MAX_DAMAGE -> miner.drillMaxDamage();
            case DATA_DRILL_TIER -> miner.drillStack().getItem() instanceof DrillBitItem bit
                    ? bit.tier().ordinal()
                    : -1;
            default -> 0;
        };
    }

    public BlockPos pos() {
        return pos;
    }

    public int progress() {
        return data.get(DATA_PROGRESS);
    }

    public int intervalTicks() {
        return data.get(DATA_INTERVAL);
    }

    /** 采矿进度（0..1）；不工作时（间隔 0）返回 0。 */
    public float progressFraction() {
        int total = intervalTicks();
        if (total <= 0) {
            return 0.0F;
        }
        return Math.min(1.0F, Math.max(0.0F, progress() / (float) total));
    }

    public MinerStatus status() {
        return MinerStatus.byOrdinal(data.get(DATA_STATUS));
    }

    public int speed() {
        return data.get(DATA_SPEED);
    }

    public int drillDamage() {
        return Math.max(0, data.get(DATA_DRILL_DAMAGE));
    }

    public int drillMaxDamage() {
        return Math.max(0, data.get(DATA_DRILL_MAX_DAMAGE));
    }

    /** 钻头档位；-1 = 没有钻头。 */
    public int drillTierOrdinal() {
        return data.get(DATA_DRILL_TIER);
    }

    public DrillPoolTier drillTier() {
        int ordinal = drillTierOrdinal();
        DrillPoolTier[] values = DrillPoolTier.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }

    /** 钻头剩余耐久比例（0..1）；没有钻头返回 0。 */
    public float drillDurabilityFraction() {
        int max = drillMaxDamage();
        if (max <= 0) {
            return 0.0F;
        }
        return Math.min(1.0F, Math.max(0.0F, (max - drillDamage()) / (float) max));
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D * 64.0D) {
            return false;
        }
        return player.level().getBlockEntity(pos) instanceof PureMinerBlockEntity;
    }

    /**
     * Shift 点击搬运：机器槽（钻头 / 缓存）→ 背包；背包里的钻头 → 钻头槽。
     *
     * <p>背包里的其他物品不会进缓存 —— 缓存只能由采矿写入、由玩家或漏斗/动力臂取出。</p>
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index < PLAYER_INV_START) {
            // 机器槽 → 玩家背包
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof DrillBitItem) {
            // 背包里的钻头 → 钻头槽
            if (!this.moveItemStackTo(stack, SLOT_DRILL, SLOT_DRILL + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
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
