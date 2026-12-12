package com.suwako.northstarplanetaddon.fx.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 客户端镜头震动管理器（按距离衰减 + 平滑阻尼）。
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class CameraShakeManager {

    private static float intensity;
    private static int remainingTicks;
    private static int totalTicks;
    private static float phase;

    private CameraShakeManager() {
    }

    /** 在世界坐标处触发一次按距离衰减的镜头震动。 */
    public static void triggerAt(double x, double y, double z, float rawIntensity, float radius, int durationTicks) {
        if (rawIntensity <= 0.0F || durationTicks <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Vec3 pos = mc.player.position();
        double dist = Math.sqrt(pos.distanceToSqr(x, y, z));
        float maxRadius = Math.max(4.0F, radius);
        if (dist >= maxRadius) {
            return;
        }
        float atten = 1.0F - (float) (dist / maxRadius);
        float scaled = Mth.clamp(rawIntensity * atten * atten, 0.0F, 1.5F);
        if (scaled <= 0.01F) {
            return;
        }
        if (scaled >= intensity || remainingTicks <= 0) {
            intensity = scaled;
            remainingTicks = durationTicks;
            totalTicks = durationTicks;
        } else {
            intensity = Math.min(1.5F, intensity + scaled * 0.35F);
            remainingTicks = Math.max(remainingTicks, durationTicks);
            totalTicks = Math.max(totalTicks, remainingTicks);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (remainingTicks > 0) {
            remainingTicks--;
            phase += 1.65F;
            if (remainingTicks <= 0) {
                intensity = 0.0F;
                totalTicks = 0;
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (remainingTicks <= 0 || intensity <= 0.005F || totalTicks <= 0) {
            return;
        }
        float pt = (float) event.getPartialTick();
        float frac = Mth.clamp((remainingTicks - pt) / (float) totalTicks, 0.0F, 1.0F);
        float amp = intensity * frac * frac;
        float t = phase + pt * 1.65F;

        float pitchOff = (Mth.sin(t * 2.7F) * 0.65F + Mth.cos(t * 5.1F) * 0.35F) * amp * 2.4F;
        float yawOff = (Mth.cos(t * 2.3F) * 0.65F + Mth.sin(t * 4.7F) * 0.35F) * amp * 2.0F;
        float rollOff = Mth.sin(t * 3.1F) * amp * 2.8F;

        event.setPitch(event.getPitch() + pitchOff);
        event.setYaw(event.getYaw() + yawOff);
        event.setRoll(event.getRoll() + rollOff);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        intensity = 0.0F;
        remainingTicks = 0;
        totalTicks = 0;
    }
}
