package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端「可绑定对象列表」缓存（按控制器方块坐标索引）。
 *
 * <p>和 {@link ShuttleStatusCache} 一样刻意不引用任何客户端渲染类。</p>
 */
public final class ShuttleBindOptionsCache {

    private static final Map<BlockPos, ShuttleBindOptionsPayload> CACHE = new ConcurrentHashMap<>();

    private ShuttleBindOptionsCache() {
    }

    public static void accept(ShuttleBindOptionsPayload payload) {
        CACHE.put(payload.controllerPos(), payload);
    }

    @Nullable
    public static ShuttleBindOptionsPayload get(BlockPos pos) {
        return CACHE.get(pos);
    }

    public static void drop(BlockPos pos) {
        CACHE.remove(pos);
    }
}
