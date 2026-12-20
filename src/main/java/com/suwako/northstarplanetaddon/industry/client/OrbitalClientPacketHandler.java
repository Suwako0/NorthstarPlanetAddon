package com.suwako.northstarplanetaddon.industry.client;

import com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalOreHighlightRenderer;
import com.suwako.northstarplanetaddon.industry.client.screen.OrbitalDesignatorWheelScreen;
import com.suwako.northstarplanetaddon.industry.network.OpenOrbitalWheelPayload;
import com.suwako.northstarplanetaddon.industry.network.OrbitalOreHighlightPayload;
import net.minecraft.client.Minecraft;

/**
 * 轨道系统客户端网络包分发桥（与服务端注册类解耦，避免专用服务端加载客户端类）。
 */
public final class OrbitalClientPacketHandler {

    private OrbitalClientPacketHandler() {
    }

    public static void handleOreHighlight(OrbitalOreHighlightPayload payload) {
        OrbitalOreHighlightRenderer.accept(payload);
    }

    public static void handleOpenWheel(OpenOrbitalWheelPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        mc.setScreen(new OrbitalDesignatorWheelScreen(
                payload.hand(),
                payload.selectedPayload(),
                payload.stockByPayload(),
                payload.maxCapacity()));
    }
}
