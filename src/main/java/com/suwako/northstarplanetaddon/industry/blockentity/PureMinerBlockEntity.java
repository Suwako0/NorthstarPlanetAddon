package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.ItemHelper;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.machine.MinerStatus;
import com.suwako.northstarplanetaddon.industry.miner.DrillBitItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import com.suwako.northstarplanetaddon.industry.miner.MinerPools;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;

import java.util.List;

/**
 * 纯净集矿器方块实体（需求 3.1.4 / 验收 4.4）。
 *
 * <p>契约（PLAN §2.5）：</p>
 * <ul>
 *   <li>钻头槽 1 格：只接受 {@link DrillBitItem}，<b>槽内已有物品时直接返回原栈</b>
 *       （机械动力臂不允许覆盖钻头）；</li>
 *   <li>3 格缓存：每格只放一种物品，同种可堆叠；新矿物只能进空格；</li>
 *   <li>机械动力臂兼容只靠 {@code Capabilities.ItemHandler.BLOCK}，不另写臂逻辑。</li>
 * </ul>
 *
 * <p>采矿前置条件（全部满足才采矿，需求 3.1.4「工作规则」1/2/3/9）：</p>
 * <ol>
 *   <li>{@link VacuumApi#isVacuum} 成立；</li>
 *   <li>下方一格是完整方块（上表面实心，见 {@link #hasGround()});</li>
 *   <li>{@code |getSpeed()| >= 16}（低于 16 RPM 定义为「不工作」）;</li>
 *   <li>钻头槽有未损坏的钻头；</li>
 *   <li>本次抽到的产物能存进 3 格缓存。</li>
 * </ol>
 *
 * <p>整个采矿循环只在服务端执行：客户端不扣耐久、不决定产出（需求 3.1.4「钻头规则」8）。</p>
 */
public class PureMinerBlockEntity extends KineticBlockEntity implements IHaveGoggleInformation {

    /** 钻头槽在组合 handler 里的下标（= 槽 0）。 */
    public static final int DRILL_SLOT = 0;
    /** 缓存格数（需求：3 格，最多同时存 3 种不同矿物）。 */
    public static final int CACHE_SIZE = 3;
    /** 采矿间隔分档：|speed| 的下界 → 间隔 tick（需求 3.1.4「采矿速度」，PLAN §1.3）。 */
    private static final int INTERVAL_MIN_SPEED = 16;
    private static final int INTERVAL_16 = 200;
    private static final int INTERVAL_32 = 100;
    private static final int INTERVAL_64 = 50;
    private static final int INTERVAL_128 = 25;
    private static final int INTERVAL_256 = 12;

    /**
     * 钻头槽：1 格，只收 {@link DrillBitItem}。
     *
     * <p>{@code insertItem} 在槽内已有物品时原样返回 —— 这是动力臂「不覆盖、不重复填装」的
     * 唯一实现点（PLAN §4.5 已核实：动力臂插入走 {@code ItemHandlerHelper.insertItem}，
     * 会遍历槽位并尊重 {@code isItemValid}）。</p>
     */
    private final ItemStackHandler drillInv = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof DrillBitItem;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            // 动力臂不覆盖：槽里已经有钻头（含耐久未耗尽的旧钻头）时整栈退回。
            if (!getStackInSlot(slot).isEmpty()) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sendData();
        }
    };

    /**
     * 输出缓存：3 格，每格一种物品。
     *
     * <p>{@code isItemValid} 恒 false —— 外部（漏斗 / 动力臂 / 管道）只能抽取、不能插入；
     * 采矿产物由 {@link #storeProduct} 直接写槽位（需求 3.1.4「工作规则」10）。</p>
     */
    private final ItemStackHandler cacheInv = new ItemStackHandler(CACHE_SIZE) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }

        @Override
        protected void onContentsChanged(int slot) {
            // 缓存被抽走 / 内部写入后重新评估：解除「缓存满」造成的暂停。
            blockedByFullCache = false;
            setChanged();
            sendData();
        }
    };

    /**
     * 对外能力：槽 0 钻头槽（可插、<b>不可被外部抽出</b>），槽 1–3 缓存（只可抽）。
     *
     * <p>覆写 {@code extractItem} 只挡漏斗 / 动力臂 / 管道这类走 BlockCapability 的外部抽取，
     * 钻头仍可由 {@link #drillInv()} 插入（机械臂自动填装），玩家在 GUI 里也能手动拿回。
     * 采矿产物只从缓存槽走，所以接黄铜漏斗时不会误把钻头当产物抽走。</p>
     */
    private final IItemHandler combinedInv = new CombinedInvWrapper(drillInv, cacheInv) {
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == DRILL_SLOT ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }
    };

    /** 当前采矿进度（tick）。 */
    private int progress;

    /** 当前档位对应的采矿间隔（0 = 不工作），用于界面同步与变化检测。 */
    private int intervalTicks;

    private MinerStatus status = MinerStatus.NO_POWER;

    /**
     * 「抽到的产物进不了缓存」造成的暂停标记。
     *
     * <p>置位期间不再重复抽取（否则每 tick 重抽会让概率失真），只有缓存内容发生变化
     * （{@link #cacheInv} 的 {@code onContentsChanged}）后才会重新尝试。</p>
     */
    private boolean blockedByFullCache;

    public PureMinerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PURE_MINER.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
    }

    // ------------------------------------------------------------------ tick

    /** IBE 的默认 ticker（SmartBlockEntityTicker）走这里；服务端每 tick 再转发给 {@link #serverTick()}。 */
    @Override
    public void tick() {
        super.tick();
        if (level != null && !level.isClientSide) {
            serverTick();
        }
    }

    /** 服务端每 tick 调用（由 {@link #tick()} 转发）。 */
    public void serverTick() {
        if (level == null || level.isClientSide) {
            return;
        }
        int interval = intervalForSpeed();
        MinerStatus next;

        if (interval <= 0) {
            // 需求 3.1.4：低于 16 RPM「不工作」，间隔 0；此时也把进度归零。
            progress = 0;
            blockedByFullCache = false;
            next = MinerStatus.NO_POWER;
        } else if (!VacuumApi.isVacuumAround(level, worldPosition)) {
            // 前置条件 1：只在真空环境工作（真空装置覆盖区域 / 太空维度大气）。
            // 机器方块自己是实心的、永远不会被登记进真空区域，所以必须判「周围空气格」，
            // 不能拿自己的坐标去判（那正是「提示非真空但真空泵工作正常」的根因）。
            progress = 0;
            blockedByFullCache = false;
            next = MinerStatus.NOT_VACUUM;
        } else if (!hasGround()) {
            // 前置条件 2：下方一格必须是完整方块。
            progress = 0;
            blockedByFullCache = false;
            next = MinerStatus.NO_GROUND;
        } else if (!hasUsableDrill()) {
            // 前置条件 4：钻头槽必须有未损坏的钻头。
            progress = 0;
            blockedByFullCache = false;
            next = MinerStatus.NO_DRILL;
        } else if (blockedByFullCache) {
            // 前置条件 5 未满足：暂停，等缓存腾出空间（不扣耐久、不推进进度）。
            next = MinerStatus.OUTPUT_FULL;
        } else {
            next = MinerStatus.WORKING;
            progress++;
            if (progress >= interval) {
                MineResult result = mineOnce();
                if (result == MineResult.SUCCESS) {
                    progress = 0;
                } else if (result == MineResult.NO_SPACE) {
                    // 抽到的矿物存不进缓存：暂停，进度停在满值但不产出（需求规则 9）。
                    blockedByFullCache = true;
                    next = MinerStatus.OUTPUT_FULL;
                } else {
                    // 矿池为空（依赖物品全部缺失）：不产出、不扣耐久，下一 tick 再试。
                    progress = 0;
                }
            }
        }
        updateStatus(next, interval);
    }

    // ---------------------------------------------------------------- 转速

    /** {@code Math.abs(有效转速)} 向下取整到已达成档位（PLAN §1.3）。返回 0 表示不工作。 */
    public int intervalForSpeed() {
        float speed = Math.abs(getSpeed());
        if (speed < INTERVAL_MIN_SPEED) {
            return 0;
        }
        if (speed < 32.0F) {
            return INTERVAL_16;
        }
        if (speed < 64.0F) {
            return INTERVAL_32;
        }
        if (speed < 128.0F) {
            return INTERVAL_64;
        }
        if (speed < 256.0F) {
            return INTERVAL_128;
        }
        return INTERVAL_256;
    }

    // ---------------------------------------------------------------- 能力 / 访问

    public net.neoforged.neoforge.fluids.capability.IFluidHandler fluidHandler() {
        return null;
    }

    /**
     * 地面条件：下方一格的上表面实心。
     *
     * <p>用 {@code isFaceSturdy(level, below, Direction.UP)}（而不是 {@code isSolid()}）——
     * 需求说的是「下方一格必须为完整方块」，语义正是「站在它上面」，
     * 台阶 / 半砖这种上表面不实心的方块不算完整地面；同时它也能正确排除空气与流体。</p>
     */
    private boolean hasGround() {
        BlockPos below = worldPosition.below();
        BlockState belowState = level.getBlockState(below);
        return belowState.isFaceSturdy(level, below, Direction.UP);
    }

    /** 钻头槽里有钻头且耐久未耗尽。 */
    public boolean hasUsableDrill() {
        ItemStack drill = drillInv.getStackInSlot(DRILL_SLOT);
        if (!(drill.getItem() instanceof DrillBitItem)) {
            return false;
        }
        if (!drill.isDamageableItem()) {
            // 理论上不会发生（三件钻头都带耐久），保险起见视为可用。
            return true;
        }
        return drill.getDamageValue() < drill.getMaxDamage();
    }

    /** 当前钻头档位（决定矿池等级）；没有钻头时按低级处理（此时也不会采矿）。 */
    public DrillPoolTier drillTier() {
        ItemStack drill = drillInv.getStackInSlot(DRILL_SLOT);
        return drill.getItem() instanceof DrillBitItem bit ? bit.tier() : DrillPoolTier.LOW;
    }

    /**
     * 一次采矿：按维度 + 钻头档位抽 1 份产物 → 存入缓存 → 成功才扣 1 点钻头耐久。
     */
    private MineResult mineOnce() {
        ItemStack drill = drillInv.getStackInSlot(DRILL_SLOT);
        if (!(drill.getItem() instanceof DrillBitItem bit) || level == null) {
            return MineResult.NO_POOL;
        }
        ItemStack product = MinerPools.roll(level, bit.tier(), level.getRandom());
        if (product.isEmpty()) {
            // 矿池为空（依赖物品全部缺失）：不产出也不扣耐久。
            return MineResult.NO_POOL;
        }
        if (!storeProduct(product)) {
            return MineResult.NO_SPACE;
        }
        damageDrill(1);
        return MineResult.SUCCESS;
    }

    /** {@link #mineOnce()} 的结果。 */
    private enum MineResult {
        /** 产出成功（已扣 1 点钻头耐久）。 */
        SUCCESS,
        /** 抽到的产物存不进 3 格缓存 → 暂停，等缓存腾出空间。 */
        NO_SPACE,
        /** 该维度 + 档位的矿池为空（依赖物品全部缺失）→ 本次不产出也不扣耐久。 */
        NO_POOL
    }

    /**
     * 把一份产物存进 3 格缓存：同种先堆叠，其次进空槽。
     *
     * @return false = 三格都已放满不同矿物（该产物既不能堆叠也没有空格）
     */
    private boolean storeProduct(ItemStack product) {
        if (product.isEmpty()) {
            return false;
        }
        for (int slot = 0; slot < cacheInv.getSlots(); slot++) {
            ItemStack inSlot = cacheInv.getStackInSlot(slot);
            if (inSlot.isEmpty() || !ItemStack.isSameItemSameComponents(inSlot, product)) {
                continue;
            }
            int limit = Math.min(inSlot.getMaxStackSize(), cacheInv.getSlotLimit(slot));
            if (inSlot.getCount() + product.getCount() > limit) {
                continue;
            }
            ItemStack grown = inSlot.copy();
            grown.grow(product.getCount());
            cacheInv.setStackInSlot(slot, grown);
            return true;
        }
        for (int slot = 0; slot < cacheInv.getSlots(); slot++) {
            if (cacheInv.getStackInSlot(slot).isEmpty()) {
                ItemStack stored = product.copy();
                stored.setCount(Math.min(stored.getCount(), cacheInv.getSlotLimit(slot)));
                cacheInv.setStackInSlot(slot, stored);
                return true;
            }
        }
        return false;
    }

    /**
     * 扣钻头耐久；耐久归零时钻头损坏并消失（不产生掉落），槽位变空，动力臂可以再次填装。
     *
     * <p>用 {@code Damageable} 数据（原版耐久）而不是 {@code hurtAndBreak}：
     * 方块实体没有可用的 {@code LivingEntity} / {@code ServerLevel} 上下文，
     * 而且需求明确「耐久消耗由纯净集矿器控制」（需求 3.1.4「钻头规则」8）。</p>
     */
    private void damageDrill(int amount) {
        ItemStack drill = drillInv.getStackInSlot(DRILL_SLOT);
        if (drill.isEmpty()) {
            return;
        }
        if (!drill.isDamageableItem()) {
            return;
        }
        int nextDamage = drill.getDamageValue() + amount;
        if (nextDamage >= drill.getMaxDamage()) {
            drillInv.setStackInSlot(DRILL_SLOT, ItemStack.EMPTY);
        } else {
            ItemStack damaged = drill.copy();
            damaged.setDamageValue(nextDamage);
            drillInv.setStackInSlot(DRILL_SLOT, damaged);
        }
        setChanged();
        sendData();
    }

    /** 状态 / 间隔只在真的变化时才 {@code setChanged()+sendData()}（避免每 tick 广播整台机器）。 */
    private void updateStatus(MinerStatus next, int interval) {
        boolean dirty = false;
        if (status != next) {
            status = next;
            dirty = true;
        }
        if (intervalTicks != interval) {
            intervalTicks = interval;
            dirty = true;
        }
        if (dirty) {
            setChanged();
            sendData();
        }
    }

    // ------------------------------------------------------------------ 能力 / 访问

    /** 组合物品能力：槽 0 = 钻头槽（可插、外部不可抽），槽 1–3 = 缓存（只可抽）。 */
    public IItemHandler itemHandler() {
        return combinedInv;
    }

    public ItemStackHandler drillInv() {
        return drillInv;
    }

    public ItemStackHandler cacheInv() {
        return cacheInv;
    }

    public int progress() {
        return progress;
    }

    /** 当前档位的采矿间隔（tick）；0 = 不工作。 */
    public int intervalTicks() {
        return intervalTicks;
    }

    public MinerStatus status() {
        return status;
    }

    /**
     * 工程师护目镜信息：状态 / 采矿间隔 / 缓存占用 / 钻头耐久。
     *
     * <p>集矿器最常见的「怎么不动了」是「不在真空中」和「钻头没了」，这两条本身就写在状态行里，
     * 所以护目镜只要把状态原样报出来就够诊断了。</p>
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.pure_miner");
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.machine.status",
                net.minecraft.network.chat.Component.translatable(status.translationKey()));
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.miner.interval",
                Math.max(0, intervalTicks));
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.miner.cache",
                cacheCount(), CACHE_SIZE);
        ItemStack drill = drillStack();
        if (drill.isEmpty()) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.miner.no_drill");
        } else if (drill.isDamageableItem()) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.miner.drill",
                    Math.max(0, drill.getMaxDamage() - drill.getDamageValue()), drill.getMaxDamage());
        }
        return true;
    }

    /** 缓存里已经占了几个槽位（一格一种矿物）。 */
    private int cacheCount() {
        int used = 0;
        for (int slot = 0; slot < CACHE_SIZE; slot++) {
            if (!cacheInv.getStackInSlot(slot).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    public ItemStack drillStack() {
        return drillInv.getStackInSlot(DRILL_SLOT);
    }

    /** 钻头已消耗的耐久（界面耐久条用）；没有钻头返回 0。 */
    public int drillDamage() {
        return drillStack().isDamageableItem() ? drillStack().getDamageValue() : 0;
    }

    /** 钻头最大耐久；没有钻头返回 0。 */
    public int drillMaxDamage() {
        return drillStack().isDamageableItem() ? drillStack().getMaxDamage() : 0;
    }

    // ------------------------------------------------------------------ 存档 / 同步

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Drill", drillInv.serializeNBT(registries));
        tag.put("Cache", cacheInv.serializeNBT(registries));
        tag.putInt("Progress", progress);
        tag.putInt("Interval", intervalTicks);
        tag.putInt("Status", status.ordinal());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.contains("Drill")) {
            drillInv.deserializeNBT(registries, tag.getCompound("Drill"));
        }
        if (tag.contains("Cache")) {
            cacheInv.deserializeNBT(registries, tag.getCompound("Cache"));
        }
        if (tag.contains("Progress")) {
            progress = tag.getInt("Progress");
        }
        if (tag.contains("Interval")) {
            intervalTicks = tag.getInt("Interval");
        }
        if (tag.contains("Status")) {
            status = MinerStatus.byOrdinal(tag.getInt("Status"));
        }
        // 暂停标记不进存档：读档后重新抽查一次，避免把「缓存满」永久焊死。
        blockedByFullCache = false;
    }

    /** 方块被拆 / 被替换：钻头与缓存都丢出来，避免内部物品消失。 */
    @Override
    public void destroy() {
        super.destroy();
        if (level == null || level.isClientSide) {
            return;
        }
        ItemHelper.dropContents(level, worldPosition, drillInv);
        ItemHelper.dropContents(level, worldPosition, cacheInv);
    }
}
