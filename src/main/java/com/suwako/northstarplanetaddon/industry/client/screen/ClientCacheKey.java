package com.suwako.northstarplanetaddon.industry.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 客户端界面用的缓存索引键：把「当前维度」取出来，和方块坐标一起组成 {@code GlobalPos}。
 *
 * <p>三个快照缓存（{@link com.suwako.northstarplanetaddon.industry.network.ShuttleStatusCache} 等）
 * 都按「维度 + 坐标」键控 —— 同一次会话里玩家会跨维度往返，只按坐标键控会读到别的维度的旧快照。
 * 本类只在 {@code Dist.CLIENT} 加载，公共/服务端代码不会碰到 {@code net.minecraft.client.*}。</p>
 */
public final class ClientCacheKey {

    private ClientCacheKey() {
    }

    /** 客户端当前维度；界面打开时必然是某个真实维度，拿不到时返回 {@code null}（缓存查询按未命中处理）。 */
    @Nullable
    public static ResourceKey<Level> current() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.dimension();
    }
}
