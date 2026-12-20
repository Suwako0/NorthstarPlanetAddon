package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.client.OrbitalClientPacketHandler;
import com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleControllerService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 工业线网络注册。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class IndustryNetwork {

    private static final String PROTOCOL_VERSION = "1";

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // WP-9（9.2.1）：处理器在网络线程里取上下文（Netty 线程）拿到的是**那一刻**的玩家引用，
        // 玩家在这之后掉线 / 换维度会让 `context.player().level()` 直接 NPE。
        // 统一挪进 enqueueWork（主线程）再读，并补非空保护。
        // 注意：playToClient 在客户端线程执行，context.player() 是 LocalPlayer（Player），绝不是 ServerPlayer。
        registrar.playToClient(ShuttleStatusPayload.TYPE, ShuttleStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> handleClientStatus(context.player(), payload)));

        registrar.playToClient(ShuttleBindOptionsPayload.TYPE, ShuttleBindOptionsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> handleClientBindOptions(context.player(), payload)));

        // 火箭装卸平台的界面快照（绑定 / 模式 / 等待时长 / 进度）。
        registrar.playToClient(RocketLoadingPlatformStatusPayload.TYPE, RocketLoadingPlatformStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> handleClientLoadingStatus(context.player(), payload)));

        // 工业原件的右键交互在方块自己的 useItemOn 里完成（扳手交给 Create 的扳手物品），
        // 不再需要客户端长按判定与 C2S 交互包。
        registrar.playToServer(ShuttleActionPayload.TYPE, ShuttleActionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ShuttleControllerService.handleAction(player, payload);
                    }
                }));

        // 轨道声呐勘探柱：服务端 → 客户端 3D 透视矿物高亮
        registrar.playToClient(OrbitalOreHighlightPayload.TYPE, OrbitalOreHighlightPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> OrbitalClientPacketHandler.handleOreHighlight(payload)));

        // 轨道定位信标：服务端 → 客户端打开轮盘界面（附带实时轨道库存）
        registrar.playToClient(OpenOrbitalWheelPayload.TYPE, OpenOrbitalWheelPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> OrbitalClientPacketHandler.handleOpenWheel(payload)));

        // 轨道定位信标：客户端 → 服务端确认轮盘选中的载荷
        registrar.playToServer(SelectOrbitalPayloadPacket.TYPE, SelectOrbitalPayloadPacket.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        OrbitalDesignatorItem.handleWheelSelection(player, payload.hand(), payload.payloadId());
                    }
                }));
    }

    /** 供界面打开时立即请求一次快照（走 C2S）。 */
    public static void sendStatusRequest(net.minecraft.core.BlockPos pos) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new ShuttleActionPayload(pos, ShuttleActionPayload.ACTION_REQUEST_STATUS, 0));
    }

    /** 控制器界面：请求“可选加注接口 / 可选火箭”列表。 */
    public static void sendOptionsRequest(net.minecraft.core.BlockPos pos) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new ShuttleActionPayload(pos, ShuttleActionPayload.ACTION_REQUEST_OPTIONS, 0));
    }

    static boolean handleClientStatus(@org.jetbrains.annotations.Nullable Player player, ShuttleStatusPayload payload) {
        if (player == null || player.level() == null) {
            return false;
        }
        ShuttleStatusCache.accept(player.level().dimension(), payload);
        return true;
    }

    static boolean handleClientBindOptions(@org.jetbrains.annotations.Nullable Player player,
                                           ShuttleBindOptionsPayload payload) {
        if (player == null || player.level() == null) {
            return false;
        }
        ShuttleBindOptionsCache.accept(player.level().dimension(), payload);
        return true;
    }

    static boolean handleClientLoadingStatus(@org.jetbrains.annotations.Nullable Player player,
                                             RocketLoadingPlatformStatusPayload payload) {
        if (player == null || player.level() == null) {
            return false;
        }
        RocketLoadingPlatformStatusCache.accept(player.level().dimension(), payload);
        return true;
    }

    private IndustryNetwork() {
    }
}
