package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 客户端渲染器注册（mod bus，仅客户端）。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.DEMON_MOTH.get(), DemonMothRenderer::new);
        event.registerEntityRenderer(ModEntities.ARES.get(), AresRenderer::new);
        event.registerEntityRenderer(ModEntities.RUST_SCORPION.get(), RustScorpionRenderer::new);
        event.registerEntityRenderer(ModEntities.ICE_GRUB.get(), IceGrubRenderer::new);
    }

    private ClientSetup() {
    }
}
