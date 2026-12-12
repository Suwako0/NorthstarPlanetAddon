package com.suwako.northstarplanetaddon.industry.blockentity;

import com.lightning.northstar.accessor.NorthstarLevel;
import com.lightning.northstar.world.oxygen.NorthstarOxygen;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.VacuumPumpBlock;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumScan;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumStatus;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 真空装置方块实体（需求 2.1 / 3.1.1）。
 *
 * <p>服务端权威：转速 → 容量 → BFS 密闭检测 → 登记/撤销局部真空区域 → 把受影响的格子交给
 * Northstar 的灭火/复燃队列。客户端只通过 {@code sendData()} 收到状态、空间大小与开关。</p>
 *
 * <p>应力：开关关闭时 {@link #calculateStressApplied()} 返回 0（不消耗应力，需求 3.1.1「开关关闭：
 * 即使接入应力，也不消耗应力」），切换开关时用 {@code KineticNetwork#updateStressFor} 让网络立刻重算。</p>
 */
public class VacuumPumpBlockEntity extends KineticBlockEntity implements IHaveGoggleInformation {

    /** 最低工作转速（RPM）。 */
    public static final float MIN_WORKING_SPEED = 32.0F;

    private boolean enabled = true;
    private VacuumStatus status = VacuumStatus.OFF;
    private int spaceSize;
    /** 上一次扫描里，同密闭空间其它工作中的装置贡献的容量（叠加值）。 */
    private int lastExtraCapacity;
    private int rescanTimer;

    /** 当前登记到索引里的格子（服务端内存，不持久化）。 */
    private final LongSet vacuumCells = new LongOpenHashSet();

    public VacuumPumpBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VACUUM_PUMP.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
    }

    /** 转速 → 容量（需求 3.1.1「转速与空间容量」）：低于 32 RPM 不工作，256 RPM 以上仍为 125 格。 */
    public static int capacityForSpeed(float speed) {
        float abs = Math.abs(speed);
        if (abs < 32.0F) {
            return 0;
        }
        if (abs < 64.0F) {
            return 8;
        }
        if (abs < 128.0F) {
            return 27;
        }
        if (abs < 256.0F) {
            return 64;
        }
        return 125;
    }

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
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (rescanTimer > 0) {
            rescanTimer--;
        }
        // 放置 / 读档后把开关状态写回方块（模型与贴图靠 POWERED 区分开/关）。
        syncBlockPowered();

        // 1. 开关关闭：不工作、不产生真空、不消耗应力（应力在 calculateStressApplied 里归零）。
        if (!enabled) {
            setStatus(VacuumStatus.OFF);
            clearRegion(serverLevel);
            setSpaceSize(0);
            return;
        }
        // 2. 没有动力（或被应力压停 / 时间冻结）：撤销真空。
        float speed = getSpeed();
        if (Math.abs(speed) < 0.001F) {
            setStatus(VacuumStatus.NO_POWER);
            clearRegion(serverLevel);
            setSpaceSize(0);
            return;
        }
        // 3. 转速不足：容量为 0，同样不工作。
        int capacity = capacityForSpeed(speed);
        if (capacity <= 0) {
            setStatus(VacuumStatus.NO_POWER);
            clearRegion(serverLevel);
            setSpaceSize(0);
            return;
        }
        // 4. 按周期重扫。
        if (rescanTimer > 0) {
            return;
        }
        rescanTimer = IndustryConfig.vacuumRescanIntervalTicks();
        rescan(serverLevel, capacity);
    }

    /** 邻块变化：只有「可能影响腔体」时才提前重扫（见 VacuumPumpBlock#neighborChanged）。 */
    public void onNeighborChanged(BlockPos neighborPos) {
        if (neighborPos == null) {
            return;
        }
        BlockPos intake = intakePos();
        if (intake != null && neighborPos.equals(intake)) {
            requestRescan();
            return;
        }
        if (vacuumCells.contains(neighborPos.asLong())) {
            requestRescan();
        }
    }

    /** 下一 tick 立刻重扫（外部逻辑也可以调用）。 */
    public void requestRescan() {
        rescanTimer = 0;
    }

    private void rescan(ServerLevel serverLevel, int capacity) {
        BlockPos intake = intakePos();
        if (intake == null) {
            setStatus(VacuumStatus.NOT_SEALED);
            clearRegion(serverLevel);
            return;
        }
        LongSet scanned = new LongOpenHashSet();
        // 真空叠加：同一密闭空间里已被「别的」工作中的真空装置覆盖的格子不计入本机上限，
        // 也不由本机登记（那些格子归别的装置管）。这样多台低转速装置能合起来覆盖更大的房间。
        // 叠加：扫描途中遇到「同一密闭空间里另一台工作中的真空装置」时，把它的档位容量并入本机上限。
        // 这样不依赖谁先登记成功（旧实现靠已登记区域，双方同时首扫会互相等待，永远报超限）。
        VacuumScan.Result result = VacuumScan.scanInto(serverLevel, intake, capacity, scanned,
                (wallAsLong, fromCavityAsLong) -> stackingCapacityAt(wallAsLong, fromCavityAsLong));
        int extra = Math.max(0, result.extraCapacity());
        if (this.lastExtraCapacity != extra) {
            this.lastExtraCapacity = extra;
            // 叠加值要同步给客户端：界面里的「空间上限」读的是客户端方块实体。
            sendData();
        }

        // 撞到未加载区块：结论不可信，保留上一次结论（不 publish 也不 withdraw）。
        if (result.unloaded()) {
            return;
        }
        if (IndustryConfig.debugVacuumScan()) {
            IndustryModule.LOGGER.info(
                    "[industry] vacuum pump {} intake={} speed={} capacity={}+{} sealed={} size={} tooLarge={} open={}",
                    worldPosition, intake, getSpeed(), capacity, result.extraCapacity(), result.sealed(),
                    result.size(), result.tooLarge(), result.openToWorld());
        }
        // 判定顺序：
        //  1) 对外敞开（扫到世界高低边界 / 扫描预算耗尽）= 不密闭；
        //  2) 超限 = 闭合但格数超过「本机容量 + 叠加容量」，或超过 2500 格的硬上限；
        //  3) 格数为 0 = 吸气口被堵；
        //  4) 其余才是正常抽真空。
        if (result.openToWorld()) {
            setStatus(VacuumStatus.NOT_SEALED);
            setSpaceSize(result.size());
            clearRegion(serverLevel);
            return;
        }
        if (result.tooLarge()) {
            setStatus(VacuumStatus.TOO_LARGE);
            setSpaceSize(result.size());
            clearRegion(serverLevel);
            return;
        }
        if (!result.sealed()) {
            setStatus(VacuumStatus.NOT_SEALED);
            setSpaceSize(result.size());
            clearRegion(serverLevel);
            return;
        }
        if (result.size() <= 0) {
            // 吸气口直接被实心方块堵住。
            setStatus(VacuumStatus.NOT_SEALED);
            setSpaceSize(0);
            clearRegion(serverLevel);
            return;
        }
        setStatus(VacuumStatus.WORKING);
        setSpaceSize(result.size());
        publishRegion(serverLevel, scanned);
    }

    /** 当前转速对应的空间上限（UI / 护目镜显示用）：本机档位 + 同空间其它工作中的装置叠加。 */
    public int currentCapacity() {
        return capacityForSpeed(getSpeed()) + lastExtraCapacity;
    }

    /** 本机档位单独的上限（不含叠加），UI 里分开展示。 */
    public int baseCapacity() {
        return capacityForSpeed(getSpeed());
    }

    /** 叠加进来的额外容量（同密闭空间里其它工作中的装置）。 */
    public int extraCapacity() {
        return lastExtraCapacity;
    }

    /** 这台泵是否算「工作中、可被叠加」：开关开着且转速达到最低档位。 */
    public boolean countsTowardStacking() {
        return enabled && capacityForSpeed(getSpeed()) > 0;
    }

    /**
     * 扫描撞到某格墙时，问它是否是可以叠加的真空装置；是就返回它的档位容量。
     *
     * <p>两道门禁：</p>
     * <ol>
     *   <li>自己也是「墙体」之一，别把自己的容量重复加一遍；</li>
     *   <li><b>对方的吸气口必须正对着本腔体</b>（{@code other.intakePos() == fromCavityPos}）。
     *       否则「朝外放一台泵」就能把自己的容量白送进旁边的房间 —— 那台泵抽的是外面的空气，
     *       和这个密闭空间毫无关系。</li>
     * </ol>
     *
     * @param wallAsLong   墙体（可能是另一台泵）的 {@code BlockPos#asLong()}
     * @param fromCavityAsLong 从哪一格腔体走到这堵墙的 {@code BlockPos#asLong()}
     */
    private int stackingCapacityAt(long wallAsLong, long fromCavityAsLong) {
        BlockPos pos = BlockPos.of(wallAsLong);
        if (pos.equals(worldPosition)) {
            return 0;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        if (!serverLevel.isLoaded(pos)) {
            return 0;
        }
        if (serverLevel.getBlockEntity(pos) instanceof VacuumPumpBlockEntity other && other.countsTowardStacking()) {
            BlockPos cavity = BlockPos.of(fromCavityAsLong);
            BlockPos otherIntake = other.intakePos();
            if (otherIntake != null && otherIntake.equals(cavity)) {
                return other.baseCapacity();
            }
        }
        return 0;
    }

    /** 吸气口那一格：FACING 方向的相邻格。 */
    private BlockPos intakePos() {
        BlockState state = getBlockState();
        if (!state.hasProperty(VacuumPumpBlock.FACING)) {
            return null;
        }
        Direction facing = state.getValue(VacuumPumpBlock.FACING);
        return worldPosition.relative(facing);
    }

    /** 区域内容变化时才重新登记，并把变化前后两批格子交给 Northstar 的队列（熄灭 / 复燃）。 */
    private void publishRegion(ServerLevel serverLevel, LongSet scanned) {
        if (scanned.equals(vacuumCells)) {
            return;
        }
        LongSet old = new LongOpenHashSet(vacuumCells);
        vacuumCells.clear();
        vacuumCells.addAll(scanned);
        LocalVacuumIndex.publish(serverLevel, worldPosition, vacuumCells);
        LongSet touched = new LongOpenHashSet(old);
        touched.addAll(scanned);
        enqueueNorthstarUpdates(serverLevel, touched);
    }

    /** 撤销本装置的区域（并让 Northstar 有机会复燃其中的火把/营火）。不改 spaceSize，由调用方决定展示值。 */
    private void clearRegion(ServerLevel serverLevel) {
        if (vacuumCells.isEmpty()) {
            return;
        }
        LongSet old = new LongOpenHashSet(vacuumCells);
        vacuumCells.clear();
        LocalVacuumIndex.withdraw(serverLevel, worldPosition);
        enqueueNorthstarUpdates(serverLevel, old);
    }

    /**
     * 把格子交给 Northstar 的排队器：它每 tick {@code processUpdates}，对每个格子回调
     * {@code SealReactiveBlock#northstar$onSealUpdated}，由 {@code NorthstarOxygen.hasOxygen(pos)}
     * （被本模块的 Mixin 改成「局部真空 = 无氧」）决定熄灭还是复燃。
     */
    private void enqueueNorthstarUpdates(ServerLevel serverLevel, LongCollection cells) {
        if (cells == null || cells.isEmpty()) {
            return;
        }
        try {
            NorthstarOxygen oxygen = ((NorthstarLevel) serverLevel).northstar$oxygen();
            oxygen.enqueueUpdates(cells);
        } catch (RuntimeException exception) {
            // 维度/服务器拆除过程中氧气系统可能已经不可用：这里只是「顺手让火把复燃」，不能因此炸 tick。
        }
    }

    /** 开关切换后把新状态写回方块的 POWERED（模型/贴图靠它区分开/关）。 */
    private void syncBlockPowered() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockState state = getBlockState();
        if (!state.hasProperty(VacuumPumpBlock.POWERED)) {
            return;
        }
        if (state.getValue(VacuumPumpBlock.POWERED) == enabled) {
            return;
        }
        serverLevel.setBlock(worldPosition, state.setValue(VacuumPumpBlock.POWERED, enabled), Block.UPDATE_ALL);
    }

    /**
     * 开关关闭 → 应力影响 0（需求 3.1.1：关闭时不消耗应力）。
     *
     * <p>Create 在 {@code KineticNetwork#add}/{@code getOrCreateNetwork()} 时用本方法的返回值登记每台
     * 机器的应力，因此开关切换后要调用 {@code updateStressFor} 让网络重算（见 {@link #setEnabled}）。</p>
     */
    @Override
    public float calculateStressApplied() {
        if (!enabled) {
            this.lastStressApplied = 0;
            return 0;
        }
        return super.calculateStressApplied();
    }

    @Override
    public void remove() {
        if (level instanceof ServerLevel serverLevel) {
            LongSet old = new LongOpenHashSet(vacuumCells);
            vacuumCells.clear();
            LocalVacuumIndex.withdraw(serverLevel, worldPosition);
            enqueueNorthstarUpdates(serverLevel, old);
        }
        super.remove();
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel serverLevel) {
            LongSet old = new LongOpenHashSet(vacuumCells);
            vacuumCells.clear();
            LocalVacuumIndex.withdraw(serverLevel, worldPosition);
            enqueueNorthstarUpdates(serverLevel, old);
        }
        super.onChunkUnloaded();
    }

    public VacuumStatus status() {
        return status;
    }

    public void setStatus(VacuumStatus status) {
        if (this.status != status) {
            this.status = status;
            setChanged();
            sendData();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        if (level instanceof ServerLevel serverLevel) {
            syncBlockPowered();
            if (!enabled) {
                clearRegion(serverLevel);
                setStatus(VacuumStatus.OFF);
                setSpaceSize(0);
            }
            // 应力重算：先把本机器在网络里的登记值换掉，再让网络同步一次。
            if (hasNetwork()) {
                getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
            }
            networkDirty = true;
        }
        setChanged();
        sendData();
    }

    /** 界面按钮用：翻转开关。 */
    public void toggleEnabled() {
        setEnabled(!enabled);
    }

    public int spaceSize() {
        return spaceSize;
    }

    /**
     * 工程师护目镜信息：开着 <b>且</b> 转速够档位才算工作，容量分「本机档位 + 叠加」两段显示，
     * 玩家不用开界面就能判断房间是不是太大。
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.vacuum_pump");
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.vacuum.status",
                net.minecraft.network.chat.Component.translatable(status.translationKey()));
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.vacuum.space",
                spaceSize, currentCapacity(), baseCapacity());
        if (!enabled) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.vacuum.disabled");
        } else if (capacityForSpeed(getSpeed()) <= 0) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.vacuum.no_power",
                    (int) MIN_WORKING_SPEED);
        }
        return true;
    }

    public void setSpaceSize(int spaceSize) {
        if (this.spaceSize != spaceSize) {
            this.spaceSize = spaceSize;
            setChanged();
            sendData();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putBoolean("Enabled", enabled);
        tag.putInt("Status", status.ordinal());
        tag.putInt("SpaceSize", spaceSize);
        tag.putInt("ExtraCapacity", lastExtraCapacity);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.contains("Enabled")) {
            enabled = tag.getBoolean("Enabled");
        }
        if (tag.contains("Status")) {
            VacuumStatus[] values = VacuumStatus.values();
            int ordinal = tag.getInt("Status");
            status = ordinal >= 0 && ordinal < values.length ? values[ordinal] : VacuumStatus.OFF;
        }
        if (tag.contains("SpaceSize")) {
            spaceSize = tag.getInt("SpaceSize");
        }
        if (tag.contains("ExtraCapacity")) {
            lastExtraCapacity = tag.getInt("ExtraCapacity");
        }
    }
}
