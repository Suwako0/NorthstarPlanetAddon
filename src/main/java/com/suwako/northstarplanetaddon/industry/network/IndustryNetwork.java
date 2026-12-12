package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleControllerService;
import net.minecraft.server.level.ServerPlayer;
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

        registrar.playToClient(ShuttleStatusPayload.TYPE, ShuttleStatusPayload.STREAM_CODEC,
                (payload, context) -> {
                    // 缓存按「维度 + 坐标」键控：维度必须在网络线程里取（enqueueWork 之后上下文已失效），
                    // 客户端此时一定拿得到玩家所在维度。
                    var dimension = context.player().level().dimension();
                    context.enqueueWork(() -> ShuttleStatusCache.accept(dimension, payload));
                });

        registrar.playToClient(ShuttleBindOptionsPayload.TYPE, ShuttleBindOptionsPayload.STREAM_CODEC,
                (payload, context) -> {
                    var dimension = context.player().level().dimension();
                    context.enqueueWork(() -> ShuttleBindOptionsCache.accept(dimension, payload));
                });

        // 火箭装卸平台的界面快照（绑定 / 模式 / 等待时长 / 进度）。
        registrar.playToClient(RocketLoadingPlatformStatusPayload.TYPE, RocketLoadingPlatformStatusPayload.STREAM_CODEC,
                (payload, context) -> {
                    var dimension = context.player().level().dimension();
                    context.enqueueWork(() -> RocketLoadingPlatformStatusCache.accept(dimension, payload));
                });

        // 工业原件的右键交互在方块自己的 useItemOn 里完成（扳手交给 Create 的扳手物品），
        // 不再需要客户端长按判定与 C2S 交互包。
        registrar.playToServer(ShuttleActionPayload.TYPE, ShuttleActionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ShuttleControllerService.handleAction(player, payload);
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

    private IndustryNetwork() {
    }
}
