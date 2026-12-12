package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.vacuum.LocalVacuumIndex;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumScan;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 真空传感器方块实体。
 *
 * <p>纯只读的检测设备：不接动力、不登记真空区域。它做两件事：</p>
 * <ol>
 *   <li>把「所在格子是否真空」写回 {@link VacuumSensorBlock#POWERED} 并主动推红石更新
 *       （需求 3.1.2：状态变化时主动更新红石信号）；</li>
 *   <li>顺便把「探头前方空间的密闭/体积」算出来存进 {@code status} / {@code spaceSize}，
 *       给玩家在装真空装置之前试气密用。</li>
 * </ol>
 *
 * <p>刷新时机：探头判定（含红石推送）每 10 tick 一次，另外真空索引版本号变化
 * （{@link LocalVacuumIndex#revision()}，有装置 publish/withdraw）或邻块变化
 * （{@link #requestImmediateCheck()}）时立刻补一次。试气密的 BFS 诊断只喂护目镜读数，
 * 单独降频到每 {@value #DIAGNOSTIC_INTERVAL_TICKS} tick（5 秒）一次，见 {@link #DIAGNOSTIC_INTERVAL_TICKS}。</p>
 */
public class VacuumSensorBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    /** 常规轮询间隔（tick）。 */
    private static final int CHECK_INTERVAL_TICKS = 10;
    /**
     * 试气密 BFS 的最小间隔（tick，= 5 秒）。
     *
     * <p>BFS 会泛洪整间屋子（上限 {@link #DIAGNOSTIC_CAPACITY} 格），比「探头那一格是不是真空」贵两个数量级。
     * 它的唯一消费者是护目镜里的「空间大小 / 密闭诊断」读数，所以降频到 5 秒一次就够了；
     * 真空索引版本号变化（有装置 publish/withdraw）时仍然立刻补一次。</p>
     */
    private static final int DIAGNOSTIC_INTERVAL_TICKS = 100;
    /** 试气密扫描的容量上限（取最高档位的 125 格）。 */
    private static final int DIAGNOSTIC_CAPACITY = 125;

    private VacuumStatus status = VacuumStatus.OFF;
    private boolean vacuum;
    private int spaceSize;
    private int tickCounter;
    private int diagnosticCounter;
    private long lastRevision = Long.MIN_VALUE;
    private boolean checkRequested = true;

    public VacuumSensorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VACUUM_SENSOR.get(), pos, state);
    }

    /** 服务端每 tick 调用（由方块 ticker 转发）。 */
    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        tickCounter++;
        diagnosticCounter++;
        long revision = LocalVacuumIndex.revision();
        boolean revisionChanged = revision != lastRevision;
        boolean due = tickCounter >= CHECK_INTERVAL_TICKS;
        if (!due && !checkRequested && !revisionChanged) {
            return;
        }
        if (due) {
            tickCounter = 0;
        }
        checkRequested = false;
        lastRevision = revision;
        // 廉价部分（探头格是否真空 + 红石推送）按 10 tick 走；代价高的 BFS 只在版本号变化或降频到期时跑。
        boolean withDiagnostics = revisionChanged || diagnosticCounter >= DIAGNOSTIC_INTERVAL_TICKS;
        if (withDiagnostics) {
            diagnosticCounter = 0;
        }
        checkVacuum(withDiagnostics);
    }

    /** 邻块变化 / 被放置时要求下一 tick 立刻复核一次。 */
    public void requestImmediateCheck() {
        checkRequested = true;
    }

    private void checkVacuum(boolean withDiagnostics) {
        Level level = this.level;
        if (level == null) {
            return;
        }
        // 传感器自己是实心方块，永远不在真空区域里（真空区域只包含空气格）。
        // 要测的是它「探头前方」那格：贴合面的反面；前方被堵时退化为检查其余五个邻格。
        BlockPos probe = probePos();
        boolean nowVacuum = VacuumApi.isVacuum(level, probe);
        if (com.suwako.northstarplanetaddon.industry.config.IndustryConfig.debugVacuumScan()) {
            com.suwako.northstarplanetaddon.industry.IndustryModule.LOGGER.info(
                    "[industry] vacuum sensor {} probe={} block={} vacuum={} powered={}",
                    worldPosition, probe, level.getBlockState(probe).getBlock(), nowVacuum,
                    getBlockState().getValue(VacuumSensorBlock.POWERED));
        }
        if (nowVacuum != vacuum) {
            vacuum = nowVacuum;
            setChanged();
            // WP-9（9.1.6）：护目镜信息在客户端读这份状态，状态一变就推一次。
            syncToClients();
        }

        BlockState state = getBlockState();
        if (state.hasProperty(VacuumSensorBlock.POWERED)
                && state.getValue(VacuumSensorBlock.POWERED) != nowVacuum) {
            Direction facing = state.getValue(VacuumSensorBlock.FACING);
            // 和拉杆一样用 UPDATE_ALL 走一遍邻居通知；再显式通知自己四周，
            // 让贴着传感器的红石线/红石灯立刻拿到新信号。
            level.setBlock(worldPosition, state.setValue(VacuumSensorBlock.POWERED, nowVacuum),
                    Block.UPDATE_ALL);
            Block block = state.getBlock();
            level.updateNeighborsAt(worldPosition, block);
            level.updateNeighborsAt(worldPosition.relative(facing), block);
            setChanged();
        }

        if (withDiagnostics) {
            refreshDiagnostics(level);
        }
    }

    /**
     * 传感器「探头前方」那一格。
     *
     * <p>传感器自己是实心方块，永远不会落在真空区域里（真空区域只登记空气格），
     * 所以判定不能用自己的位置 —— 这是上一版完全不出红石的根因。
     * 前方 = 贴合面的反面（它插在墙上，探头朝房间）。前方不是空气时退化为
     * 「任一处于真空的邻格」，避免传感器被埋住就彻底失效。</p>
     */
    public BlockPos probePos() {
        BlockState state = getBlockState();
        if (!state.hasProperty(VacuumSensorBlock.FACING)) {
            return worldPosition;
        }
        Direction facing = state.getValue(VacuumSensorBlock.FACING);
        BlockPos front = worldPosition.relative(facing.getOpposite());
        if (level == null) {
            return front;
        }
        if (level.getBlockState(front).isAir()) {
            return front;
        }
        for (Direction direction : Direction.values()) {
            if (direction == facing) {
                continue;
            }
            BlockPos neighbour = worldPosition.relative(direction);
            if (level.getBlockState(neighbour).isAir() && VacuumApi.isVacuum(level, neighbour)) {
                return neighbour;
            }
        }
        return front;
    }

    /** 试气密：扫探头前方（贴合面的反面）那一格。 */
    private void refreshDiagnostics(Level level) {
        BlockState state = getBlockState();
        if (!state.hasProperty(VacuumSensorBlock.FACING)) {
            return;
        }
        BlockPos front = probePos();
        VacuumScan.Result result = VacuumScan.scan(level, front, DIAGNOSTIC_CAPACITY);

        VacuumStatus newStatus;
        if (vacuum) {
            newStatus = VacuumStatus.WORKING;
        } else if (result.unloaded()) {
            newStatus = VacuumStatus.OFF;
        } else if (result.tooLarge()) {
            newStatus = VacuumStatus.TOO_LARGE;
        } else if (!result.sealed()) {
            newStatus = VacuumStatus.NOT_SEALED;
        } else {
            newStatus = VacuumStatus.OFF;
        }
        int newSize = result.unloaded() ? spaceSize : result.size();
        if (newStatus != status || newSize != spaceSize) {
            status = newStatus;
            spaceSize = newSize;
            setChanged();
            syncToClients();
        }
    }

    public VacuumStatus status() {
        return status;
    }

    public boolean isVacuum() {
        return vacuum;
    }

    public int spaceSize() {
        return spaceSize;
    }

    /**
     * 工程师护目镜信息：探头那一格是不是真空 + 探头前方空间的密闭诊断结果。
     *
     * <p>传感器的读数服务端每 10 tick 刷一次，界面里看不到细粒度变化；护目镜直接把
     * 「探头格」和「空间大小」报出来，方便贴着墙试气密时逐格排查。</p>
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.vacuum_sensor");
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.sensor.vacuum",
                net.minecraft.network.chat.Component.translatable(vacuum
                        ? "northstar_planet_addon.industry.goggles.sensor.vacuum.yes"
                        : "northstar_planet_addon.industry.goggles.sensor.vacuum.no"));
        BlockPos probe = probePos();
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.sensor.probe",
                probe.getX(), probe.getY(), probe.getZ());
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.sensor.space", spaceSize);
        if (status != VacuumStatus.WORKING) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.sensor.hint");
        }
        return true;
    }

    // ------------------------------------------------------------------ 客户端同步（WP-9 / 9.1.6）
    //
    // 这个方块实体原来是纯服务端的：护目镜信息在客户端永远读到真空=false、空间=0
    // （客户端那份 BlockEntity 从没收到过任何状态）。现在把护目镜要用的三个轻量字段
    // 写进 block-entity 更新标签，状态一变就 sendBlockUpdated 推一次。

    /** 状态变化后立刻把轻量快照推给客户端（护目镜在客户端读它）。 */
    private void syncToClients() {
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    /** 护目镜需要的轻量字段（状态 / 是否真空 / 空间大小），不含任何容器内容。 */
    private CompoundTag writeSyncTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Status", status.ordinal());
        tag.putBoolean("Vacuum", vacuum);
        tag.putInt("SpaceSize", spaceSize);
        return tag;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return writeSyncTag();
    }

    @Override
    public net.minecraft.network.protocol.Packet<
            net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Status", status.ordinal());
        tag.putBoolean("Vacuum", vacuum);
        tag.putInt("SpaceSize", spaceSize);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Status")) {
            VacuumStatus[] values = VacuumStatus.values();
            int ordinal = tag.getInt("Status");
            status = ordinal >= 0 && ordinal < values.length ? values[ordinal] : VacuumStatus.OFF;
        }
        if (tag.contains("Vacuum")) {
            vacuum = tag.getBoolean("Vacuum");
        }
        if (tag.contains("SpaceSize")) {
            spaceSize = tag.getInt("SpaceSize");
        }
    }
}
