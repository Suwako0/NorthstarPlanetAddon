package com.suwako.northstarplanetaddon.common;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 全模组 Boss 血条（{@link ServerBossEvent}）生命周期兜底注册表。
 *
 * <p>解决「Boss 击杀玩家后旧血条残留、再次进入战斗时又多出一条新血条」问题：</p>
 * <ul>
 *   <li>玩家死亡瞬间立刻从所有活动 Boss 血条中移除该玩家（发送移除包），不等区块卸载或下一次 20 tick 轮询；</li>
 *   <li>玩家重生、切换维度、登出时同样清理残留订阅，防止换实例或跨维度后客户端遗留孤儿血条；</li>
 *   <li>使用 {@link WeakHashMap} 弱引用集合，避免测试或未加入世界的实体导致内存泄漏。</li>
 * </ul>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID)
public final class BossBarRegistry {

    private static final Set<ServerBossEvent> ACTIVE_EVENTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private BossBarRegistry() {
    }

    public static void register(ServerBossEvent event) {
        if (event != null) {
            ACTIVE_EVENTS.add(event);
        }
    }

    public static void unregister(ServerBossEvent event) {
        if (event != null) {
            ACTIVE_EVENTS.remove(event);
        }
    }

    public static void removePlayerFromAll(ServerPlayer player) {
        if (player == null) {
            return;
        }
        List<ServerBossEvent> snapshot;
        synchronized (ACTIVE_EVENTS) {
            snapshot = new ArrayList<>(ACTIVE_EVENTS);
        }
        for (ServerBossEvent bossEvent : snapshot) {
            bossEvent.removePlayer(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removePlayerFromAll(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removePlayerFromAll(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removePlayerFromAll(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            removePlayerFromAll(player);
        }
    }
}
