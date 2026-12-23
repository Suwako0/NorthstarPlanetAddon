package com.suwako.northstarplanetaddon.moon.entity;

import net.minecraft.util.Mth;

/** Per-deer visual state. Advance once per client tick, interpolate for every render pass. */
public final class MoonDeerMotion {
    private float cycle, advance;
    private float weight, previousWeight, gallop, previousGallop;
    private float yaw, previousYaw, pitch, previousPitch;
    private int lookDelay;

    void tick(double distance, NMACombatAnimation action, boolean immobile, boolean attacking,
              float targetYaw, float targetPitch) {
        previousWeight = weight;
        previousGallop = gallop;
        previousYaw = yaw;
        previousPitch = pitch;

        // Dash and entrance have authored strides. Shadow teleports, meteor leaves the ground.
        boolean scripted = switch (action) {
            case DASH, ENTRANCE, SHADOW, METEOR -> true;
            default -> false;
        };
        float speed = immobile || scripted || distance > 1.25 ? 0 : (float) distance;
        weight = Mth.approach(weight, Mth.clamp((speed - 0.003F) / 0.055F, 0, 1), 0.45F);
        gallop = Mth.approach(gallop, Mth.clamp((speed - 0.13F) / 0.10F, 0, 1), 0.25F);
        cycle = (cycle + advance) % 1;
        // One full stride covers ~2 blocks at a walk and ~3.6 at a gallop.
        advance = Math.min(0.18F, speed / Mth.lerp(gallop, 2.0F, 3.6F));

        // A vanilla swing lasts six ticks. Keep the gaze out of the cut's follow-through too.
        if (attacking) lookDelay = 6;
        else if (lookDelay > 0) lookDelay--;
        boolean look = !immobile && action == NMACombatAnimation.IDLE && lookDelay == 0;
        yaw = Mth.approach(yaw, look ? Mth.clamp(Mth.wrapDegrees(targetYaw), -24, 24) : 0, 4);
        pitch = Mth.approach(pitch, look ? Mth.clamp(targetPitch, -12, 12) : 0, 2.5F);
    }

    public boolean inMelee() {
        return lookDelay > 0;
    }

    public float phase(float partial) {
        return (cycle + advance * partial) % 1;
    }

    public float weight(float partial) {
        return Mth.lerp(partial, previousWeight, weight);
    }

    public float gallop(float partial) {
        return Mth.lerp(partial, previousGallop, gallop);
    }

    public float yaw(float partial) {
        return Mth.lerp(partial, previousYaw, yaw) * Mth.DEG_TO_RAD;
    }

    public float pitch(float partial) {
        return Mth.lerp(partial, previousPitch, pitch) * Mth.DEG_TO_RAD;
    }
}
