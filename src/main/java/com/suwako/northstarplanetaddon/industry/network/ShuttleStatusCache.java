package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端状态快照缓存。
 *
 * <p>刻意不引用任何客户端渲染类（{@code Screen}/{@code GuiGraphics}），
 * 这样服务端加载本类也不会有问题；只有界面在客户端读它。</p>
 */
public final class ShuttleStatusCache {

    private static final Map<BlockPos, ShuttleStatusPayload> CACHE = new ConcurrentHashMap<>();

    private ShuttleStatusCache() {
    }

    public static void accept(ShuttleStatusPayload payload) {
        CACHE.put(payload.pos(), payload);
    }

    @Nullable
    public static ShuttleStatusPayload get(BlockPos pos) {
        return CACHE.get(pos);
    }

    public static void drop(BlockPos pos) {
        CACHE.remove(pos);
    }
}
