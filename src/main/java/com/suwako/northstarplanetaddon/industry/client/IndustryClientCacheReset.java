package com.suwako.northstarplanetaddon.industry.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.network.RocketLoadingPlatformStatusCache;
import com.suwako.northstarplanetaddon.industry.network.ShuttleBindOptionsCache;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusCache;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * 客户端缓存生命周期。
 *
 * <p>三个自动航线 / 装卸平台快照缓存都按 {@code GlobalPos} 键控，<b>必须</b>在退出服务器时清空：
 * 换一个服务器（或单机换一个存档）后同一个坐标会命中上一个服务器的旧快照，界面会先显示他人的
 * 航线状态/别名，直到服务端推来新快照才纠正 —— 这在多人服上等于泄露上一个服的数据。</p>
 *
 * <p>本类只在 {@code Dist.CLIENT} 加载，服务端不会碰 {@code net.neoforged.neoforge.client.*}。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class IndustryClientCacheReset {

    private IndustryClientCacheReset() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ShuttleStatusCache.clear();
        ShuttleBindOptionsCache.clear();
        RocketLoadingPlatformStatusCache.clear();
    }
}
