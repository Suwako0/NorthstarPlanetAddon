package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.venus.network.ClientMonsoonCache;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * 客户端季风缓存的生命周期（WP-9 / 9.1.7）。
 *
 * <p>{@link ClientMonsoonCache} 是进程内静态状态，退出服务器时不清空的话，换一个存档 / 换一个
 * 服务器后 HUD 会先显示上一个服务器最后的季风状态（甚至别的服务器正在下雨），直到服务端推来
 * 新包才纠正 —— 多人服上等于泄露上一个服的数据。</p>
 *
 * <p>本类只在 {@code Dist.CLIENT} 加载，服务端不会碰 {@code net.neoforged.neoforge.client.*}。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class VenusClientCacheReset {

    private VenusClientCacheReset() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientMonsoonCache.reset();
    }
}
