package com.suwako.northstarplanetaddon.fx.network;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端 → 客户端：单条紧凑的 3D 科技风几何特效 + 镜头震动触发载荷。
 */
public record TechVfxPayload(
        byte kindId,
        double x,
        double y,
        double z,
        float paramA,
        float paramB,
        float paramC,
        int duration,
        int primaryColor,
        int secondaryColor,
        float shakeIntensity,
        float shakeRadius
) implements CustomPacketPayload {

    public static final byte KIND_TARGET_BEACON = 0;
    public static final byte KIND_PLASMA_PILLAR = 1;
    public static final byte KIND_SHOCKWAVE_RING = 2;
    public static final byte KIND_WARP_MATRIX = 3;
    public static final byte KIND_SLASH_ARC = 4;
    public static final byte KIND_SHIELD_RIPPLE = 5;
    public static final byte KIND_ENERGY_BURST = 6;
    public static final byte KIND_SHAKE_ONLY = 7;
    public static final byte KIND_LUNAR_SIGIL = 8;
    public static final byte KIND_CELESTIAL_BURST = 9;
    public static final byte KIND_MOONBEAM_RAY = 10;
    public static final byte KIND_CLOCKWORK_SIGIL = 11;
    public static final byte KIND_CLOCKWORK_BURST = 12;
    public static final byte KIND_DASH_TRAIL = 13;
    public static final byte KIND_FROST_SIGIL = 14;
    public static final byte KIND_SOLAR_SIGIL = 15;
    public static final byte KIND_ICE_SPIKE = 16;
    public static final byte KIND_DUAL_CONVERGENCE = 17;
    public static final byte KIND_STEAM_GEYSER = 18;
    public static final byte KIND_FORGE_CRATER = 19;
    public static final byte KIND_CLOUD_SIGIL = 20;
    public static final byte KIND_CLOUD_BURST = 21;
    public static final byte KIND_CLOUD_WAKE = 22;
    public static final byte KIND_CLOUD_GALE_ARC = 23;
    public static final byte KIND_ACID_SIGIL = 24;
    public static final byte KIND_ACID_WAVE_ARC = 25;
    public static final byte KIND_ACID_NEEDLE_RAY = 26;
    public static final byte KIND_ACID_BURST = 27;
    public static final byte KIND_PHOSPHOROS_CONE_TELEGRAPH = 28;
    public static final byte KIND_PHOSPHOROS_BEAM_TELEGRAPH = 29;
    public static final byte KIND_PHOSPHOROS_STAR_LANCE = 30;
    public static final byte KIND_PHOSPHOROS_ACID_POOL = 31;
    public static final byte KIND_PHOSPHOROS_ASTROLABE_DOMAIN = 32;
    public static final byte KIND_PHOSPHOROS_NOVA_FLARE = 33;
    public static final byte KIND_THERMOBARIC_BLAST = 34;
    public static final byte KIND_CLUSTER_SUBMUNITION = 35;

    public static final CustomPacketPayload.Type<TechVfxPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, "tech_vfx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TechVfxPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeByte(p.kindId);
                        buf.writeDouble(p.x);
                        buf.writeDouble(p.y);
                        buf.writeDouble(p.z);
                        buf.writeFloat(p.paramA);
                        buf.writeFloat(p.paramB);
                        buf.writeFloat(p.paramC);
                        buf.writeVarInt(p.duration);
                        buf.writeInt(p.primaryColor);
                        buf.writeInt(p.secondaryColor);
                        buf.writeFloat(p.shakeIntensity);
                        buf.writeFloat(p.shakeRadius);
                    },
                    buf -> new TechVfxPayload(
                            buf.readByte(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readVarInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readFloat(),
                            buf.readFloat()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
