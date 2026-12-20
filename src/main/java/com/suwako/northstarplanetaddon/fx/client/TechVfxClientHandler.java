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
            case TechVfxPayload.KIND_CLOCKWORK_SIGIL -> TechVfxManager.Kind.CLOCKWORK_SIGIL;
            case TechVfxPayload.KIND_CLOCKWORK_BURST -> TechVfxManager.Kind.CLOCKWORK_BURST;
            case TechVfxPayload.KIND_DASH_TRAIL -> TechVfxManager.Kind.DASH_TRAIL;
            case TechVfxPayload.KIND_FROST_SIGIL -> TechVfxManager.Kind.FROST_SIGIL;
            case TechVfxPayload.KIND_SOLAR_SIGIL -> TechVfxManager.Kind.SOLAR_SIGIL;
            case TechVfxPayload.KIND_ICE_SPIKE -> TechVfxManager.Kind.ICE_SPIKE;
            case TechVfxPayload.KIND_DUAL_CONVERGENCE -> TechVfxManager.Kind.DUAL_CONVERGENCE;
            case TechVfxPayload.KIND_STEAM_GEYSER -> TechVfxManager.Kind.STEAM_GEYSER;
            case TechVfxPayload.KIND_FORGE_CRATER -> TechVfxManager.Kind.FORGE_CRATER;
            case TechVfxPayload.KIND_CLOUD_SIGIL -> TechVfxManager.Kind.CLOUD_SIGIL;
            case TechVfxPayload.KIND_CLOUD_BURST -> TechVfxManager.Kind.CLOUD_BURST;
            case TechVfxPayload.KIND_CLOUD_WAKE -> TechVfxManager.Kind.CLOUD_WAKE;
            case TechVfxPayload.KIND_CLOUD_GALE_ARC -> TechVfxManager.Kind.CLOUD_GALE_ARC;
            case TechVfxPayload.KIND_ACID_SIGIL -> TechVfxManager.Kind.ACID_SIGIL;
            case TechVfxPayload.KIND_ACID_WAVE_ARC -> TechVfxManager.Kind.ACID_WAVE_ARC;
            case TechVfxPayload.KIND_ACID_NEEDLE_RAY -> TechVfxManager.Kind.ACID_NEEDLE_RAY;
            case TechVfxPayload.KIND_ACID_BURST -> TechVfxManager.Kind.ACID_BURST;
            case TechVfxPayload.KIND_PHOSPHOROS_CONE_TELEGRAPH -> TechVfxManager.Kind.PHOSPHOROS_CONE_TELEGRAPH;
            case TechVfxPayload.KIND_PHOSPHOROS_BEAM_TELEGRAPH -> TechVfxManager.Kind.PHOSPHOROS_BEAM_TELEGRAPH;
            case TechVfxPayload.KIND_PHOSPHOROS_STAR_LANCE -> TechVfxManager.Kind.PHOSPHOROS_STAR_LANCE;
            case TechVfxPayload.KIND_PHOSPHOROS_ACID_POOL -> TechVfxManager.Kind.PHOSPHOROS_ACID_POOL;
            case TechVfxPayload.KIND_PHOSPHOROS_ASTROLABE_DOMAIN -> TechVfxManager.Kind.PHOSPHOROS_ASTROLABE_DOMAIN;
            case TechVfxPayload.KIND_PHOSPHOROS_NOVA_FLARE -> TechVfxManager.Kind.PHOSPHOROS_NOVA_FLARE;
            case TechVfxPayload.KIND_THERMOBARIC_BLAST -> TechVfxManager.Kind.THERMOBARIC_BLAST;
            case TechVfxPayload.KIND_CLUSTER_SUBMUNITION -> TechVfxManager.Kind.CLUSTER_SUBMUNITION;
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
