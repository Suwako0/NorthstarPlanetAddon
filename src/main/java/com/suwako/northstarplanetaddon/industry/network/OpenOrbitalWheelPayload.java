package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端 → 客户端：打开轨道定位信标轮盘选择界面，附带实时全局轨道库存快照。
 */
public record OpenOrbitalWheelPayload(
        InteractionHand hand,
        ResourceLocation selectedPayload,
        Map<ResourceLocation, Integer> stockByPayload,
        int maxCapacity
) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<OpenOrbitalWheelPayload> TYPE =
            new CustomPacketPayload.Type<>(IndustryModule.id("open_orbital_wheel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenOrbitalWheelPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBoolean(p.hand == InteractionHand.MAIN_HAND);
                        buf.writeResourceLocation(p.selectedPayload);
                        buf.writeVarInt(p.stockByPayload.size());
                        for (Map.Entry<ResourceLocation, Integer> e : p.stockByPayload.entrySet()) {
                            buf.writeResourceLocation(e.getKey());
                            buf.writeVarInt(Math.max(0, e.getValue()));
                        }
                        buf.writeVarInt(Math.max(1, p.maxCapacity));
                    },
                    buf -> {
                        InteractionHand hand = buf.readBoolean()
                                ? InteractionHand.MAIN_HAND
                                : InteractionHand.OFF_HAND;
                        ResourceLocation selected = buf.readResourceLocation();
                        int count = Math.min(64, Math.max(0, buf.readVarInt()));
                        Map<ResourceLocation, Integer> map = new LinkedHashMap<>(count);
                        for (int i = 0; i < count; i++) {
                            ResourceLocation id = buf.readResourceLocation();
                            int qty = Math.max(0, buf.readVarInt());
                            map.put(id, qty);
                        }
                        int cap = Math.max(1, buf.readVarInt());
                        return new OpenOrbitalWheelPayload(hand, selected, Map.copyOf(map), cap);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
