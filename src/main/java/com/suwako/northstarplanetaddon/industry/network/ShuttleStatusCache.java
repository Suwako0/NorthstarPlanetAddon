package com.suwako.northstarplanetaddon.industry.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端状态快照缓存。
 *
 * <p>刻意不引用任何客户端渲染类（{@code Screen}/{@code GuiGraphics}），
 * 这样服务端加载本类也不会有问题；只有界面在客户端读它。</p>
 *
 * <p><b>键必须是 {@link GlobalPos}（维度 + 坐标）</b>：同一次游戏会话里玩家会跨维度往返
 * （月球 / 水星 / 火星 / 金星 / 云海 / 太空），旧实现只按 {@code BlockPos} 键控，
 * 于是「主世界 (0,64,0)」与「月球 (0,64,0)」共用一个槽位 —— 换维度后界面会先读到上一个
 * 维度的快照（状态/别名/进度全部错位），直到服务端推来新快照才恢复。</p>
 */
public final class ShuttleStatusCache {

    private static final Map<GlobalPos, ShuttleStatusPayload> CACHE = new ConcurrentHashMap<>();

    private ShuttleStatusCache() {
    }

    /** 收到服务端快照；{@code dimension} 为客户端当前维度（维度未知时丢弃，不入库）。 */
    public static void accept(@Nullable ResourceKey<Level> dimension, ShuttleStatusPayload payload) {
        if (dimension == null) {
            return;
        }
        CACHE.put(GlobalPos.of(dimension, payload.pos()), payload);
    }

    @Nullable
    public static ShuttleStatusPayload get(@Nullable ResourceKey<Level> dimension, BlockPos pos) {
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
