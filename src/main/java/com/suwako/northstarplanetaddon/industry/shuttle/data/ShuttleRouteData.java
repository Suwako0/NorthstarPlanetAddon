package com.suwako.northstarplanetaddon.industry.shuttle.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 一条 A↔B 自动往返航线的全部状态。
 *
 * <p>数据归属：本对象由 {@link ShuttleRouteSavedData} 持有（服务端存档数据），
 * 不允许出现在客户端内存里作为权威状态。客户端看到的只是
 * {@code ShuttleStatusPayload} 的快照。</p>
 *
 * <p>字段与 {@code northstar_auto_shuttle_technical_spec.md} §4.2 对应；
 * 额外的 {@link #controllerPos} 用于让控制器方块认领自己的航线（区块卸载/服务器重启后恢复绑定）。</p>
 */
public final class ShuttleRouteData {

    public static final int DATA_VERSION = 1;

    /** 新建航线的默认应急余量（%）。 */
    public static final int DEFAULT_RESERVE_PERCENT = 5;

    /** 停靠等待的最小值：10 秒。 */
    public static final int MIN_DWELL_TICKS = 20 * 10;

    private UUID routeId;

    @Nullable
    private GlobalPos controllerPos;

    /** 绑定的 Northstar 火箭实体 UUID；首次启用时在端点处确定，之后不允许静默改绑。 */
    @Nullable
    private UUID rocketIdentity;

    @Nullable
    private GlobalPos endpointA;
    @Nullable
    private GlobalPos endpointB;

    /**
     * 绑定到本航线的火箭装卸平台位置（控制器相邻方块）。
     *
     * <p>由 {@code RocketLoadingPlatformRegistry} 决定"是哪一台"，这里只缓存结果，
     * 这样状态机与界面不必每次去扫相邻方块。平台被拆/被推开时会被清空。</p>
     */
    @Nullable
    private GlobalPos loadingPlatformPos;

    private ShuttleEndpointSide currentEndpoint = ShuttleEndpointSide.UNKNOWN;
    private ShuttleEndpointSide nextEndpoint = ShuttleEndpointSide.UNKNOWN;

    private boolean enabled;
    /**
     * 红石状态由控制器方块实时写入并持久化：
     * 这样控制器所在区块卸载时，仍沿用“最后一次真实观测到”的信号状态。
     * 旧存档没有这个键时按“有信号”处理，等控制器 tick 一次就会被纠正。
     */
    private boolean redstonePowered = true;
    /** 关闭请求待执行：飞回 A 端后停止（见 {@link #stopAfterReturn()}）。 */
    private boolean stopAfterReturn;
    /**
     * 「控制器已拆、等落地再清理」标记。
     *
     * <p>控制器方块被拆时，如果火箭正在飞行（或原生倒计时中），<b>不能</b>立刻删掉航线数据：
     * 状态机是全局驱动的，它还要负责观察这次飞行、清理返程票、记录着陆端。
     * 删掉数据会让火箭在另一个维度落地后再也没人管（强加载票据一起消失，实体可能跟着丢）。
     * 所以先记下这个标记，等落地（非飞行状态）后由状态机完成真正的清理。</p>
     */
    private boolean pendingCleanupAfterLanding;
    private int dwellTicks;
    /**
     * 应急余量：按本程原生需求的百分比记（0–100）。
     * 含义是“到达另一端时，燃料罐里至少还要剩下本程需求的这么多”，
     * 于是起飞门槛 = 本程需求 + 需求 × 该百分比。
     * 旧版这里是安全系数（倍率）。旧存档没有这个键时按 {@link #DEFAULT_RESERVE_PERCENT} 处理。
     */
    private int reservePercent = DEFAULT_RESERVE_PERCENT;

    private ShuttleState state = ShuttleState.DISABLED;
    private ShuttleError error = ShuttleError.NONE;

    private long remainingDwellTicks;
    private boolean launchRequestPending;

    @Nullable
    private ResourceLocation selectedFuel;

    private long lastObservedGameTime;

    public ShuttleRouteData(UUID routeId, int dwellTicks, int reservePercent) {
        this.routeId = routeId;
        this.dwellTicks = dwellTicks;
        setDwellTicks(dwellTicks);
        setReservePercent(reservePercent);
    }

    // ------------------------------------------------------------------ 基本访问

    public UUID routeId() {
        return routeId;
    }

    @Nullable
    public GlobalPos controllerPos() {
        return controllerPos;
    }

    public void setControllerPos(@Nullable GlobalPos controllerPos) {
        this.controllerPos = controllerPos;
    }

    @Nullable
    public UUID rocketIdentity() {
        return rocketIdentity;
    }

    public void setRocketIdentity(@Nullable UUID rocketIdentity) {
        this.rocketIdentity = rocketIdentity;
    }

    @Nullable
    public GlobalPos endpoint(ShuttleEndpointSide side) {
        return switch (side) {
            case A -> endpointA;
            case B -> endpointB;
            case UNKNOWN -> null;
        };
    }

    @Nullable
    public GlobalPos endpointA() {
        return endpointA;
    }

    @Nullable
    public GlobalPos endpointB() {
        return endpointB;
    }

    public void setEndpoint(ShuttleEndpointSide side, @Nullable GlobalPos pos) {
        switch (side) {
            case A -> endpointA = pos;
            case B -> endpointB = pos;
            case UNKNOWN -> {
            }
        }
    }

    /** 绑定到本航线的装卸平台位置；null = 没有平台，状态机走原始逻辑。 */
    @Nullable
    public GlobalPos loadingPlatformPos() {
        return loadingPlatformPos;
    }

    public void setLoadingPlatformPos(@Nullable GlobalPos pos) {
        this.loadingPlatformPos = pos;
    }

    /** 是否绑定了装卸平台（决定控制器是否要等「装卸完成」结果）。 */
    public boolean hasLoadingPlatform() {
        return loadingPlatformPos != null;
    }

    public ShuttleEndpointSide currentEndpoint() {
        return currentEndpoint;
    }

    public void setCurrentEndpoint(ShuttleEndpointSide currentEndpoint) {
        this.currentEndpoint = currentEndpoint;
    }

    public ShuttleEndpointSide nextEndpoint() {
        return nextEndpoint;
    }

    public void setNextEndpoint(ShuttleEndpointSide nextEndpoint) {
        this.nextEndpoint = nextEndpoint;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int dwellTicks() {
        return dwellTicks;
    }

    /** 停靠等待时间：下限 10 秒（200 tick），上限 1 小时。 */
    public void setDwellTicks(int dwellTicks) {
        this.dwellTicks = Math.max(MIN_DWELL_TICKS, Math.min(20 * 3600, dwellTicks));
    }

    /** 控制器方块的红石信号是否接通（true = 正常运作）。 */
    public boolean redstonePowered() {
        return redstonePowered;
    }

    public void setRedstonePowered(boolean redstonePowered) {
        this.redstonePowered = redstonePowered;
    }

    /**
     * 是否处于“关闭请求已记录、正在飞完这一趟”的收尾阶段。
     *
     * <p>玩家在火箭不在始发站（A 端）时点关闭，不能立刻把航线停掉 ——
     * 单边加油规则下停在远端就再也回不来了。所以先记下这个标记，
     * 让状态机照常把它飞回 A 端（控制器所在维度），落地后立即停止。</p>
     */
    public boolean stopAfterReturn() {
        return stopAfterReturn;
    }

    public void setStopAfterReturn(boolean stopAfterReturn) {
        this.stopAfterReturn = stopAfterReturn;
    }

    /** 控制器已拆除、等火箭安全落地后再清理本航线（见字段说明）。 */
    public boolean pendingCleanupAfterLanding() {
        return pendingCleanupAfterLanding;
    }

    public void setPendingCleanupAfterLanding(boolean pendingCleanupAfterLanding) {
        this.pendingCleanupAfterLanding = pendingCleanupAfterLanding;
    }

    /** 应急余量百分比（0–100）。 */
    public int reservePercent() {
        return reservePercent;
    }

    public void setReservePercent(int percent) {
        this.reservePercent = Math.max(0, Math.min(100, percent));
    }

    public ShuttleState state() {
        return state;
    }

    public void setState(ShuttleState state) {
        this.state = state;
    }

    public ShuttleError error() {
        return error;
    }

    public void setError(ShuttleError error) {
        this.error = error;
    }

    public long remainingDwellTicks() {
        return remainingDwellTicks;
    }

    public void setRemainingDwellTicks(long remainingDwellTicks) {
        this.remainingDwellTicks = Math.max(0L, remainingDwellTicks);
    }

    public boolean launchRequestPending() {
        return launchRequestPending;
    }

    public void setLaunchRequestPending(boolean launchRequestPending) {
        this.launchRequestPending = launchRequestPending;
    }

    @Nullable
    public ResourceLocation selectedFuel() {
        return selectedFuel;
    }

    public void setSelectedFuel(@Nullable ResourceLocation selectedFuel) {
        this.selectedFuel = selectedFuel;
    }

    public long lastObservedGameTime() {
        return lastObservedGameTime;
    }

    public void setLastObservedGameTime(long lastObservedGameTime) {
        this.lastObservedGameTime = lastObservedGameTime;
    }

    // ------------------------------------------------------------------ 校验

    public boolean endpointsConfigured() {
        return endpointA != null && endpointB != null;
    }

    public boolean endpointsIdentical() {
        return endpointA != null && endpointA.equals(endpointB);
    }

    /** 状态机里“玩家可安全修改配置”的窗口：未启用、且不在飞行阶段。 */
    public boolean isConfigurable() {
        return !enabled && !state.inFlightLike();
    }

    public void resetRuntimeState() {
        remainingDwellTicks = 0;
        launchRequestPending = false;
        selectedFuel = null;
    }

    // ------------------------------------------------------------------ 序列化

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", DATA_VERSION);
        tag.putUUID("RouteId", routeId);

        writeGlobalPos(tag, "Controller", controllerPos);
        writeGlobalPos(tag, "EndpointA", endpointA);
        writeGlobalPos(tag, "EndpointB", endpointB);
        writeGlobalPos(tag, "LoadingPlatform", loadingPlatformPos);

        if (rocketIdentity != null) {
            tag.putUUID("RocketIdentity", rocketIdentity);
        }

        tag.putString("CurrentEndpoint", currentEndpoint.name());
        tag.putString("NextEndpoint", nextEndpoint.name());
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("RedstonePowered", redstonePowered);
        tag.putBoolean("StopAfterReturn", stopAfterReturn);
        tag.putBoolean("PendingCleanup", pendingCleanupAfterLanding);
        tag.putInt("DwellTicks", dwellTicks);
        tag.putInt("ReservePercent", reservePercent);
        tag.putString("State", state.name());
        tag.putString("Error", error.name());
        tag.putLong("RemainingDwell", remainingDwellTicks);
        tag.putBoolean("LaunchPending", launchRequestPending);
        if (selectedFuel != null) {
            tag.putString("SelectedFuel", selectedFuel.toString());
        }
        tag.putLong("LastGameTime", lastObservedGameTime);
        return tag;
    }

    public static ShuttleRouteData load(CompoundTag tag) {
        if (!tag.hasUUID("RouteId")) {
            throw new IllegalStateException("Shuttle route without a route id");
        }
        ShuttleRouteData data = new ShuttleRouteData(
                tag.getUUID("RouteId"),
                tag.getInt("DwellTicks"),
                tag.contains("ReservePercent", Tag.TAG_INT)
                        ? tag.getInt("ReservePercent")
                        : DEFAULT_RESERVE_PERCENT
        );
        data.controllerPos = readGlobalPos(tag, "Controller");
        data.endpointA = readGlobalPos(tag, "EndpointA");
        data.endpointB = readGlobalPos(tag, "EndpointB");
        data.loadingPlatformPos = readGlobalPos(tag, "LoadingPlatform");
        data.rocketIdentity = tag.hasUUID("RocketIdentity") ? tag.getUUID("RocketIdentity") : null;

        ShuttleEndpointSide current = ShuttleEndpointSide.byName(tag.getString("CurrentEndpoint"));
        data.currentEndpoint = current == null ? ShuttleEndpointSide.UNKNOWN : current;
        ShuttleEndpointSide next = ShuttleEndpointSide.byName(tag.getString("NextEndpoint"));
        data.nextEndpoint = next == null ? ShuttleEndpointSide.UNKNOWN : next;

        data.enabled = tag.getBoolean("Enabled");
        data.redstonePowered = !tag.contains("RedstonePowered", Tag.TAG_BYTE) || tag.getBoolean("RedstonePowered");
        data.stopAfterReturn = tag.getBoolean("StopAfterReturn");
        data.pendingCleanupAfterLanding = tag.getBoolean("PendingCleanup");
        data.state = orDefault(ShuttleState.byName(tag.getString("State")), ShuttleState.DISABLED);
        data.error = orDefault(ShuttleError.byName(tag.getString("Error")), ShuttleError.NONE);
        data.remainingDwellTicks = tag.getLong("RemainingDwell");
        data.launchRequestPending = tag.getBoolean("LaunchPending");
        data.selectedFuel = tag.contains("SelectedFuel", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("SelectedFuel"))
                : null;
        data.lastObservedGameTime = tag.getLong("LastGameTime");
        return data;
    }

    private static <T> T orDefault(@Nullable T value, T fallback) {
        return value == null ? fallback : value;
    }

    private static void writeGlobalPos(CompoundTag tag, String prefix, @Nullable GlobalPos pos) {
        if (pos == null) {
            return;
        }
        tag.putString(prefix + "Dim", pos.dimension().location().toString());
        tag.putLong(prefix + "Pos", pos.pos().asLong());
    }

    @Nullable
    private static GlobalPos readGlobalPos(CompoundTag tag, String prefix) {
        if (!tag.contains(prefix + "Dim", Tag.TAG_STRING) || !tag.contains(prefix + "Pos", Tag.TAG_LONG)) {
            return null;
        }
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString(prefix + "Dim"));
        if (dim == null) {
            return null;
        }
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong(prefix + "Pos")));
    }

    /** 便捷构造：当前方块位置作为端点。 */
    public static GlobalPos at(Level level, BlockPos pos) {
        return GlobalPos.of(level.dimension(), pos.immutable());
    }
}
