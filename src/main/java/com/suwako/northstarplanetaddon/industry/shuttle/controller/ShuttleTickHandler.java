package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 全局服务端 tick 驱动。
 *
 * <p>为什么由这里统一驱动，而不是让加注接口/控制器各自 tick：</p>
 * <ul>
 *   <li>一条航线只有在“当前端点区块已加载”时才应该推进，而当前端点可能离控制器很远；</li>
 *   <li>端点可能在不同维度，两个接口不应该各自跑一套状态机；</li>
 *   <li>集中驱动天然满足“服务器重启后不会重复请求上一次已经发出的起飞”——
 *       {@code launchRequestPending} 与 {@code state} 都在 SavedData 里。</li>
 * </ul>
 */
public final class ShuttleTickHandler {

    private static final Map<UUID, ShuttleRuntime> RUNTIMES = new HashMap<>();

    /** 每 tick 都要推进的航线，用它的内存态缓存（燃料计划、已解析火箭等）。 */
    public static ShuttleRuntime runtimeOf(UUID routeId) {
        return RUNTIMES.computeIfAbsent(routeId, id -> new ShuttleRuntime());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        if (data.size() == 0) {
            if (!RUNTIMES.isEmpty()) {
                RUNTIMES.clear();
            }
            return;
        }

        // 注意：状态机在清理航线时会把航线从 SavedData 里删掉（控制器被拆 / 落地后延迟清理），
        // 所以这里迭代的是**快照**。直接 for-each {@code data.routes()} 会在删除后抛
        // ConcurrentModificationException，把整个服务端 tick 打断。
        for (ShuttleRouteData route : new ArrayList<>(data.routes())) {
            ShuttleRuntime runtime = runtimeOf(route.routeId());
            try {
                ShuttleStateMachine.tick(server, data, route, runtime);
            } catch (RuntimeException exception) {
                // 单条航线出错不允许拖垮服务器 tick：转成可恢复错误状态并留下完整诊断。
                route.setError(ShuttleError.UNEXPECTED_ROCKET_STATE);
                route.setState(ShuttleState.ERROR);
                data.markDirty();
                IndustryModule.LOGGER.error("[industry] 航线 {} 状态机异常（火箭 {}，状态 {}）",
                        route.routeId(), route.rocketIdentity(), route.state(), exception);
            }
        }

        pruneRuntimes(data);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RUNTIMES.clear();
        ShuttleControllerService.onServerStopped();
        IndustryModule.LOGGER.info("[industry] 服务器已停止：清理航线内存态缓存（持久化数据保留）");
    }

    private static void pruneRuntimes(ShuttleRouteSavedData data) {
        if (RUNTIMES.size() <= data.size()) {
            return;
        }
        RUNTIMES.keySet().removeIf(id -> data.byId(id) == null);
    }

    private ShuttleTickHandler() {
    }
}
