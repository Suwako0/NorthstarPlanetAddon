package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端：火箭装卸平台状态快照缓存。
 *
 * <p>刻意不引用任何客户端渲染类，服务端加载本类也不会出问题。</p>
 */
public final class RocketLoadingPlatformStatusCache {

    private static final Map<BlockPos, RocketLoadingPlatformStatusPayload> CACHE = new ConcurrentHashMap<>();

    private RocketLoadingPlatformStatusCache() {
    }

    public static void accept(RocketLoadingPlatformStatusPayload payload) {
        CACHE.put(payload.pos(), payload);
    }

    @Nullable
    public static RocketLoadingPlatformStatusPayload get(BlockPos pos) {
        return CACHE.get(pos);
    }

    public static void drop(BlockPos pos) {
        CACHE.remove(pos);
    }
}
