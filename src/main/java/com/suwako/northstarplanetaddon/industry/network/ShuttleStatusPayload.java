package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端 → 客户端 的只读状态快照（控制器界面与加注接口界面共用）。
 *
 * <p>只发可展示的标量/字符串，<b>不发 Level、实体或 BlockEntity 引用</b>。
 * 客户端收到后写入 {@link ShuttleStatusCache}，界面每次渲染都从缓存读。</p>
 */
public record ShuttleStatusPayload(
        BlockPos pos,
        int kind,
        boolean routeExists,
        boolean enabled,
        /** 控制器方块当前是否收到红石信号（false = 流程暂停）。 */
        boolean redstonePowered,
        /** 是否已请求关闭、正在等火箭飞回始发站（A 端）后停机。 */
        boolean stopAfterReturn,
        ShuttleState state,
        ShuttleError error,
        String dimA,
        BlockPos posA,
        String dimB,
        BlockPos posB,
        int dwellTicks,
        long remainingDwell,
        /** 应急余量百分比（0–100）。 */
        int reservePercent,
        int currentMb,
        int targetMb,
        int requiredMb,
        String fuelId,
        boolean rocketPresent,
        boolean rocketBound,
        int rocketStatus,
        int side,
        int bufferMb,
        int bufferCapacity,
        String bufferFluid,
        /** 加注接口别名（控制器界面用不到时为空串）。 */
        String alias,
        /** 本控制器是否已经绑定了火箭装卸平台。 */
        boolean loadingPlatformBound,
        /** 绑定平台相对控制器的方向序号（-1 = 没有平台，见 {@link #loadingPlatformSideKey}）。 */
        int loadingPlatformDirection,
        /** 绑定平台的绝对坐标（界面显示用；没有时为 {@code BlockPos.ZERO}）。 */
        BlockPos loadingPlatformPos,
        /** 本程是否必须等装卸完成（绑了平台、且当前是始发站）。 */
        boolean loadingRequired,
        /** 装卸平台是否已经返回「装卸完成」结果。 */
        boolean loadingDone
) implements CustomPacketPayload {

    public static final int KIND_CONTROLLER = 0;
    public static final int KIND_DOCK = 1;

    /** 没有绑定装卸平台时的方向序号。 */
    public static final int NO_LOADING_PLATFORM = -1;

    /**
     * 绑定平台相对控制器的方位<b>语言键</b>（界面显示「北 / 上 / 东 …」）。
     *
     * <p>刻意不用 {@code Direction#getName()}：那个返回 {@code "north"} 这种序列化名，
     * 中文界面里会显示成英文。</p>
     *
     * @return 语言键；没有平台时是空串
     */
    public String loadingPlatformSideKey() {
        if (loadingPlatformDirection < 0
                || loadingPlatformDirection >= net.minecraft.core.Direction.values().length) {
            return "";
        }
        net.minecraft.core.Direction direction = net.minecraft.core.Direction.values()[loadingPlatformDirection];
        return "gui.northstar_planet_addon.direction." + direction.getName();
    }

    public static final Type<ShuttleStatusPayload> TYPE = new Type<>(IndustryModule.id("shuttle_status"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShuttleStatusPayload> STREAM_CODEC =
            StreamCodec.of(ShuttleStatusPayload::write, ShuttleStatusPayload::read);

    @Override
    public Type<ShuttleStatusPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, ShuttleStatusPayload payload) {
        buf.writeBlockPos(payload.pos);
        buf.writeVarInt(payload.kind);
        buf.writeBoolean(payload.routeExists);
        buf.writeBoolean(payload.enabled);
        buf.writeBoolean(payload.redstonePowered);
        buf.writeBoolean(payload.stopAfterReturn);
        buf.writeVarInt(payload.state.ordinal());
        buf.writeVarInt(payload.error.ordinal());
        buf.writeUtf(payload.dimA);
        buf.writeBlockPos(payload.posA);
        buf.writeUtf(payload.dimB);
        buf.writeBlockPos(payload.posB);
        buf.writeVarInt(payload.dwellTicks);
        buf.writeLong(payload.remainingDwell);
        buf.writeVarInt(Math.max(0, payload.reservePercent));
        buf.writeVarInt(Math.max(0, payload.currentMb));
        buf.writeVarInt(Math.max(0, payload.targetMb));
        buf.writeVarInt(Math.max(0, payload.requiredMb));
        buf.writeUtf(payload.fuelId);
        buf.writeBoolean(payload.rocketPresent);
        buf.writeBoolean(payload.rocketBound);
        buf.writeByte(payload.rocketStatus);
        buf.writeByte(payload.side);
        buf.writeVarInt(Math.max(0, payload.bufferMb));
        buf.writeVarInt(Math.max(0, payload.bufferCapacity));
        buf.writeUtf(payload.bufferFluid);
        buf.writeUtf(payload.alias, 64);
        buf.writeBoolean(payload.loadingPlatformBound);
        buf.writeByte(payload.loadingPlatformDirection);
        buf.writeBlockPos(payload.loadingPlatformPos);
        buf.writeBoolean(payload.loadingRequired);
        buf.writeBoolean(payload.loadingDone);
    }

    private static ShuttleStatusPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int kind = buf.readVarInt();
        boolean routeExists = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        boolean redstonePowered = buf.readBoolean();
        boolean stopAfterReturn = buf.readBoolean();
        ShuttleState state = orDefault(ShuttleState.byName(ordinalName(ShuttleState.values(), buf.readVarInt())), ShuttleState.DISABLED);
        ShuttleError error = orDefault(ShuttleError.byName(ordinalName(ShuttleError.values(), buf.readVarInt())), ShuttleError.NONE);
        String dimA = buf.readUtf();
        BlockPos posA = buf.readBlockPos();
        String dimB = buf.readUtf();
        BlockPos posB = buf.readBlockPos();
        int dwellTicks = buf.readVarInt();
        long remainingDwell = buf.readLong();
        int reservePercent = buf.readVarInt();
        int currentMb = buf.readVarInt();
        int targetMb = buf.readVarInt();
        int requiredMb = buf.readVarInt();
        String fuelId = buf.readUtf();
        boolean rocketPresent = buf.readBoolean();
        boolean rocketBound = buf.readBoolean();
        int rocketStatus = buf.readByte();
        int side = buf.readByte();
        int bufferMb = buf.readVarInt();
        int bufferCapacity = buf.readVarInt();
        String bufferFluid = buf.readUtf();
        String alias = buf.readUtf(64);
        boolean loadingPlatformBound = buf.readBoolean();
        int loadingPlatformDirection = buf.readByte();
        BlockPos loadingPlatformPos = buf.readBlockPos();
        boolean loadingRequired = buf.readBoolean();
        boolean loadingDone = buf.readBoolean();
        return new ShuttleStatusPayload(pos, kind, routeExists, enabled, redstonePowered, stopAfterReturn, state, error,
                dimA, posA, dimB, posB,
                dwellTicks, remainingDwell, reservePercent, currentMb, targetMb, requiredMb, fuelId,
                rocketPresent, rocketBound, rocketStatus, side, bufferMb, bufferCapacity, bufferFluid, alias,
                loadingPlatformBound, loadingPlatformDirection, loadingPlatformPos,
                loadingRequired, loadingDone);
    }

    private static <T> String ordinalName(T[] values, int ordinal) {
        return ordinal >= 0 && ordinal < values.length ? values[ordinal].toString() : "";
    }

    private static <T> T orDefault(@Nullable T value, T fallback) {
        return value == null ? fallback : value;
    }

    /** 服务端直接把快照推给某个玩家。 */
    public static void sendTo(ServerPlayer player, ShuttleStatusPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
