package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端：火箭装卸平台状态快照缓存。
 *
 * <p>刻意不引用任何客户端渲染类，服务端加载本类也不会出问题。键是 {@link GlobalPos}：
 * 平台可以分别搭在月球 / 金星云海 / 火星，只按 {@code BlockPos} 键控会跨维度串味。</p>
 */
public final class RocketLoadingPlatformStatusCache {

    private static final Map<GlobalPos, RocketLoadingPlatformStatusPayload> CACHE = new ConcurrentHashMap<>();

    private RocketLoadingPlatformStatusCache() {
    }

    public static void accept(@Nullable ResourceKey<Level> dimension, RocketLoadingPlatformStatusPayload payload) {
        if (dimension == null) {
            return;
        }
        CACHE.put(GlobalPos.of(dimension, payload.pos()), payload);
    }

    @Nullable
    public static RocketLoadingPlatformStatusPayload get(@Nullable ResourceKey<Level> dimension, BlockPos pos) {
        return dimension == null ? null : CACHE.get(GlobalPos.of(dimension, pos));
    }

    public static void drop(@Nullable ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension != null) {
            CACHE.remove(GlobalPos.of(dimension, pos));
        }
    }

    /** 退出服务器时清空（{@code ClientPlayerNetworkEvent.LoggingOut} 调用）。 */
    public static void clear() {
        CACHE.clear();
    }
}
