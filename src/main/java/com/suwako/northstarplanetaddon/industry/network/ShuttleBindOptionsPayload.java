package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端 的「可绑定对象」列表（控制器界面用）。
 *
 * <ul>
 *   <li>{@link DockOption}：所有已登记过的火箭加注接口（别名 + 维度 + 坐标 + 已被谁绑定）；</li>
 *   <li>{@link RocketOption}：可绑定的火箭（火箭核心位置 + 维度 + 坐标 + 状态 + 不可用原因）。</li>
 * </ul>
 *
 * <p>只发标量与字符串，不发 Level / 实体引用。</p>
 */
public record ShuttleBindOptionsPayload(
        BlockPos controllerPos,
        /** 单调递增版本号，客户端据此决定是否重建列表按钮。 */
        long revision,
        List<DockOption> docks,
        List<RocketOption> rockets
) implements CustomPacketPayload {

    public static final Type<ShuttleBindOptionsPayload> TYPE = new Type<>(IndustryModule.id("shuttle_bind_options"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShuttleBindOptionsPayload> STREAM_CODEC =
            StreamCodec.of(ShuttleBindOptionsPayload::write, ShuttleBindOptionsPayload::read);

    /**
     * @param boundSide     0 = 本航线 A 端，1 = 本航线 B 端，2 = 被其它航线占用，-1 = 未绑定
     * @param ownerRouteId  占用它的航线 UUID（未绑定为空串）
     */
    public record DockOption(String alias, String dimension, int x, int y, int z, int boundSide, String ownerRouteId) {
    }

    /**
     * @param uuid      火箭实体 UUID（绑定凭据）
     * @param status    Northstar {@code LaunchStatus} 序号
     * @param problem   不可用原因（{@code ShuttleError} 序号；{@code NONE}=可用）
     * @param selected  是否是当前已绑定的火箭
     */
    public record RocketOption(String uuid, String dimension, int x, int y, int z,
                               int status, int problem, boolean selected) {
    }

    @Override
    public Type<ShuttleBindOptionsPayload> type() {
        return TYPE;
    }

    /** 服务端把列表推给某个玩家。 */
    public static void sendTo(net.minecraft.server.level.ServerPlayer player, ShuttleBindOptionsPayload payload) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload);
    }

    private static void write(RegistryFriendlyByteBuf buf, ShuttleBindOptionsPayload payload) {
        buf.writeBlockPos(payload.controllerPos);
        buf.writeVarLong(payload.revision);

        buf.writeVarInt(payload.docks.size());
        for (DockOption dock : payload.docks) {
            buf.writeUtf(dock.alias, 64);
            buf.writeUtf(dock.dimension, 128);
            buf.writeVarInt(dock.x);
            buf.writeVarInt(dock.y);
            buf.writeVarInt(dock.z);
            buf.writeByte(dock.boundSide);
            buf.writeUtf(dock.ownerRouteId, 64);
        }

        buf.writeVarInt(payload.rockets.size());
        for (RocketOption rocket : payload.rockets) {
            buf.writeUtf(rocket.uuid, 64);
            buf.writeUtf(rocket.dimension, 128);
            buf.writeVarInt(rocket.x);
            buf.writeVarInt(rocket.y);
            buf.writeVarInt(rocket.z);
            buf.writeByte(rocket.status);
            buf.writeByte(rocket.problem);
            buf.writeBoolean(rocket.selected);
        }
    }

    private static ShuttleBindOptionsPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos controllerPos = buf.readBlockPos();
        long revision = buf.readVarLong();

        int dockCount = buf.readVarInt();
        List<DockOption> docks = new ArrayList<>(dockCount);
        for (int i = 0; i < dockCount; i++) {
            docks.add(new DockOption(buf.readUtf(64), buf.readUtf(128), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readByte(), buf.readUtf(64)));
        }

        int rocketCount = buf.readVarInt();
        List<RocketOption> rockets = new ArrayList<>(rocketCount);
        for (int i = 0; i < rocketCount; i++) {
            rockets.add(new RocketOption(buf.readUtf(64), buf.readUtf(128), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readBoolean()));
        }

        return new ShuttleBindOptionsPayload(controllerPos, revision, docks, rockets);
    }
}
