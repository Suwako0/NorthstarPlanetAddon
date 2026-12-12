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
