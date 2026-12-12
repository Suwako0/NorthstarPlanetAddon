package com.suwako.northstarplanetaddon.venus.network;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 硫酸季风状态包（服务端 → 客户端，WP-6.4）。
 *
 * <p>季风不借用原版天气（原因见 {@code world.AcidMonsoonManager} 的类注释），客户端也就
 * 无法从 {@code ClientLevel.isRaining()} 推出任何东西，只能读这份包。</p>
 *
 * @param active         当前是否处于季风
 * @param remainingTicks 剩余 tick
 * @param daysToNext     距离下一次自然季风的游戏天数（0 = 正在下）
 */
public record AcidMonsoonPayload(boolean active, int remainingTicks, int daysToNext)
        implements CustomPacketPayload {

    public static final Type<AcidMonsoonPayload> TYPE = new Type<>(VenusModule.id("acid_monsoon"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AcidMonsoonPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, AcidMonsoonPayload::active,
            ByteBufCodecs.VAR_INT, AcidMonsoonPayload::remainingTicks,
            ByteBufCodecs.VAR_INT, AcidMonsoonPayload::daysToNext,
            AcidMonsoonPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AcidMonsoonPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientMonsoonCache.update(payload));
    }
}
