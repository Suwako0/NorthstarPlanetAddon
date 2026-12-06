package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 服务端 → 客户端：火箭装卸平台界面快照。
 *
 * <p><b>这是界面上所有文字的唯一来源</b>。刻意不用 {@code ContainerData}：
 * 数据槽的 {@code get()} 两端语义不同（服务端读方块实体、客户端读同步值），
 * 一旦实现成"两端都读方块实体"，客户端就会读到自己的空方块实体，
 * 出现"控制器说已绑定、平台说未被绑定"这种自相矛盾的显示（实测踩过）。</p>
 *
 * <p>只发标量，不发 Level / BlockEntity 引用。</p>
 */
public record RocketLoadingPlatformStatusPayload(
        BlockPos pos,
        /** 是否已绑定控制器。 */
        boolean bound,
        /** 0 = 卸货（UNLOAD），1 = 装货（LOAD）。 */
        int mode,
        /** 装卸等待时长（秒，10–60）。 */
        int waitSeconds,
        /** 等待剩余 tick。 */
        int remainingTicks,
        /** 本周期是否已完成（就是返回给控制器的「装卸完成」结果）。 */
        boolean done,
        /** 是否识别到停靠火箭。 */
        boolean rocketPresent,
        /** 火箭动态结构里的「物品保险库」数量。 */
        int vaultCount,
        /** 本周期已搬运的保险库格数。 */
        int movedCount,
        /** 绑定的控制器坐标（"x, y, z"；未绑定为空串）。 */
        String controllerPos,
        /** 卸货模式下缓存未清空 → 平台在等玩家/管道把货取走。 */
        boolean cacheBlocked,
        /** 本周期是否已经开始（含等待阶段）。 */
        boolean working,
        /** 缓存里现有的物品总数。 */
        int cachedItems
) implements CustomPacketPayload {

    public static final Type<RocketLoadingPlatformStatusPayload> TYPE =
            new Type<>(IndustryModule.id("loading_platform_status"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RocketLoadingPlatformStatusPayload> STREAM_CODEC =
            StreamCodec.of(RocketLoadingPlatformStatusPayload::write, RocketLoadingPlatformStatusPayload::read);

    @Override
    public Type<RocketLoadingPlatformStatusPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, RocketLoadingPlatformStatusPayload payload) {
        buf.writeBlockPos(payload.pos);
        buf.writeBoolean(payload.bound);
        buf.writeVarInt(payload.mode);
        buf.writeVarInt(payload.waitSeconds);
        buf.writeVarInt(Math.max(0, payload.remainingTicks));
        buf.writeBoolean(payload.done);
        buf.writeBoolean(payload.rocketPresent);
        buf.writeVarInt(Math.max(0, payload.vaultCount));
        buf.writeVarInt(Math.max(0, payload.movedCount));
        buf.writeUtf(payload.controllerPos, 64);
        buf.writeBoolean(payload.cacheBlocked);
        buf.writeBoolean(payload.working);
        buf.writeVarInt(Math.max(0, payload.cachedItems));
    }

    private static RocketLoadingPlatformStatusPayload read(RegistryFriendlyByteBuf buf) {
        return new RocketLoadingPlatformStatusPayload(
                buf.readBlockPos(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readUtf(64),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt());
    }

    public static void sendTo(ServerPlayer player, RocketLoadingPlatformStatusPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
