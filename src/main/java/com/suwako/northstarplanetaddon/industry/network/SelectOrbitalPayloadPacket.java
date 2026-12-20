package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * 客户端 → 服务端：玩家在轨道定位信标轮盘中确认选中的载荷 ID。
 */
public record SelectOrbitalPayloadPacket(
        InteractionHand hand,
        ResourceLocation payloadId
) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SelectOrbitalPayloadPacket> TYPE =
            new CustomPacketPayload.Type<>(IndustryModule.id("select_orbital_payload"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SelectOrbitalPayloadPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBoolean(p.hand == InteractionHand.MAIN_HAND);
                        buf.writeResourceLocation(p.payloadId);
                    },
                    buf -> new SelectOrbitalPayloadPacket(
                            buf.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                            buf.readResourceLocation())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
