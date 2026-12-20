package com.suwako.northstarplanetaddon.industry.network;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：轨道声呐勘探柱探测到的矿石位置透视高亮包。
 *
 * <p>直接把矿脉内实际矿石方块坐标与对应高亮色发往客户端，由客户端渲染穿墙 3D 线框与微光填充，
 * 不再向聊天栏刷屏发送矿物坐标。</p>
 */
public record OrbitalOreHighlightPayload(
        List<BlockPos> positions,
        List<Integer> colors,
        int durationTicks
) implements CustomPacketPayload {

    private static final int MAX_ENTRIES = 256;

    public static final CustomPacketPayload.Type<OrbitalOreHighlightPayload> TYPE =
            new CustomPacketPayload.Type<>(IndustryModule.id("orbital_ore_highlight"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OrbitalOreHighlightPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        int count = Math.min(MAX_ENTRIES,
                                Math.min(payload.positions.size(), payload.colors.size()));
                        buf.writeVarInt(count);
                        for (int i = 0; i < count; i++) {
                            buf.writeBlockPos(payload.positions.get(i));
                            buf.writeInt(payload.colors.get(i));
                        }
                        buf.writeVarInt(Math.max(1, payload.durationTicks));
                    },
                    buf -> {
                        int count = Math.min(MAX_ENTRIES, Math.max(0, buf.readVarInt()));
                        List<BlockPos> posList = new ArrayList<>(count);
                        List<Integer> colList = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            posList.add(buf.readBlockPos());
                            colList.add(buf.readInt());
                        }
                        int duration = Math.max(1, buf.readVarInt());
                        return new OrbitalOreHighlightPayload(List.copyOf(posList), List.copyOf(colList), duration);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
