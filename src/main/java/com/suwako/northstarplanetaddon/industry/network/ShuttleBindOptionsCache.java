package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端「可绑定对象列表」缓存（按「维度 + 控制器方块坐标」索引）。
 *
 * <p>和 {@link ShuttleStatusCache} 一样刻意不引用任何客户端渲染类。键同样必须是
 * {@link GlobalPos}：跨维度后同一个 {@code BlockPos} 会指向另一台控制器。</p>
 */
public final class ShuttleBindOptionsCache {

    private static final Map<GlobalPos, ShuttleBindOptionsPayload> CACHE = new ConcurrentHashMap<>();

    private ShuttleBindOptionsCache() {
    }

    public static void accept(@Nullable ResourceKey<Level> dimension, ShuttleBindOptionsPayload payload) {
        if (dimension == null) {
            return;
        }
        CACHE.put(GlobalPos.of(dimension, payload.controllerPos()), payload);
    }

    @Nullable
    public static ShuttleBindOptionsPayload get(@Nullable ResourceKey<Level> dimension, BlockPos pos) {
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
