package com.suwako.northstarplanetaddon.fx.client;

import com.suwako.northstarplanetaddon.fx.network.TechVfxPayload;

/** 客户端载荷分发桥，与服务端网络类解耦。 */
public final class TechVfxClientHandler {

    private TechVfxClientHandler() {
    }

    public static void handle(TechVfxPayload p) {
        TechVfxManager.Kind kind = switch (p.kindId()) {
            case TechVfxPayload.KIND_TARGET_BEACON -> TechVfxManager.Kind.TARGET_BEACON;
            case TechVfxPayload.KIND_PLASMA_PILLAR -> TechVfxManager.Kind.PLASMA_PILLAR;
            case TechVfxPayload.KIND_SHOCKWAVE_RING -> TechVfxManager.Kind.SHOCKWAVE_RING;
            case TechVfxPayload.KIND_WARP_MATRIX -> TechVfxManager.Kind.WARP_MATRIX;
            case TechVfxPayload.KIND_SLASH_ARC -> TechVfxManager.Kind.SLASH_ARC;
            case TechVfxPayload.KIND_SHIELD_RIPPLE -> TechVfxManager.Kind.SHIELD_RIPPLE;
            case TechVfxPayload.KIND_ENERGY_BURST -> TechVfxManager.Kind.ENERGY_BURST;
            case TechVfxPayload.KIND_LUNAR_SIGIL -> TechVfxManager.Kind.LUNAR_SIGIL;
            case TechVfxPayload.KIND_CELESTIAL_BURST -> TechVfxManager.Kind.CELESTIAL_BURST;
            case TechVfxPayload.KIND_MOONBEAM_RAY -> TechVfxManager.Kind.MOONBEAM_RAY;
            default -> null;
        };
        if (kind != null) {
            TechVfxManager.add(kind, p.x(), p.y(), p.z(),
                    p.paramA(), p.paramB(), p.paramC(),
                    p.duration(), p.primaryColor(), p.secondaryColor());
        }
        if (p.shakeIntensity() > 0.0F) {
            int shakeTicks = Math.max(8, Math.min(30, p.duration()));
            CameraShakeManager.triggerAt(p.x(), p.y(), p.z(), p.shakeIntensity(), p.shakeRadius(), shakeTicks);
        }
    }
}
