package com.suwako.northstarplanetaddon.industry.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.client.screen.RefuelingDockScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.ShuttleControllerScreen;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * 客户端装配（只在物理客户端加载）。
 *
 * <p>Dedicated Server 永远加载不到这个类：注解的 {@code value = Dist.CLIENT} 让 NeoForge
 * 在服务端跳过整个类，因此不会出现“服务端加载 Screen/渲染类”的崩溃。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class IndustryClientSetup {

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.REFUELING_DOCK.get(), RefuelingDockScreen::new);
        event.register(ModMenus.SHUTTLE_CONTROLLER.get(), ShuttleControllerScreen::new);
    }

    private IndustryClientSetup() {
    }
}
