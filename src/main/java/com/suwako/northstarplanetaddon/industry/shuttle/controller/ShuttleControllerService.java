package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.network.ShuttleActionPayload;
import com.suwako.northstarplanetaddon.industry.network.ShuttleBindOptionsPayload;
import com.suwako.northstarplanetaddon.industry.shuttle.data.LoadingPlatformMode;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RefuelingDockRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.recovery.RocketRecovery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 服务端操作入口：启用 / 暂停 / 选择端点接口 / 绑定火箭核心 / 改名 / 重试。
 *
 * <p>绑定模型（v2）：</p>
 * <ul>
 *   <li><b>端点</b>：控制器界面里直接列出所有已登记的火箭加注接口（别名 + 维度 + 坐标），
 *       点一下就把它绑定成 A 或 B 端；不再需要拿着什么去右键接口。</li>
 *   <li><b>火箭核心</b>：同样在界面里列出可选的已组装火箭（显示其火箭核心位置、状态、可用性），
 *       玩家显式挑选一艘，然后系统判定它是否可用。</li>
 * </ul>
 *
 * <p>别名与端点归属存在 {@link RefuelingDockRegistry}，因此即使接口所在区块未加载，
 * 控制器也能列出并绑定它。</p>
 */
public final class ShuttleControllerService {

    /**
     * 允许操作方块的最大距离平方（反作弊）。
     *
     * <p>{@code 64.0D} 是<b>平方</b>距离，等于 8 格 —— 与界面/方块的原版交互距离一致。
     * 旧值 {@code 64 × 64 = 4096}（= 64 格）过于宽松：玩家离开界面 40 格仍能在界面里
     * 提交动作、启停航线。</p>
     */
    private static final double MAX_INTERACT_DISTANCE_SQ = 64.0D;
    /** 控制器周围收集候选火箭的半径。 */
    private static final double ROCKET_LIST_RADIUS = 128.0D;
    /** 一份列表里最多回传多少个火箭。 */
    private static final int MAX_ROCKET_OPTIONS = 64;

    private static final AtomicLong REVISION = new AtomicLong();

    private ShuttleControllerService() {
    }

    // ------------------------------------------------------------------ 入口

    public static void handleAction(ServerPlayer player, ShuttleActionPayload payload) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = payload.pos();
        if (!level.isLoaded(pos)) {
            return;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > MAX_INTERACT_DISTANCE_SQ) {
            return;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof ShuttleControllerBlockEntity controller) {
            handleControllerAction(player, controller, payload);
        } else if (blockEntity instanceof RefuelingDockBlockEntity dock) {
            handleDockAction(player, dock, payload);
        } else if (blockEntity instanceof RocketLoadingPlatformBlockEntity platform) {
            handleLoadingPlatformAction(player, platform, payload);
        }
    }

    // ------------------------------------------------------------------ 控制器动作

    private static void handleControllerAction(ServerPlayer player, ShuttleControllerBlockEntity controller,
                                               ShuttleActionPayload payload) {
        MinecraftServer server = player.server;
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        ShuttleRouteData route = controller.route(data);
        // 任何界面操作前先刷新一次红石状态，避免玩家刚接上/断开信号就点按钮时用旧值判断。
        controller.updateRedstoneState(route, data);

        switch (payload.action()) {
            case ShuttleActionPayload.ACTION_REQUEST_STATUS -> {
            }
            case ShuttleActionPayload.ACTION_REQUEST_OPTIONS -> sendOptions(player, controller, route);
            case ShuttleActionPayload.ACTION_TOGGLE_ENABLE -> toggleEnabled(player, controller, data, route);
            case ShuttleActionPayload.ACTION_RETRY -> retry(player, controller, data, route);
            case ShuttleActionPayload.ACTION_ADJUST_DWELL -> {
                route.setDwellTicks(route.dwellTicks() + payload.value() * 20);
                data.markDirty();
            }
            case ShuttleActionPayload.ACTION_ADJUST_RESERVE -> {
                route.setReservePercent(route.reservePercent() + payload.value());
                data.markDirty();
            }
            case ShuttleActionPayload.ACTION_BIND_DOCK -> bindEndpoint(player, controller, data, route,
                    payload.value() == 1 ? ShuttleEndpointSide.B : ShuttleEndpointSide.A,
                    parseGlobalPos(payload.text()));
            case ShuttleActionPayload.ACTION_BIND_ROCKET -> bindRocket(player, controller, data, route,
                    parseUuid(payload.text()));
            default -> {
                return;
            }
        }

        controller.sendStatusToViewers();
    }

    private static void toggleEnabled(ServerPlayer player, ShuttleControllerBlockEntity controller,
                                      ShuttleRouteSavedData data, ShuttleRouteData route) {
        if (route.enabled()) {
            disable(player, controller, data, route);
        } else {
            enable(player, controller, data, route);
        }
    }

    // ------------------------------------------------------------------ 绑定端点

    private static void bindEndpoint(ServerPlayer player, ShuttleControllerBlockEntity controller,
                                     ShuttleRouteSavedData data, ShuttleRouteData route,
                                     ShuttleEndpointSide side, @Nullable GlobalPos dockPos) {
        if (!route.isConfigurable()) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.disable_first");
            return;
        }
        if (dockPos == null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.options_missing");
            return;
        }
        if (dockPos.equals(route.endpoint(side.opposite()))) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.endpoints_identical");
            return;
        }

        RefuelingDockRegistry registry = RefuelingDockRegistry.get(player.server);
        if (registry.get(dockPos) == null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.dock_not_found");
            return;
        }
        // A 端 = 始发站，必须与控制器同维度（否则“飞回控制器所在维度”不成立）。
        GlobalPos controllerPos = route.controllerPos();
        if (side == ShuttleEndpointSide.A && controllerPos != null
                && !controllerPos.dimension().equals(dockPos.dimension())) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.home_wrong_dimension");
            return;
        }
        if (!registry.bind(dockPos, route.routeId(), side)) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.dock_busy");
            return;
        }

        GlobalPos previous = route.endpoint(side);
        if (previous != null && !previous.equals(dockPos)) {
            // 改绑前立刻释放旧端点的强加载票据，避免在 10 tick 扫描窗口内覆写坐标导致旧区块永久强加载。
            ShuttleStateMachine.releaseEndpointChunkLoading(player.server, route, previous);
            registry.clearBinding(previous, route.routeId());
            sendDockStatusIfLoaded(player.server, previous);
        }

        route.setEndpoint(side, dockPos);
        route.setError(ShuttleError.NONE);
        if (!route.enabled()) {
            route.setState(ShuttleState.DISABLED);
        }
        data.markDirty();
        sendDockStatusIfLoaded(player.server, dockPos);

        RefuelingDockRegistry.DockRecord record = registry.get(dockPos);
        String label = record == null || record.unnamed()
                ? shortAddress(dockPos)
                : record.alias() + " (" + shortAddress(dockPos) + ")";
        IndustryModule.LOGGER.info("[industry] 航线 {} 端点 {} 绑定到 {} @ {}",
                route.routeId(), side, dockPos.dimension().location(), dockPos.pos());
        message(player, "gui.northstar_planet_addon.shuttle.msg.dock_bound", side.name(), label);

        sendOptions(player, controller, route);
        refreshControllerViews(player.server);
    }

    // ------------------------------------------------------------------ 绑定火箭核心

    private static void bindRocket(ServerPlayer player, ShuttleControllerBlockEntity controller,
                                   ShuttleRouteSavedData data, ShuttleRouteData route, @Nullable UUID uuid) {
        if (!route.isConfigurable()) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.disable_first");
            return;
        }
        if (uuid == null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.options_missing");
            return;
        }

        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(player.server, uuid);
        if (rocket == null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_not_found");
            return;
        }
        if (!NorthstarRocketAdapter.isLanded(rocket)) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_not_landed");
            return;
        }
        if (data.ownerOfRocket(rocket.getUUID(), route.routeId()) != null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_busy");
            return;
        }

        route.setRocketIdentity(rocket.getUUID());
        route.setError(ShuttleError.NONE);
        if (!route.enabled()) {
            route.setState(ShuttleState.DISABLED);
        }
        data.markDirty();

        ShuttleError problem = evaluateRouteRocket(player.server, route, rocket);
        BlockPos core = rocket.blockPosition();
        IndustryModule.LOGGER.info("[industry] 航线 {} 绑定火箭核心 {}（{} @ {}）可用性={}",
                route.routeId(), uuid, rocket.level().dimension().location(), core, problem);
        message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_bound",
                rocket.level().dimension().location().toString() + " " + shortAddress(core));

        if (problem != ShuttleError.NONE) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_unusable",
                    Component.translatable(problem.translationKey()).getString());
        }

        sendOptions(player, controller, route);
        refreshControllerViews(player.server);
    }

    // ------------------------------------------------------------------ 启用 / 暂停 / 重试

    private static void enable(ServerPlayer player, ShuttleControllerBlockEntity controller,
                               ShuttleRouteSavedData data, ShuttleRouteData route) {
        MinecraftServer server = player.server;

        if (!route.endpointsConfigured()) {
            refuse(player, controller, data, route, ShuttleError.ENDPOINT_NOT_CONFIGURED,
                    "gui.northstar_planet_addon.shuttle.msg.reason.endpoint_not_configured");
            return;
        }
        if (route.endpointsIdentical()) {
            refuse(player, controller, data, route, ShuttleError.ENDPOINTS_IDENTICAL,
                    "gui.northstar_planet_addon.shuttle.msg.reason.endpoints_identical");
            return;
        }
        // A 端是始发站：它必须和控制器在同一个维度，否则“飞回控制器所在维度”就没有意义。
        GlobalPos controllerPos = route.controllerPos();
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (controllerPos != null && home != null
                && !controllerPos.dimension().equals(home.dimension())) {
            refuse(player, controller, data, route, ShuttleError.HOME_ENDPOINT_WRONG_DIMENSION,
                    "gui.northstar_planet_addon.shuttle.msg.reason.home_wrong_dimension");
            return;
        }
        if (!IndustryConfig.allowAutomaticLaunchWithoutPassenger()) {
            refuse(player, controller, data, route, ShuttleError.LAUNCH_REJECTED,
                    "gui.northstar_planet_addon.shuttle.msg.reason.launch_disabled");
            return;
        }
        if (!NorthstarRocketAdapter.launchSupportAvailable()) {
            refuse(player, controller, data, route, ShuttleError.LAUNCH_REJECTED,
                    "gui.northstar_planet_addon.shuttle.msg.reason.launch_unsupported");
            return;
        }

        ServerLevel levelA = NorthstarRocketAdapter.resolveEndpointLevel(server, route.endpoint(ShuttleEndpointSide.A));
        ServerLevel levelB = NorthstarRocketAdapter.resolveEndpointLevel(server, route.endpoint(ShuttleEndpointSide.B));
        if (levelA == null || levelB == null) {
            refuse(player, controller, data, route, ShuttleError.DESTINATION_INVALID,
                    "gui.northstar_planet_addon.shuttle.msg.reason.destination_invalid");
            return;
        }

        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
        ShuttleError dockError = verifyDockBinding(registry, server, route, ShuttleEndpointSide.A);
        if (dockError == ShuttleError.NONE) {
            dockError = verifyDockBinding(registry, server, route, ShuttleEndpointSide.B);
        }
        if (dockError != ShuttleError.NONE) {
            refuse(player, controller, data, route, dockError,
                    "gui.northstar_planet_addon.shuttle.msg.reason.dock_not_found");
            return;
        }

        UUID identity = route.rocketIdentity();
        if (identity == null) {
            refuse(player, controller, data, route, ShuttleError.ROCKET_NOT_FOUND,
                    "gui.northstar_planet_addon.shuttle.msg.reason.rocket_not_bound");
            return;
        }
        if (data.ownerOfRocket(identity, route.routeId()) != null) {
            refuse(player, controller, data, route, ShuttleError.ROCKET_IDENTITY_MISMATCH,
                    "gui.northstar_planet_addon.shuttle.msg.rocket_busy");
            return;
        }
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, identity);
        if (rocket == null) {
            refuse(player, controller, data, route, ShuttleError.ROCKET_NOT_FOUND,
                    "gui.northstar_planet_addon.shuttle.msg.reason.rocket_not_found");
            return;
        }
        if (!NorthstarRocketAdapter.isLanded(rocket)) {
            refuse(player, controller, data, route, ShuttleError.ROCKET_NOT_LANDED,
                    "gui.northstar_planet_addon.shuttle.msg.reason.rocket_not_landed");
            return;
        }

        int radius = IndustryConfig.detectionRadius();
        ShuttleEndpointSide dockedAt = null;
        for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
            GlobalPos endpoint = route.endpoint(side);
            if (endpoint != null && NorthstarRocketAdapter.isWithinDockBox(rocket, endpoint, radius)) {
                dockedAt = side;
                break;
            }
        }
        if (dockedAt == null) {
            refuse(player, controller, data, route, ShuttleError.ROCKET_NOT_FOUND,
                    "gui.northstar_planet_addon.shuttle.msg.reason.rocket_not_docked");
            return;
        }

        ShuttleError usability = evaluateRouteRocket(server, route, rocket);
        if (usability != ShuttleError.NONE) {
            refuse(player, controller, data, route, usability,
                    "gui.northstar_planet_addon.shuttle.msg.reason.rocket_unusable");
            return;
        }

        route.setCurrentEndpoint(dockedAt);
        route.setNextEndpoint(dockedAt.opposite());
        route.setEnabled(true);
        route.setStopAfterReturn(false);
        route.setError(ShuttleError.NONE);
        route.setState(ShuttleState.DOCKED);
        route.resetRuntimeState();
        data.markDirty();

        IndustryModule.LOGGER.info("[industry] 航线 {} 已启用：火箭核心 {} 停靠在端点 {}，下一目的地 {}",
                route.routeId(), identity, dockedAt, route.nextEndpoint());
        message(player, "gui.northstar_planet_addon.shuttle.msg.enabled");
        if (!route.redstonePowered()) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.enabled_unpowered");
        }
        controller.sendStatusToViewers();
    }

    private static void disable(ServerPlayer player, ShuttleControllerBlockEntity controller,
                                ShuttleRouteSavedData data, ShuttleRouteData route) {
        // 已经记录过关闭请求：再点一次 = 取消关闭，继续自动往返。
        if (route.stopAfterReturn()) {
            route.setStopAfterReturn(false);
            route.setEnabled(true);
            route.setError(ShuttleError.NONE);
            data.markDirty();
            message(player, "gui.northstar_planet_addon.shuttle.msg.stop_cancelled");
            IndustryModule.LOGGER.info("[industry] 航线 {} 取消关闭，继续自动往返", route.routeId());
            controller.sendStatusToViewers();
            return;
        }

        // 单边加油下停在远端就回不来了：不在始发站时先把这一趟飞完，回到 A 端维度落地再停。
        boolean canReturnAutomatically = route.state() != ShuttleState.ERROR
                && route.state() != ShuttleState.DISABLED;
        if (canReturnAutomatically && !ShuttleStateMachine.isAtHomeDimension(player.server, route)) {
            route.setStopAfterReturn(true);
            route.setEnabled(true);
            data.markDirty();
            message(player, "gui.northstar_planet_addon.shuttle.msg.stop_after_return");
            IndustryModule.LOGGER.info("[industry] 航线 {} 收到关闭请求：先让火箭飞回始发站再停机", route.routeId());
            controller.sendStatusToViewers();
            return;
        }

        route.setStopAfterReturn(false);
        route.setEnabled(false);
        route.setState(ShuttleState.DISABLED);
        route.setError(ShuttleError.NONE);
        route.resetRuntimeState();
        ShuttleStateMachine.releaseChunkLoading(player.server, route);
        data.markDirty();
        message(player, "gui.northstar_planet_addon.shuttle.msg.disabled");
        IndustryModule.LOGGER.info("[industry] 航线 {} 已暂停自动往返", route.routeId());
        controller.sendStatusToViewers();
    }

    private static void retry(ServerPlayer player, ShuttleControllerBlockEntity controller,
                              ShuttleRouteSavedData data, ShuttleRouteData route) {
        route.setError(ShuttleError.NONE);
        route.setLaunchRequestPending(false);
        route.resetRuntimeState();

        // 绑定的火箭已经不在了（被拆解/移除）：允许下一次停靠重新绑定，而不是永远卡在身份不匹配。
        // 注意：只有当已配置的端点区块都已加载时，findByUuid == null 才能说明火箭真的不在；
        // 否则火箭可能只是停在未加载的远端区块里，不能在点「重试」时误解绑。
        if (route.rocketIdentity() != null
                && allConfiguredEndpointsLoaded(player.server, route)
                && NorthstarRocketAdapter.findByUuid(player.server, route.rocketIdentity()) == null) {
            UUID lost = route.rocketIdentity();
            IndustryModule.LOGGER.info("[industry] 航线 {} 绑定的火箭核心 {} 已不存在，重试时清除绑定",
                    route.routeId(), lost);
            route.setRocketIdentity(null);
            // 有快照就把恢复入口告诉玩家 —— 火箭很贵，不能只清掉引用就完事。
            if (RocketRecovery.hasBackup(player.server, route)) {
                message(player, "gui.northstar_planet_addon.shuttle.msg.rocket_restore_hint");
            }
        }

        route.setState(route.enabled() ? ShuttleState.WAITING_FOR_DOCK : ShuttleState.DISABLED);
        data.markDirty();
        message(player, "gui.northstar_planet_addon.shuttle.msg.retried");
        controller.sendStatusToViewers();
        sendOptions(player, controller, route);
    }

    // ------------------------------------------------------------------ 装卸平台动作

    /**
     * 火箭装卸平台的界面操作：切模式 / 调等待时长 / 请求刷新。
     *
     * <p>平台与控制器一样是"玩家在界面上配置"的元件，所有改动都在服务端落到方块实体，
     * 客户端只发请求。</p>
     */
    private static void handleLoadingPlatformAction(ServerPlayer player, RocketLoadingPlatformBlockEntity platform,
                                                    ShuttleActionPayload payload) {
        switch (payload.action()) {
            case ShuttleActionPayload.ACTION_REQUEST_STATUS,
                 ShuttleActionPayload.ACTION_LOADING_PLATFORM_REQUEST_STATUS -> {
                platform.sendStatus(player);
                return;
            }
            case ShuttleActionPayload.ACTION_LOADING_PLATFORM_TOGGLE_MODE -> platform.toggleMode();
            case ShuttleActionPayload.ACTION_LOADING_PLATFORM_SET_MODE ->
                    platform.setMode(LoadingPlatformMode.byOrdinal(payload.value()));
            case ShuttleActionPayload.ACTION_LOADING_PLATFORM_ADJUST_WAIT ->
                    platform.adjustWaitSeconds(payload.value());
            default -> {
                return;
            }
        }
        platform.sendStatus(player);
    }

    // ------------------------------------------------------------------ 加注接口动作

    private static void handleDockAction(ServerPlayer player, RefuelingDockBlockEntity dock,
                                         ShuttleActionPayload payload) {
        MinecraftServer server = player.server;
        GlobalPos here = GlobalPos.of(player.level().dimension(), dock.getBlockPos());

        switch (payload.action()) {
            case ShuttleActionPayload.ACTION_REQUEST_STATUS -> dock.sendStatus(player);
            case ShuttleActionPayload.ACTION_SET_ALIAS -> {
                RefuelingDockRegistry.get(server).setAlias(here, payload.text());
                message(player, "gui.northstar_planet_addon.dock.alias_saved");
                dock.sendStatus(player);
                refreshControllerViews(server);
            }
            case ShuttleActionPayload.ACTION_DOCK_UNBIND -> unbindDock(player, dock, here);
            default -> {
            }
        }
    }

    private static void unbindDock(ServerPlayer player, RefuelingDockBlockEntity dock, GlobalPos here) {
        MinecraftServer server = player.server;
        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
        RefuelingDockRegistry.DockRecord record = registry.get(here);
        if (record == null || record.routeId() == null) {
            message(player, "gui.northstar_planet_addon.shuttle.msg.dock_not_bound");
            return;
        }

        UUID routeId = record.routeId();
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        ShuttleRouteData route = data.byId(routeId);
        if (route != null) {
            if (!route.isConfigurable()) {
                message(player, "gui.northstar_planet_addon.shuttle.msg.disable_first");
                return;
            }
            // 清空端点坐标之前先释放该端点的强加载票据。
            ShuttleStateMachine.releaseEndpointChunkLoading(server, route, here);
            for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
                if (here.equals(route.endpoint(side))) {
                    route.setEndpoint(side, null);
                }
            }
            route.setEnabled(false);
            route.setState(ShuttleState.DISABLED);
            route.setError(ShuttleError.NONE);
            data.markDirty();
        }

        registry.clearBinding(here, routeId);
        dock.sendStatus(player);
        message(player, "gui.northstar_planet_addon.shuttle.msg.dock_unbound");
        refreshControllerViews(server);
    }

    // ------------------------------------------------------------------ 列表下发

    public static void sendOptions(ServerPlayer player, ShuttleControllerBlockEntity controller, ShuttleRouteData route) {
        MinecraftServer server = player.server;
        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);

        List<ShuttleBindOptionsPayload.DockOption> docks = new ArrayList<>();
        for (RefuelingDockRegistry.DockRecord record : registry.sorted()) {
            int boundSide = -1;
            if (record.routeId() != null) {
                boundSide = record.routeId().equals(route.routeId()) ? record.side().ordinal() : 2;
            }
            BlockPos pos = record.pos().pos();
            docks.add(new ShuttleBindOptionsPayload.DockOption(
                    record.alias(),
                    record.dimension().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    boundSide,
                    record.routeId() == null ? "" : record.routeId().toString()));
        }

        List<ShuttleBindOptionsPayload.RocketOption> rockets =
                collectRocketOptions(server, controller, route);

        ShuttleBindOptionsPayload payload = new ShuttleBindOptionsPayload(
                controller.getBlockPos(), REVISION.incrementAndGet(), docks, rockets);
        ShuttleBindOptionsPayload.sendTo(player, payload);
    }

    private static List<ShuttleBindOptionsPayload.RocketOption> collectRocketOptions(
            MinecraftServer server, ShuttleControllerBlockEntity controller, ShuttleRouteData route) {
        Map<UUID, RocketContraptionEntity> found = new LinkedHashMap<>();

        if (controller.getLevel() instanceof ServerLevel controllerLevel) {
            for (RocketContraptionEntity rocket : NorthstarRocketAdapter.collectNear(
                    controllerLevel, controller.getBlockPos(), ROCKET_LIST_RADIUS)) {
                found.put(rocket.getUUID(), rocket);
            }
        }

        int endpointRadius = Math.max(IndustryConfig.detectionRadius() * 2, 32);
        for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
            GlobalPos endpoint = route.endpoint(side);
            ServerLevel endpointLevel = NorthstarRocketAdapter.resolveEndpointLevel(server, endpoint);
            if (endpointLevel == null || endpoint == null || !endpointLevel.isLoaded(endpoint.pos())) {
                continue;
            }
            for (RocketContraptionEntity rocket : NorthstarRocketAdapter.collectNear(
                    endpointLevel, endpoint.pos(), endpointRadius)) {
                found.put(rocket.getUUID(), rocket);
            }
        }

        RocketContraptionEntity bound = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (bound != null) {
            found.put(bound.getUUID(), bound);
        }

        List<ShuttleBindOptionsPayload.RocketOption> options = new ArrayList<>();
        for (RocketContraptionEntity rocket : found.values()) {
            if (options.size() >= MAX_ROCKET_OPTIONS) {
                break;
            }
            ShuttleError problem = evaluateRouteRocket(server, route, rocket);
            BlockPos core = rocket.blockPosition();
            options.add(new ShuttleBindOptionsPayload.RocketOption(
                    rocket.getUUID().toString(),
                    rocket.level().dimension().location().toString(),
                    core.getX(), core.getY(), core.getZ(),
                    rocket.getStatus().ordinal(),
                    problem.ordinal(),
                    rocket.getUUID().equals(route.rocketIdentity())));
        }
        return options;
    }

    // ------------------------------------------------------------------ 工具

    /** 用当前端点配置评估一艘火箭能不能跑这条航线（结构/组件层面，不含燃料）。 */
    public static ShuttleError evaluateRouteRocket(MinecraftServer server, ShuttleRouteData route,
                                                   RocketContraptionEntity rocket) {
        ServerLevel levelA = NorthstarRocketAdapter.resolveEndpointLevel(server, route.endpoint(ShuttleEndpointSide.A));
        ServerLevel levelB = NorthstarRocketAdapter.resolveEndpointLevel(server, route.endpoint(ShuttleEndpointSide.B));
        return NorthstarRocketAdapter.evaluateUsability(rocket, levelA, levelB);
    }

    private static ShuttleError verifyDockBinding(RefuelingDockRegistry registry, MinecraftServer server,
                                                  ShuttleRouteData route, ShuttleEndpointSide side) {
        GlobalPos endpoint = route.endpoint(side);
        if (endpoint == null) {
            return ShuttleError.ENDPOINT_NOT_CONFIGURED;
        }
        RefuelingDockRegistry.DockRecord record = registry.get(endpoint);
        if (record == null || !route.routeId().equals(record.routeId()) || record.side() != side) {
            return ShuttleError.DOCK_NOT_FOUND;
        }
        // 区块已加载时再确认方块真的还在（登记表可能因异常退出而残留）。
        ServerLevel level = server.getLevel(endpoint.dimension());
        if (level != null && level.isLoaded(endpoint.pos())
                && !(level.getBlockEntity(endpoint.pos()) instanceof RefuelingDockBlockEntity)) {
            return ShuttleError.DOCK_NOT_FOUND;
        }
        return ShuttleError.NONE;
    }

    private static void sendDockStatusIfLoaded(MinecraftServer server, GlobalPos pos) {
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null || !level.isLoaded(pos.pos())) {
            return;
        }
        if (level.getBlockEntity(pos.pos()) instanceof RefuelingDockBlockEntity dock) {
            dock.sendStatusToViewers();
        }
    }

    /** 别名/绑定变化后，让所有打开着的控制器界面刷新列表。 */
    private static void refreshControllerViews(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu menu
                    && player.level().getBlockEntity(menu.pos()) instanceof ShuttleControllerBlockEntity controller) {
                ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
                sendOptions(player, controller, controller.route(data));
                controller.sendStatusToViewers();
            }
        }
    }

    @Nullable
    public static GlobalPos parseGlobalPos(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String[] parts = text.split("\\|");
        if (parts.length != 4) {
            return null;
        }
        ResourceLocation dimension = ResourceLocation.tryParse(parts[0]);
        if (dimension == null) {
            return null;
        }
        try {
            return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    @Nullable
    public static UUID parseUuid(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public static String shortAddress(GlobalPos pos) {
        return shortAddress(pos.pos());
    }

    public static String shortAddress(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    /** 已配置的端点（至少配置了一端）所在区块是否都已加载。 */
    private static boolean allConfiguredEndpointsLoaded(MinecraftServer server, ShuttleRouteData route) {
        boolean anyConfigured = false;
        for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
            GlobalPos endpoint = route.endpoint(side);
            if (endpoint == null) {
                continue;
            }
            anyConfigured = true;
            ServerLevel level = server.getLevel(endpoint.dimension());
            if (level == null || !level.isLoaded(endpoint.pos())) {
                return false;
            }
        }
        return anyConfigured;
    }

    /** 供调试/日志用：某点附近已组装火箭的数量。 */
    public static int countRocketsNear(ServerLevel level, BlockPos center, double radius) {
        AABB box = new AABB(center).inflate(radius);
        return level.getEntitiesOfClass(RocketContraptionEntity.class, box).size();
    }

    public static void onServerStopped() {
        REVISION.set(0L);
    }

    private static void refuse(ServerPlayer player, ShuttleControllerBlockEntity controller,
                               ShuttleRouteSavedData data, ShuttleRouteData route,
                               ShuttleError error, String messageKey) {
        route.setEnabled(false);
        route.setState(ShuttleState.DISABLED);
        route.setError(error);
        data.markDirty();
        message(player, messageKey);
        IndustryModule.LOGGER.info("[industry] 航线 {} 启用被拒绝：{}", route.routeId(), error);
        controller.sendStatusToViewers();
    }

    private static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }
}
