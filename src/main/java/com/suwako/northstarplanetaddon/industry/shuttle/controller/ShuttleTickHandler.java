package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.lightning.northstar.contraption.rocket.RocketDestination;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 全局服务端 tick 驱动 + 火箭跨维度传送保护。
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

    /**
     * 火箭跨维度传送前兜底保住目标区块。
     *
     * <p>Northstar 在 {@code RocketContraptionEntity#tickContraption} 里调用
     * {@code changeDimension(new DimensionTransition(..., DimensionTransition.DO_NOTHING))}，
     * 不会给目标区块挂原版 {@code TicketType.PORTAL} 票据。如果无人火箭跨维度落进了一个尚未晋升到
     * {@code ENTITY_TICKING} 的区块，{@code PersistentEntitySectionManager#addEntityWithoutEvent}
     * 会把它放进 {@code Visibility.HIDDEN} 的段里 —— 既不 tick 降落也不进入 {@code visibleEntityStorage}
     * （{@code level.getEntity(uuid)} 返回 null），而原维度的旧实体已因 {@code CHANGED_DIMENSION} 被移除，
     * 表现为「发射上去后两个维度都找不见火箭」。</p>
     *
     * <p>在 {@code Entity.changeDimension} 真正移动实体前触发的 {@link EntityTravelToDimensionEvent} 里，
     * 立刻给目标维度落点挂上原版 5×5 {@code PORTAL} 票据并同步推进该维度的距离管理器，确保目标区块在
     * {@code addDuringTeleport} 执行前已是 {@code ENTITY_TICKING}。</p>
     */
    @SubscribeEvent
    public static void onEntityTravelToDimension(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof RocketContraptionEntity rocket)) {
            return;
        }
        if (!(rocket.level() instanceof ServerLevel originLevel)) {
            return;
        }
        MinecraftServer server = originLevel.getServer();
        ServerLevel destLevel = server.getLevel(event.getDimension());
        if (destLevel == null) {
            return;
        }

        RocketContraption contraption = rocket.getContraption();
        RocketDestination destination = contraption == null ? null : contraption.destination;
        BlockPos destPos = destination != null && destination.pos() != null
                ? rocket.getAnchorPosition(destination.pos(), destination.dir())
                : rocket.blockPosition();

        boolean crossDimension = destLevel != originLevel;
        ShuttleChunkLoader.ensurePortalDestinationReady(destLevel, destPos, crossDimension);

        // 同时通知所属航线补强一次端点强加载，并记录诊断日志以便追溯。
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        for (ShuttleRouteData route : data.routes()) {
            if (rocket.getUUID().equals(route.rocketIdentity())) {
                ShuttleStateMachine.ensureInFlightChunks(server, route, rocket);
                IndustryModule.LOGGER.info(
                        "[industry] 航线 {} 火箭 {} 跨维度传送：{} @ {} → {} @ {}（目标区块 ticking={}）",
                        route.routeId(), rocket.getUUID(),
                        originLevel.dimension().location(), rocket.blockPosition(),
                        destLevel.dimension().location(), destPos,
                        destLevel.isPositionEntityTicking(destPos));
                break;
            }
        }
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
