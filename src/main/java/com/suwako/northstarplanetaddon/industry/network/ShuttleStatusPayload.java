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
        String alias
) implements CustomPacketPayload {

    public static final int KIND_CONTROLLER = 0;
    public static final int KIND_DOCK = 1;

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
    }

    private static ShuttleStatusPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int kind = buf.readVarInt();
        boolean routeExists = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        boolean redstonePowered = buf.readBoolean();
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
        return new ShuttleStatusPayload(pos, kind, routeExists, enabled, redstonePowered, state, error,
                dimA, posA, dimB, posB,
                dwellTicks, remainingDwell, reservePercent, currentMb, targetMb, requiredMb, fuelId,
                rocketPresent, rocketBound, rocketStatus, side, bufferMb, bufferCapacity, bufferFluid, alias);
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
