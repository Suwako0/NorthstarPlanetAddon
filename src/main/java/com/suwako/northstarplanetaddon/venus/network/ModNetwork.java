package com.suwako.northstarplanetaddon.venus.network;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 网络注册（mod bus）。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ModNetwork {

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(BarometerPayload.TYPE, BarometerPayload.CODEC, BarometerPayload::handle);
        // 硫酸季风状态（WP-6.4）：客户端雾效 / 倒计时读这份包
        registrar.playToClient(AcidMonsoonPayload.TYPE, AcidMonsoonPayload.CODEC, AcidMonsoonPayload::handle);
    }

    private ModNetwork() {
    }
}
