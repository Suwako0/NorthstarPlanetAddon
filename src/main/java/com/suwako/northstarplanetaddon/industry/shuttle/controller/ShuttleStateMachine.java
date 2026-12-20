package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.lightning.northstar.contraption.rocket.LaunchStatus;
import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RefuelingDockRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarFuelAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.refueling.RefuelingService;
import com.suwako.northstarplanetaddon.industry.shuttle.recovery.RocketRecovery;
import com.suwako.northstarplanetaddon.industry.shuttle.recovery.ShuttleRocketBackup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 自动往返航线状态机。
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li><b>区块优先</b>：只有当前端点所在区块已加载时才推进（不强制加载区块）。
 *       区块卸载 → 整个阶段原地暂停，重新加载后从保存的剩余 tick 继续。</li>
 *   <li><b>分离昂贵检查</b>：实体查询与 Northstar 原生燃料需求重算只在
 *       {@code dockDetectionIntervalTicks}（默认 10 tick）的扫描 tick 执行；
 *       停靠倒计时与注料按 tick 推进。</li>
 *   <li><b>幂等发射</b>：{@link ShuttleRouteData#launchRequestPending()} 保证一次停靠只请求一次起飞。</li>
 *   <li><b>发射前重算</b>：PREFLIGHT_CHECK 一定会重新调用 Northstar 原生需求计算
 *       （行星轨道距离随时间变化）。</li>
 * </ul>
 */
public final class ShuttleStateMachine {

    /** 请求发射后，火箭仍未离开 WAITING 的宽限时间。 */
    private static final long LAUNCH_GRACE_TICKS = 40L;
    /** 飞行阶段火箭实体丢失的判定超时。 */
    private static final long FLIGHT_LOST_TIMEOUT_TICKS = 20L * 60L * 5L;

    private ShuttleStateMachine() {
    }

    public static void tick(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route, ShuttleRuntime runtime) {
        long gameTime = server.overworld().getGameTime();
        route.setLastObservedGameTime(gameTime);

        // 控制器已拆除、且火箭不在飞行中：本 tick 完成清理并结束这条航线。
        if (route.pendingCleanupAfterLanding() && !route.state().inFlightLike()) {
            discardRoute(server, data, route);
            return;
        }

        // 若某端接口在飞行途中被拆掉（登记表已注销），等火箭落地后（非飞行态）先释放该端强加载票据再清空端点。
        if (!route.state().inFlightLike()) {
            pruneRemovedEndpoints(server, data, route);
        }

        boolean scanning = runtime.tickCounter++ % IndustryConfig.detectionIntervalTicks() == 0;

        // 端点区块加载/释放：只在“启用中或飞行中”保持加载，其余情况释放，避免长期占用。
        if (scanning) {
            updateEndpointChunkLoading(server, route);
        }

        if (!route.enabled()) {
            if (!route.state().inFlightLike()) {
                if (route.state() != ShuttleState.DISABLED) {
                    route.setState(ShuttleState.DISABLED);
                    data.markDirty();
                }
                // 关键：**未启用也照样给“停在接口上的绑定火箭”补油**。
                // 否则会出现“没油 → 不能启用 → 不能加油”的死锁。
                tickIdleRefuel(server, data, route, runtime, scanning, gameTime);
                return;
            }
            // 已在飞行/发射倒计时：玩家关闭自动往返或拆除控制器/接口时不强制中断飞行，
            // 继续按当前状态观察，安全落地后循环自然停止。
            if (route.state() == ShuttleState.LAUNCH_REQUESTED) {
                tickLaunchRequested(server, data, route, runtime, gameTime);
            } else {
                tickInFlight(server, data, route, runtime, scanning);
            }
            return;
        }

        // 红石：未通电就暂停一切“地面流程”（注油、停靠检测、倒计时、发射），
        // 但**空中的火箭必须让它飞完**：LAUNCH_REQUESTED（原生倒计时）与 IN_FLIGHT 不拦。
        if (!route.redstonePowered() && !route.state().inFlightLike()) {
            return;
        }

        // 关闭收尾：玩家点了关闭但火箭不在始发站，就让它把这一趟飞完、回到 A 端维度落地后再停。
        if (route.stopAfterReturn() && !route.state().inFlightLike() && isAtHomeDimension(server, route)) {
            stopAfterReturn(route, data);
            return;
        }

        if (route.state() == ShuttleState.ERROR) {
            if (route.error().needsPlayer()) {
                return; // 冻结，等玩家在控制器界面点「重试」
            }
            route.setState(ShuttleState.WAITING_FOR_DOCK);
            data.markDirty();
        }

        if (route.state() == ShuttleState.DISABLED) {
            route.setState(ShuttleState.WAITING_FOR_DOCK);
            data.markDirty();
        }

        switch (route.state()) {
            case WAITING_FOR_DOCK, DOCKED, REFUELING, WAITING_FOR_DEPARTURE, PREFLIGHT_CHECK ->
                    tickDockedPhase(server, data, route, runtime, scanning, gameTime);
            case LAUNCH_REQUESTED -> tickLaunchRequested(server, data, route, runtime, gameTime);
            case IN_FLIGHT -> tickInFlight(server, data, route, runtime, scanning);
            case DISABLED, ERROR -> {
            }
        }
    }

    // ------------------------------------------------------------------ 停靠阶段

    private static void tickDockedPhase(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                        ShuttleRuntime runtime, boolean scanning, long gameTime) {
        ShuttleEndpointSide side = resolveCurrentSide(server, route, runtime);
        GlobalPos dockPos = route.endpoint(side);
        if (dockPos == null) {
            manualFail(route, data, ShuttleError.ENDPOINT_NOT_CONFIGURED, "endpoint " + side + " is not configured");
            return;
        }

        ServerLevel dockLevel = server.getLevel(dockPos.dimension());
        if (dockLevel == null || !dockLevel.isLoaded(dockPos.pos())) {
            // 区块未加载：暂停，不推进倒计时、不注料、不强行访问 BlockEntity。
            runtime.dockLoaded = false;
            return;
        }
        if (!(dockLevel.getBlockEntity(dockPos.pos()) instanceof RefuelingDockBlockEntity dock)) {
            runtime.dockLoaded = false;
            autoFail(route, data, ShuttleError.DOCK_NOT_FOUND);
            return;
        }
        runtime.dockLoaded = true;
        runtime.dockX = dockPos.pos().getX();
        runtime.dockY = dockPos.pos().getY();
        runtime.dockZ = dockPos.pos().getZ();

        if (!isDockBound(server, route, side, dockPos)) {
            manualFail(route, data, ShuttleError.DOCK_NOT_FOUND,
                    "dock " + dockPos.pos() + " is not bound to endpoint " + side + " of this route");
            return;
        }

        int radius = IndustryConfig.detectionRadius();

        // 1) 解析停靠火箭：先按缓存/绑定 UUID，扫描 tick 才做盒内查询。
        RocketContraptionEntity rocket = runtime.rocketId != null
                ? NorthstarRocketAdapter.findByUuid(server, runtime.rocketId)
                : null;

        // 若缓存的火箭已经不在本端检测盒内：先检查它是否实际停在了另一端（玩家手动飞过去等情况），
        // 避免缓存的 rocketId 一直挡住下方的自愈逻辑。
        if (rocket != null && !NorthstarRocketAdapter.isWithinDockBox(rocket, dockPos, radius)) {
            if (rocket.getUUID().equals(route.rocketIdentity())
                    && trySwitchToOppositeEndpoint(data, route, runtime, side, radius, rocket)) {
                return;
            }
            runtime.rocketId = null;
            rocket = null;
        }

        if (rocket == null && scanning) {
            List<RocketContraptionEntity> candidates =
                    NorthstarRocketAdapter.findLandedNear(dockLevel, dockPos.pos(), radius);
            rocket = pick(candidates, route.rocketIdentity());
            if (rocket == null && !candidates.isEmpty() && route.rocketIdentity() != null) {
                // 先确认绑定火箭是不是其实停在另一端；只有它不在另一端时才判定本端停了错误的火箭。
                RocketContraptionEntity bound = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
                if (bound != null && trySwitchToOppositeEndpoint(data, route, runtime, side, radius, bound)) {
                    return;
                }
                manualFail(route, data, ShuttleError.ROCKET_IDENTITY_MISMATCH,
                        "landed rocket is not the bound one");
                return;
            }
            runtime.rocketId = rocket == null ? null : rocket.getUUID();
        }

        if (rocket == null) {
            // 自愈：绑定的火箭如果已经停在“另一端”的接口上（比如玩家手动飞过去、
            // 或者飞行中点了重试），把当前端点翻过来，下一 tick 从那一端继续。
            if (scanning && route.rocketIdentity() != null) {
                RocketContraptionEntity bound = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
                if (bound != null && trySwitchToOppositeEndpoint(data, route, runtime, side, radius, bound)) {
                    return;
                }
            }

            if (route.state() != ShuttleState.WAITING_FOR_DOCK) {
                route.setState(ShuttleState.WAITING_FOR_DOCK);
                data.markDirty();
            }
            autoFail(route, data, ShuttleError.ROCKET_NOT_FOUND);
            runtime.satisfied = false;
            return;
        }

        // 2) 必须处于 Northstar 的“已着陆”状态，并且在端点检测盒内。
        if (!NorthstarRocketAdapter.isLanded(rocket)
                || !NorthstarRocketAdapter.isWithinDockBox(rocket, dockPos, radius)) {
            if (route.state() != ShuttleState.WAITING_FOR_DOCK) {
                route.setState(ShuttleState.WAITING_FOR_DOCK);
                data.markDirty();
            }
            autoFail(route, data, ShuttleError.ROCKET_NOT_LANDED);
            return;
        }

        if (route.error() != ShuttleError.NONE) {
            route.setError(ShuttleError.NONE);
            data.markDirty();
        }

        switch (route.state()) {
            case WAITING_FOR_DOCK -> {
                if (route.rocketIdentity() == null) {
                    route.setRocketIdentity(rocket.getUUID());
                }
                route.setCurrentEndpoint(side);
                route.setNextEndpoint(side.opposite());
                route.setState(ShuttleState.DOCKED);
                data.markDirty();
                IndustryModule.LOGGER.info("[industry] 航线 {} 在端点 {} 识别到停靠火箭 {}（{} @ {}）",
                        route.routeId(), side, rocket.getUUID(), dockPos.dimension().location(), dockPos.pos());
            }
            case DOCKED -> {
                route.setRemainingDwellTicks(route.dwellTicks());
                runtime.planTick = Long.MIN_VALUE;
                if (isHomeSide(side)) {
                    route.setState(ShuttleState.REFUELING);
                    runtime.loadingRequired = route.hasLoadingPlatform();
                    runtime.loadingComplete = false;
                    IndustryModule.LOGGER.info("[industry] 航线 {} 在始发站 {} 开始加注（目标：备足往返 {}→{}→{}）{}",
                            route.routeId(), side, side, route.nextEndpoint(), side,
                            route.hasLoadingPlatform() ? "，并等待火箭装卸平台返回装卸完成" : "");
                } else {
                    // 远端接口只做定位：不加注，直接进入停靠等待，由预检判定返程油量是否够。
                    route.setState(ShuttleState.WAITING_FOR_DEPARTURE);
                    IndustryModule.LOGGER.info("[industry] 航线 {} 在远端 {} 停靠（该端不加油），等待 {} tick 后返航",
                            route.routeId(), side, route.dwellTicks());
                }
                data.markDirty();
                return;
            }
            case REFUELING, WAITING_FOR_DEPARTURE, PREFLIGHT_CHECK -> {
            }
            default -> {
                return;
            }
        }

        if (route.state() == ShuttleState.REFUELING) {
            tickLoading(server, route, runtime, dockPos, rocket);
            tickRefueling(server, data, route, runtime, rocket, dock, dockLevel, scanning, gameTime);
        } else if (route.state() == ShuttleState.WAITING_FOR_DEPARTURE) {
            tickLoading(server, route, runtime, dockPos, rocket);
            tickDeparture(server, data, route, runtime, rocket, dock, dockLevel, scanning, gameTime);
        } else if (route.state() == ShuttleState.PREFLIGHT_CHECK) {
            tickLoading(server, route, runtime, dockPos, rocket);
            tickPreflight(server, data, route, runtime, rocket, dock, dockLevel, scanning, gameTime);
        }
    }

    /**
     * 装卸平台联动（需求 §1–§3）。
     *
     * <p>绑定了平台时，本程必须等平台返回「装卸完成」；没绑定则 {@code loadingRequired = false}，
     * 后续流程与原始逻辑完全一致。</p>
     *
     * <p>平台自己负责等待时长与物品搬运，这里只做三件事：找到平台、读它的完成结果、
     * 把结果写进运行时缓存供 {@code beginDwell / tickDeparture / tickPreflight} 判定。</p>
     *
     * <p><b>失败开放（fail-open）原则</b>：只要平台"此刻根本没法工作"（区块未加载、方块实体不在），
     * 就把装卸视为<b>不需要</b>，退回原始流程 —— 而不是永久等待一个永远不会到来的结果。
     * 平台的区块本来就会被强制加载（见 {@link #updateEndpointChunkLoading}），
     * 所以这条分支只在极端情况下生效；它的作用是保证"宁可少等一次装卸，也不会把整条航线锁死"。</p>
     */
    private static void tickLoading(MinecraftServer server, ShuttleRouteData route, ShuttleRuntime runtime,
                                    GlobalPos dockPos, RocketContraptionEntity rocket) {
        GlobalPos platformPos = route.loadingPlatformPos();
        if (platformPos == null) {
            clearLoadingRequirement(runtime);
            return;
        }

        // 远端（B 端）不做装卸：与单边加油规则一致，只有始发站 A 一侧需要等平台。
        if (route.currentEndpoint() != ShuttleEndpointSide.A) {
            clearLoadingRequirement(runtime);
            return;
        }

        ServerLevel platformLevel = server.getLevel(platformPos.dimension());
        if (platformLevel == null || !platformLevel.isLoaded(platformPos.pos())) {
            // 区块没加载：平台无法工作。按"不需要"处理，避免永久死等（区块由本类强制加载兜底）。
            if (runtime.loadingRequired) {
                IndustryModule.LOGGER.warn("[industry] 航线 {} 的装卸平台区块未加载（{} @ {}），本程跳过装卸等待",
                        route.routeId(), platformPos.dimension().location(), platformPos.pos());
            }
            clearLoadingRequirement(runtime);
            return;
        }
        if (!(platformLevel.getBlockEntity(platformPos.pos()) instanceof RocketLoadingPlatformBlockEntity platform)) {
            // 平台没了：视为未绑定（控制器自己的 tick 会把路线上的平台坐标清掉）。
            clearLoadingRequirement(runtime);
            return;
        }

        runtime.loadingPlatform = platform;
        boolean wasComplete = runtime.loadingComplete;
        runtime.loadingRequired = true;
        runtime.loadingComplete = platform.isLoadedAt(dockPos.pos());
        if (!wasComplete && runtime.loadingComplete) {
            IndustryModule.LOGGER.info("[industry] 航线 {} 收到装卸平台的完成结果，放行后续流程", route.routeId());
        }
    }

    private static void clearLoadingRequirement(ShuttleRuntime runtime) {
        runtime.loadingRequired = false;
        runtime.loadingComplete = false;
        runtime.loadingPlatform = null;
    }

    private static void tickRefueling(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                      ShuttleRuntime runtime, RocketContraptionEntity rocket,
                                      RefuelingDockBlockEntity dock, ServerLevel dockLevel,
                                      boolean scanning, long gameTime) {
        // 单边加油：远端接口不加注。万一状态被带到 REFUELING，直接转去停靠等待。
        if (!isHomeSide(route.currentEndpoint())) {
            route.setState(ShuttleState.WAITING_FOR_DEPARTURE);
            data.markDirty();
            return;
        }
        if (!refreshPlan(server, data, route, runtime, rocket, dock, dockLevel, scanning, gameTime)) {
            return;
        }
        // 需求 §3：绑定了装卸平台时，「加油」和「装卸」两项条件都满足才进下一步。
        if (runtime.satisfied && loadingReady(runtime)) {
            beginDwell(route, data, runtime);
            return;
        }
        if (runtime.satisfied) {
            return; // 燃料够了，等平台搬完
        }
        if (runtime.capacityInsufficient) {
            manualFail(route, data, ShuttleError.FUEL_CAPACITY_INSUFFICIENT,
                    "target " + runtime.targetMb + " mB, current+free " + runtime.currentMb);
            return;
        }

        Fluid fuel = runtime.fuel;
        if (fuel == null) {
            autoFail(route, data, ShuttleError.NO_VALID_FUEL);
            return;
        }
        if (!dock.bufferedFluid().isEmpty()
                && NorthstarFuelAdapter.canonicalFluid(dock.bufferedFluid().getFluid()) != fuel) {
            manualFail(route, data, ShuttleError.FUEL_TYPE_MISMATCH,
                    "dock holds a different fuel than the rocket");
            return;
        }

        int missing = runtime.targetMb - runtime.currentMb;
        int moved = RefuelingService.transfer(dock, rocket.getContraption(), fuel, missing,
                IndustryConfig.transferRateMbPerTick());
        if (moved > 0) {
            if (recordRefuelProgressAndShouldBeginDwell(runtime, moved)) {
                beginDwell(route, data, runtime);
            }
            return;
        }

        if (dock.bufferedAmount() <= 0) {
            // 缓存为空：正常等待机械动力管网供液，不是永久错误。
            autoFail(route, data, ShuttleError.FUEL_BUFFER_EMPTY);
        } else if (runtime.capacityInsufficient) {
            manualFail(route, data, ShuttleError.FUEL_CAPACITY_INSUFFICIENT, "no space left for target amount");
        } else {
            autoFail(route, data, ShuttleError.REFUEL_TRANSFER_FAILED);
        }
    }

    /**
     * 记录单 tick 注油进展，并返回「是否已同时满足燃料达标与装卸就绪、可以进入停靠倒计时」。
     *
     * <p>包级可见供单元测试直接验证：注满燃料时必须更新 {@code runtime.satisfied = true}，
     * 但在绑定了装卸平台且装卸未完成时绝不能提前跳进 {@code WAITING_FOR_DEPARTURE}。</p>
     */
    static boolean recordRefuelProgressAndShouldBeginDwell(ShuttleRuntime runtime, int moved) {
        if (moved <= 0) {
            return false;
        }
        runtime.currentMb += moved;
        if (runtime.currentMb >= runtime.targetMb) {
            runtime.satisfied = true;
            return loadingReady(runtime);
        }
        return false;
    }

    /**
     * 服务器在 {@code LAUNCH_REQUESTED} 阶段重启后，内存态 {@code launchTick} 为 {@link Long#MIN_VALUE}；
     * 补记为当前 {@code gameTime} 并返回已等待时长，保证超时判定在重启后依然有效。
     */
    static long elapsedSinceLaunchRequest(ShuttleRuntime runtime, long gameTime) {
        if (runtime.launchTick == Long.MIN_VALUE) {
            runtime.launchTick = gameTime;
        }
        return gameTime - runtime.launchTick;
    }

    static boolean isLaunchGraceExpired(ShuttleRuntime runtime, long gameTime) {
        return elapsedSinceLaunchRequest(runtime, gameTime) > LAUNCH_GRACE_TICKS;
    }

    static boolean isLaunchLostExpired(ShuttleRuntime runtime, long gameTime) {
        return elapsedSinceLaunchRequest(runtime, gameTime) > FLIGHT_LOST_TIMEOUT_TICKS;
    }

    private static void beginDwell(ShuttleRouteData route, ShuttleRouteSavedData data, ShuttleRuntime runtime) {
        route.setState(ShuttleState.WAITING_FOR_DEPARTURE);
        route.setRemainingDwellTicks(route.dwellTicks());
        route.setError(ShuttleError.NONE);
        data.markDirty();
        IndustryModule.LOGGER.info("[industry] 航线 {} 燃料达标（{} / {} mB），停靠等待 {} tick",
                route.routeId(), runtime.currentMb, runtime.targetMb, route.dwellTicks());
    }

    private static void tickDeparture(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                      ShuttleRuntime runtime, RocketContraptionEntity rocket,
                                      RefuelingDockBlockEntity dock, ServerLevel dockLevel,
                                      boolean scanning, long gameTime) {
        // 需求 §3：绑定了装卸平台 → 先等平台返回「装卸完成」，再走停靠倒计时。
        if (!loadingReady(runtime)) {
            return;
        }
        if (scanning) {
            boolean homeSide = isHomeSide(route.currentEndpoint());
            if (!refreshPlan(server, data, route, runtime, rocket, dock, dockLevel, true, gameTime)) {
                if (isWaitableFuelError(runtime.planError)) {
                    if (homeSide) {
                        route.setState(ShuttleState.REFUELING);
                    } else {
                        // 远端没有燃料来源，等下去也不会变好：明确报错让玩家处理。
                        manualFail(route, data, ShuttleError.FUEL_INSUFFICIENT_FOR_RETURN,
                                "remote endpoint has no fuel source; cannot wait for more fuel");
                    }
                    data.markDirty();
                }
                return;
            }
            if (!runtime.satisfied) {
                if (homeSide) {
                    // 轨道距离变化导致需求上升：回去继续加注。
                    route.setState(ShuttleState.REFUELING);
                } else {
                    manualFail(route, data, ShuttleError.FUEL_INSUFFICIENT_FOR_RETURN,
                            "return leg needs " + runtime.requiredMb + " mB, rocket holds " + runtime.currentMb + " mB");
                }
                data.markDirty();
                return;
            }
        }

        long remaining = route.remainingDwellTicks() - 1L;
        route.setRemainingDwellTicks(remaining);
        if (scanning) {
            data.markDirty();
        }
        if (remaining <= 0L) {
            route.setState(ShuttleState.PREFLIGHT_CHECK);
            data.markDirty();
            IndustryModule.LOGGER.info("[industry] 航线 {} 停靠倒计时结束，进入发射前检查", route.routeId());
        }
    }

    private static void tickPreflight(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                      ShuttleRuntime runtime, RocketContraptionEntity rocket,
                                      RefuelingDockBlockEntity dock, ServerLevel dockLevel,
                                      boolean scanning, long gameTime) {
        // 预检每 10 tick 才跑一次：它会真的调用 Northstar 原生需求计算，不能每 tick 重算。
        if (!scanning) {
            return;
        }
        // 需求 §3：装卸没完成不允许进入发射流程（其它条件全部满足也只是等待）。
        if (!loadingReady(runtime)) {
            return;
        }
        // 发射前一定重新调用 Northstar 原生需求计算，不复用加注开始时的估算。
        if (!refreshPlan(server, data, route, runtime, rocket, dock, dockLevel, true, gameTime)) {
            if (isWaitableFuelError(runtime.planError)) {
                failOrWaitForFuel(route, data,
                        "fuel plan unavailable at preflight: " + runtime.planError);
            }
            return;
        }
        if (!runtime.satisfied) {
            failOrWaitForFuel(route, data,
                    "preflight fuel below threshold (" + runtime.currentMb + " / " + runtime.targetMb + " mB)");
            return;
        }

        RocketContraption contraption = rocket.getContraption();

        if (route.rocketIdentity() == null || !route.rocketIdentity().equals(rocket.getUUID())) {
            manualFail(route, data, ShuttleError.ROCKET_IDENTITY_MISMATCH, "bound rocket uuid changed");
            return;
        }
        if (route.launchRequestPending()) {
            return;
        }

        ShuttleEndpointSide targetSide = route.nextEndpoint();
        GlobalPos target = route.endpoint(targetSide);
        if (target == null) {
            manualFail(route, data, ShuttleError.ENDPOINT_NOT_CONFIGURED, "next endpoint is null");
            return;
        }

        ServerLevel destinationLevel = NorthstarRocketAdapter.resolveEndpointLevel(server, target);
        if (destinationLevel == null) {
            manualFail(route, data, ShuttleError.DESTINATION_INVALID,
                    "dimension " + target.dimension().location() + " is not a Northstar planet dimension");
            return;
        }

        // 目标端加注接口：区块已加载时必须存在且绑定正确。
        if (destinationLevel.isLoaded(target.pos())) {
            if (!(destinationLevel.getBlockEntity(target.pos()) instanceof RefuelingDockBlockEntity)) {
                manualFail(route, data, ShuttleError.DOCK_NOT_FOUND,
                        "destination dock missing at " + target.pos());
                return;
            }
            if (!isDockBound(server, route, targetSide, target)) {
                manualFail(route, data, ShuttleError.DOCK_NOT_FOUND,
                        "destination dock is not bound to endpoint " + targetSide);
                return;
            }
            // 同一个接口不能被两艘火箭占用（本版单火箭，但仍然显式校验）。
            if (!NorthstarRocketAdapter.findLandedNear(destinationLevel, target.pos(),
                    IndustryConfig.detectionRadius()).isEmpty()) {
                manualFail(route, data, ShuttleError.DOCK_NOT_FOUND,
                        "destination dock already occupied by another rocket");
                return;
            }
        }

        // 燃料不足 → 回加注阶段继续等（始发站）；远端没有燃料来源，这类情况在前面已经转成错误。
        if (!NorthstarFuelAdapter.nativeFuelSufficient(contraption, dockLevel, destinationLevel,
                isHomeSide(route.currentEndpoint()))) {
            if (isHomeSide(route.currentEndpoint())) {
                route.setState(ShuttleState.REFUELING);
                data.markDirty();
                IndustryModule.LOGGER.info("[industry] 航线 {} 原生口径燃料仍不足（{} mB / 需求 {} mB），回到加注等待",
                        route.routeId(), runtime.currentMb, runtime.requiredMb);
            } else {
                manualFail(route, data, ShuttleError.FUEL_INSUFFICIENT_FOR_RETURN,
                        "native fuel check failed at remote endpoint");
            }
            return;
        }

        // 结构/组件（控制台、Auto Lander、推进器、隔热、星际导航）逐项判定，报得比 “Northstar 拒绝” 具体。
        ShuttleError usability = NorthstarRocketAdapter.evaluateUsability(rocket, dockLevel, destinationLevel);
        if (usability != ShuttleError.NONE) {
            manualFail(route, data, usability, "usability check failed at launch time");
            return;
        }

        // 自动返程用不到返程票：起飞前清一次，避免它占着火箭站槽位或掉到地上。
        int cleared = NorthstarRocketAdapter.clearReturnTickets(contraption);
        if (cleared > 0) {
            IndustryModule.LOGGER.info("[industry] 航线 {} 清理火箭站里的返程票 {} 张", route.routeId(), cleared);
        }

        // 火箭是高价值资产：起飞前留一份完整快照，万一实体在存档往返里丢了还能原样恢复。
        RocketRecovery.snapshotBeforeLaunch(server, route, rocket);

        // 起飞前立刻强加载两端与火箭自身区块，并为目标落点挂上传送门区块票据（防止跨维度落进未 tick 的区块）。
        ensureInFlightChunks(server, route, rocket);
        ShuttleChunkLoader.ensurePortalDestinationReady(destinationLevel, target.pos(), destinationLevel != dockLevel);

        NorthstarRocketAdapter.LaunchOutcome outcome = NorthstarRocketAdapter.requestNativeLaunch(rocket, target);
        if (!outcome.success()) {
            manualFail(route, data, outcome.error(), outcome.detail());
            return;
        }

        route.setLaunchRequestPending(true);
        route.setState(ShuttleState.LAUNCH_REQUESTED);
        runtime.launchTick = gameTime;
        // 火箭起飞：本程的装卸结果作废，下一次停靠要重新等平台。
        runtime.loadingComplete = false;
        runtime.loadingPlatform = null;
        data.markDirty();
        IndustryModule.LOGGER.info("[industry] 航线 {} 从端点 {} 发射，目标 {} @ {}",
                route.routeId(), route.currentEndpoint(), target.dimension().location(), target.pos());
    }

    // ------------------------------------------------------------------ 发射请求 / 飞行阶段

    private static void tickLaunchRequested(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                            ShuttleRuntime runtime, long gameTime) {
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null) {
            if (isLaunchLostExpired(runtime, gameTime)) {
                route.setLaunchRequestPending(false);
                manualFail(route, data, ShuttleError.UNEXPECTED_ROCKET_STATE, "rocket disappeared after launch request");
            }
            return;
        }

        LaunchStatus status = rocket.getStatus();
        if (status != LaunchStatus.WAITING) {
            route.setState(ShuttleState.IN_FLIGHT);
            runtime.waitingSince = Long.MIN_VALUE;
            data.markDirty();
            IndustryModule.LOGGER.info("[industry] 航线 {} 火箭进入 Northstar 飞行状态 {}，端点钟点不再加注",
                    route.routeId(), status);
            return;
        }

        // 仍是 WAITING：原生倒计时没有启动，或被玩家取消。
        if (isLaunchGraceExpired(runtime, gameTime)) {
            route.setLaunchRequestPending(false);
            manualFail(route, data, ShuttleError.LAUNCH_REJECTED,
                    "rocket is still WAITING " + LAUNCH_GRACE_TICKS + " ticks after launch request");
        }
    }

    private static void tickInFlight(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                     ShuttleRuntime runtime, boolean scanning) {
        // 飞行阶段完全交给 Northstar，附属模组只在扫描 tick 观察一次，避免每 tick 查实体。
        if (!scanning) {
            return;
        }
        GlobalPos destination = route.endpoint(route.nextEndpoint());
        GlobalPos origin = route.endpoint(route.currentEndpoint());
        int radius = IndustryConfig.detectionRadius();

        // 飞行期间持续保住目标落点与出发端的 PORTAL 票据，防止空维度空置超时或跨维度传送时目标区块未晋升 ENTITY_TICKING。
        if (destination != null) {
            ServerLevel destLevel = server.getLevel(destination.dimension());
            ShuttleChunkLoader.ensurePortalDestinationReady(destLevel, destination.pos(), false);
        }

        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null) {
            // 实体可能位于未加载区块里 —— 只有目标端点区块已加载且长期找不到才判定丢失。
            if (isEndpointLoaded(server, destination)) {
                if (runtime.waitingSince == Long.MIN_VALUE) {
                    runtime.waitingSince = server.overworld().getGameTime();
                } else if (server.overworld().getGameTime() - runtime.waitingSince > FLIGHT_LOST_TIMEOUT_TICKS) {
                    boolean backup = RocketRecovery.hasBackup(server, route);
                    IndustryModule.LOGGER.error(
                            "[industry] 航线 {} 的火箭实体 {} 在目标端点区块已加载的情况下仍找不到（可能丢失）。"
                                    + "快照存在={}；如确认丢失，用 /northstar_shuttle restore 从快照恢复",
                            route.routeId(), route.rocketIdentity(), backup);
                    route.setLaunchRequestPending(false);
                    manualFail(route, data, ShuttleError.ROCKET_NOT_FOUND,
                            "rocket entity lost while destination chunk was loaded (backup=" + backup + ")");
                }
            }
            return;
        }

        runtime.waitingSince = Long.MIN_VALUE;

        // 保住火箭当前实际所在区块（哪怕它停靠/升空在接口检测半径边缘、跨出 endpointChunkRadius）。
        if (rocket.level() instanceof ServerLevel rocketLevel) {
            ShuttleChunkLoader.ensurePortalDestinationReady(rocketLevel, rocket.blockPosition(), false);
        }

        if (!NorthstarRocketAdapter.isLanded(rocket)) {
            return; // Northstar 还在飞：只观察，绝不改写飞行状态
        }

        if (destination != null && NorthstarRocketAdapter.isWithinDockBox(rocket, destination, radius)) {
            ShuttleEndpointSide arrived = route.nextEndpoint();
            // Northstar 刚在着陆时塞了一张返程票，落地后立刻清掉。
            int cleared = NorthstarRocketAdapter.clearReturnTickets(rocket.getContraption());
            if (cleared > 0) {
                IndustryModule.LOGGER.info("[industry] 航线 {} 抵达后清理返程票 {} 张", route.routeId(), cleared);
            }
            route.setCurrentEndpoint(arrived);
            route.setNextEndpoint(arrived.opposite());
            route.setState(ShuttleState.DOCKED);
            route.setError(ShuttleError.NONE);
            route.setLaunchRequestPending(false);
            runtime.reset();
            runtime.rocketId = rocket.getUUID();
            data.markDirty();
            IndustryModule.LOGGER.info("[industry] 航线 {} 火箭抵达端点 {}（{} @ {}）",
                    route.routeId(), arrived, destination.dimension().location(), destination.pos());
            return;
        }

        if (origin != null && NorthstarRocketAdapter.isWithinDockBox(rocket, origin, radius)) {
            // 回到出发端：起飞被取消或在原地着陆，回到等待并重新走流程。
            route.setState(ShuttleState.WAITING_FOR_DOCK);
            route.setLaunchRequestPending(false);
            route.setError(ShuttleError.NONE);
            runtime.reset();
            runtime.rocketId = rocket.getUUID();
            data.markDirty();
            IndustryModule.LOGGER.info("[industry] 航线 {} 火箭仍在出发端 {}，回到等待停靠",
                    route.routeId(), route.currentEndpoint());
            return;
        }

        // 着陆在两端接口检测盒之外：必须转入 ERROR（DESTINATION_INVALID 需要玩家介入），不能永久留在 IN_FLIGHT 占着区块。
        route.setLaunchRequestPending(false);
        manualFail(route, data, ShuttleError.DESTINATION_INVALID,
                "rocket landed outside both dock boxes at " + rocket.level().dimension().location()
                        + " @ " + rocket.blockPosition());
    }

    // ------------------------------------------------------------------ 燃料计划

    private static boolean refreshPlan(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                       ShuttleRuntime runtime, RocketContraptionEntity rocket,
                                       RefuelingDockBlockEntity dock, ServerLevel dockLevel,
                                       boolean force, long gameTime) {
        if (!force) {
            // 还没算过（刚进入加注/刚切换端点）或上一次计算失败：等下一个扫描 tick。
            if (runtime.planTick == Long.MIN_VALUE) {
                return false;
            }
            return runtime.planError == ShuttleError.NONE;
        }

        GlobalPos target = route.endpoint(route.nextEndpoint());
        ServerLevel destinationLevel = NorthstarRocketAdapter.resolveEndpointLevel(server, target);
        if (destinationLevel == null) {
            manualFail(route, data, ShuttleError.DESTINATION_INVALID, "next endpoint dimension is not a planet");
            runtime.planTick = gameTime;
            runtime.planError = ShuttleError.DESTINATION_INVALID;
            return false;
        }

        // 单边加油：只有始发站（端点 A 一侧）加油，而且必须备足“往返”用量；
        // 远端（端点 B）没有加油能力，只按“返程够不够”判定，不要求加满。
        boolean homeSide = isHomeSide(route.currentEndpoint());

        Fluid preferred = dock.bufferedFluid().isEmpty() ? null : dock.bufferedFluid().getFluid();
        NorthstarFuelAdapter.FuelPlan plan = NorthstarFuelAdapter.plan(
                rocket.getContraption(), dockLevel, destinationLevel,
                route.reservePercent(), homeSide, homeSide, preferred);

        runtime.planTick = gameTime;
        runtime.planError = plan.error();
        runtime.currentMb = plan.currentMb();
        runtime.targetMb = plan.targetMb();
        runtime.requiredMb = plan.requiredMb();
        runtime.fuel = plan.fuel();
        runtime.capacityInsufficient = plan.capacityInsufficient();
        runtime.satisfied = plan.satisfied();

        if (!plan.ok()) {
            autoFail(route, data, plan.error());
            return false;
        }
        route.setSelectedFuel(runtime.fuel == null
                ? null
                : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(runtime.fuel));
        if (runtime.capacityInsufficient) {
            manualFail(route, data, ShuttleError.FUEL_CAPACITY_INSUFFICIENT,
                    (homeSide ? "round-trip " : "return-leg ")
                            + "requirement " + runtime.requiredMb + " mB exceeds tank capacity, current "
                            + runtime.currentMb + " mB");
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ 工具

    /** 单边加油规则：只有端点 A（自动航线控制器所在那一侧的始发站）负责加油。 */
    private static boolean isHomeSide(ShuttleEndpointSide side) {
        return side == ShuttleEndpointSide.A;
    }

    /**
     * 火箭是否已经回到“家”：已着陆，且位于端点 A 的维度（= 控制器所在维度）。
     *
     * <p>关闭航线时以它作为收尾条件 —— 单边加油下把火箭停在远端就再也回不来了。</p>
     */
    public static boolean isAtHomeDimension(MinecraftServer server, ShuttleRouteData route) {
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home == null) {
            return true; // 没有始发站就没什么可等的
        }
        if (route.state().inFlightLike()) {
            return false; // 还在飞：必须等落地
        }
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null) {
            // 取不到实体多半是区块没加载，退回“最后一次已知位置”：停在 B 端就不算回家。
            return route.currentEndpoint() != ShuttleEndpointSide.B;
        }
        return NorthstarRocketAdapter.isLanded(rocket)
                && rocket.level().dimension().equals(home.dimension());
    }

    /** 执行“返航后关闭”。 */
    public static void stopAfterReturn(ShuttleRouteData route, ShuttleRouteSavedData data) {
        route.setStopAfterReturn(false);
        route.setEnabled(false);
        route.setState(ShuttleState.DISABLED);
        route.setError(ShuttleError.NONE);
        route.setLaunchRequestPending(false);
        route.resetRuntimeState();
        data.markDirty();
        IndustryModule.LOGGER.info("[industry] 航线 {} 已回到始发站维度，关闭请求执行：停止循环", route.routeId());
    }

    /**
     * 启用中/飞行中才保持两个端点区块加载；关闭或暂停时释放，避免长期占着区块。
     * 这一步是“无人值守循环能跑起来”的关键：火箭只有在区块加载时才会下降着陆，
     * 本模组也只有在那时才能检测到站。
     *
     * <p>同样要保住<b>装卸平台所在的区块</b>：平台要靠自己的 tick 推进等待时长与搬运，
     * 区块卸载它就不动，而状态机又在等它的「装卸完成」结果 —— 那会变成一次永久等待。</p>
     */
    private static void updateEndpointChunkLoading(MinecraftServer server, ShuttleRouteData route) {
        // 飞行阶段**无条件**保住两端区块（且至少 3×3）：Northstar 的跨维度传送会把火箭实体加进目标区块，
        // 目标区块若未加载，实体会落进 Visibility.HIDDEN 的段里不 tick、查不到，服务器存档/重启后还可能丢失。
        // 所以配置只影响“启用中”的常驻加载，飞行中一律强制。
        boolean inFlight = route.state().inFlightLike();
        boolean want = inFlight || (IndustryConfig.loadEndpointChunks() && route.enabled());
        int radius = inFlight
                ? Math.max(1, IndustryConfig.endpointChunkRadius())
                : IndustryConfig.endpointChunkRadius();
        // 票据 owner = 航线控制器坐标：每条航线的强加载集合彼此独立，
        // 释放时也不会顺手把别的航线（或玩家 /forceload）的区块放掉。
        BlockPos owner = ticketOwnerOf(route);
        if (owner == null) {
            return;
        }
        int applyRadius = want ? radius : 4;
        NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.A), applyRadius, owner, want);
        NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.B), applyRadius, owner, want);
        // 装卸平台与控制器：平台要靠自己的 tick 推进，控制器要靠自己的方块实体拿到航线状态。
        // 两者可能是跨区块边界的邻居，所以两个区块都要保住。
        NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.loadingPlatformPos(), owner, want);
        NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.controllerPos(), owner, want);

        if (inFlight) {
            resetLevelEmptyTime(server, route.endpoint(ShuttleEndpointSide.A));
            resetLevelEmptyTime(server, route.endpoint(ShuttleEndpointSide.B));
        }
    }

    /** 起飞前与跨维度传送前立刻强加载两端区块并保住火箭当前所在区块。 */
    public static void ensureInFlightChunks(MinecraftServer server, ShuttleRouteData route,
                                            @Nullable RocketContraptionEntity rocket) {
        BlockPos owner = ticketOwnerOf(route);
        int radius = Math.max(1, IndustryConfig.endpointChunkRadius());
        if (owner != null) {
            NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.A), radius, owner, true);
            NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.B), radius, owner, true);
            NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.loadingPlatformPos(), owner, true);
            NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.controllerPos(), owner, true);
        }
        resetLevelEmptyTime(server, route.endpoint(ShuttleEndpointSide.A));
        resetLevelEmptyTime(server, route.endpoint(ShuttleEndpointSide.B));
        if (rocket != null && rocket.level() instanceof ServerLevel rocketLevel) {
            ShuttleChunkLoader.ensurePortalDestinationReady(rocketLevel, rocket.blockPosition(), false);
        }
    }

    private static void resetLevelEmptyTime(MinecraftServer server, @Nullable GlobalPos pos) {
        if (pos == null) {
            return;
        }
        ServerLevel level = server.getLevel(pos.dimension());
        if (level != null) {
            level.resetEmptyTime();
        }
    }

    /**
     * 释放某条航线单个端点的强加载票据（改绑端点、解绑接口或拆掉接口时在清空坐标<b>之前</b>调用，
     * 避免旧端点坐标被覆写后票据永久泄漏）。
     */
    public static void releaseEndpointChunkLoading(MinecraftServer server, ShuttleRouteData route,
                                                   @Nullable GlobalPos endpoint) {
        BlockPos owner = ticketOwnerOf(route);
        if (owner == null || endpoint == null) {
            return;
        }
        NorthstarRocketAdapter.applyEndpointChunkLoading(server, endpoint, 4, owner, false);
    }

    /** 清理在飞行途中被拆掉的端点（登记表已无记录）：落地后先释放强加载再置空。 */
    private static void pruneRemovedEndpoints(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route) {
        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
        boolean changed = false;
        for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
            GlobalPos endpoint = route.endpoint(side);
            if (endpoint != null && registry.get(endpoint) == null) {
                releaseEndpointChunkLoading(server, route, endpoint);
                route.setEndpoint(side, null);
                route.setEnabled(false);
                if (route.state() != ShuttleState.DISABLED) {
                    route.setState(ShuttleState.DISABLED);
                }
                changed = true;
            }
        }
        if (changed) {
            data.markDirty();
        }
    }

    /** 尝试把当前端点切换到另一端（绑定火箭已着陆在另一端检测盒内时返回 true）。 */
    private static boolean trySwitchToOppositeEndpoint(ShuttleRouteSavedData data, ShuttleRouteData route,
                                                       ShuttleRuntime runtime, ShuttleEndpointSide currentSide,
                                                       int radius, RocketContraptionEntity bound) {
        ShuttleEndpointSide other = currentSide.opposite();
        GlobalPos otherEndpoint = route.endpoint(other);
        if (otherEndpoint != null && NorthstarRocketAdapter.isLanded(bound)
                && NorthstarRocketAdapter.isWithinDockBox(bound, otherEndpoint, radius)) {
            route.setCurrentEndpoint(other);
            route.setNextEndpoint(currentSide);
            runtime.rocketId = bound.getUUID();
            data.markDirty();
            IndustryModule.LOGGER.info("[industry] 航线 {} 的火箭实际停在端点 {}，自动切换当前端点",
                    route.routeId(), other);
            return true;
        }
        return false;
    }

    /**
     * 本航线的票据 owner：航线控制器坐标。
     *
     * <p>没有控制器坐标的航线（正常不会出现，控制器创建航线时一定写入）不做强加载 ——
     * 用一个临时 owner 加票据，之后就没有任何办法释放它，只会变成永久泄漏的强加载区块。</p>
     */
    @Nullable
    private static BlockPos ticketOwnerOf(ShuttleRouteData route) {
        GlobalPos controller = route.controllerPos();
        return controller == null ? null : controller.pos();
    }

    /** 释放本航线所有强加载票据（拆除控制器 / 清理航线时调用）。 */
    public static void releaseChunkLoading(MinecraftServer server, ShuttleRouteData route) {
        BlockPos owner = ticketOwnerOf(route);
        if (owner == null) {
            return;
        }
        // 按「可能用过的最大半径」一次性释放：票据按 owner+chunk 精确匹配，
        // 释放一个本来就没被强制加载的区块是无害的 no-op（{@code remove} 返回 false）。
        // 这样即便玩家中途改过 chunkLoadRadius，也不会漏下一圈永久的强加载区块。
        int maxRadius = 4;
        NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.A), maxRadius, owner, false);
        NorthstarRocketAdapter.applyEndpointChunkLoading(server, route.endpoint(ShuttleEndpointSide.B), maxRadius, owner, false);
        NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.loadingPlatformPos(), owner, false);
        NorthstarRocketAdapter.applyPlatformChunkLoading(server, route.controllerPos(), owner, false);
    }

    /**
     * 彻底丢弃一条航线（控制器被拆 / 落地后的延迟清理）。
     *
     * <p>清理顺序是有讲究的：先按<b>原始</b>坐标释放强加载票据、解除接口绑定、清空火箭快照，
     * 最后才从 {@link ShuttleRouteSavedData} 里删掉航线本身 —— 一旦删掉，那些坐标就再也查不到了
     * （票据就成了永久泄漏的强加载区块）。</p>
     */
    public static void discardRoute(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route) {
        UUID routeId = route.routeId();
        releaseChunkLoading(server, route);
        RefuelingDockRegistry.get(server).clearBindingsOfRoute(routeId);
        GlobalPos platform = route.loadingPlatformPos();
        GlobalPos controller = route.controllerPos();
        if (platform != null && controller != null) {
            RocketLoadingPlatformRegistry.get(server).unbind(platform, controller);
        }
        ShuttleRocketBackup.get(server).clear(routeId);
        data.remove(routeId);
        IndustryModule.LOGGER.info("[industry] 航线 {} 已清理（控制器拆除后{}）",
                routeId, route.pendingCleanupAfterLanding() ? "等待火箭落地完成" : "立即");
    }

    /**
     * 未启用状态下的“只加油”流程。
     *
     * <p>只要航线绑定了一艘火箭、而那艘火箭就停在某个加注接口上，就先把它的储罐补满。</p>
     * <p>这一步<b>与启用状态无关</b>，否则会出现“没油 → 不能启用 → 不能加油”的死锁；
     * 也不要求已经配置端点，因为补满储罐不需要知道目的地。</p>
     */
    private static void tickIdleRefuel(MinecraftServer server, ShuttleRouteSavedData data, ShuttleRouteData route,
                                       ShuttleRuntime runtime, boolean scanning, long gameTime) {
        if (route.rocketIdentity() == null) {
            runtime.idleDock = null;
            return;
        }

        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        if (rocket == null || !NorthstarRocketAdapter.isLanded(rocket)) {
            if (scanning) {
                runtime.idleDock = null;
            }
            return;
        }

        if (scanning || runtime.idleDock == null) {
            runtime.idleDock = locateRefuelDock(server, route, rocket);
        }
        RefuelingDockBlockEntity dock = runtime.idleDock;
        if (dock == null || dock.isRemoved() || !(dock.getLevel() instanceof ServerLevel dockLevel)) {
            runtime.idleDock = null;
            return;
        }

        int radius = IndustryConfig.detectionRadius();
        GlobalPos dockPos = GlobalPos.of(dockLevel.dimension(), dock.getBlockPos());
        if (!NorthstarRocketAdapter.isWithinDockBox(rocket, dockPos, radius)) {
            runtime.idleDock = null;
            return;
        }

        Fluid preferred = dock.bufferedFluid().isEmpty() ? null : dock.bufferedFluid().getFluid();
        NorthstarFuelAdapter.FuelPlan plan = NorthstarFuelAdapter.topOffPlan(rocket.getContraption(), preferred);

        runtime.planTick = gameTime;
        runtime.planError = plan.error();
        runtime.currentMb = plan.currentMb();
        runtime.targetMb = plan.targetMb();
        runtime.requiredMb = plan.requiredMb();
        runtime.fuel = plan.fuel();
        runtime.capacityInsufficient = plan.capacityInsufficient();
        runtime.satisfied = plan.satisfied();

        if (!plan.ok() || plan.satisfied() || plan.fuel() == null) {
            return;
        }
        Fluid fuel = plan.fuel();
        if (!dock.bufferedFluid().isEmpty()
                && NorthstarFuelAdapter.canonicalFluid(dock.bufferedFluid().getFluid()) != fuel) {
            return; // 不同燃料绝不混加
        }

        int moved = RefuelingService.transfer(dock, rocket.getContraption(), fuel,
                plan.targetMb() - plan.currentMb(), IndustryConfig.transferRateMbPerTick());
        if (moved > 0) {
            runtime.currentMb += moved;
        }
    }

    /** 找到一个可以给这艘火箭加油的接口。单边加油：只认始发站（端点 A）那一端。 */
    @Nullable
    private static RefuelingDockBlockEntity locateRefuelDock(MinecraftServer server, ShuttleRouteData route,
                                                             RocketContraptionEntity rocket) {
        if (!(rocket.level() instanceof ServerLevel level)) {
            return null;
        }
        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
        int radius = IndustryConfig.detectionRadius();

        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home != null) {
            // 端点已配：远端（B）接口不加油，停在 B 端时这里直接返回 null。
            if (!home.dimension().equals(level.dimension())) {
                return null;
            }
            if (!NorthstarRocketAdapter.isWithinDockBox(rocket, home, radius)) {
                return null;
            }
            if (!level.isLoaded(home.pos()) || !(level.getBlockEntity(home.pos()) instanceof RefuelingDockBlockEntity dock)) {
                return null;
            }
            return dock;
        }

        // 端点还没配：允许先在任何“未被别的航线占用”的接口上把油补起来，方便先加油再配端点。
        RefuelingDockRegistry.DockRecord best = null;
        double bestDistance = Double.MAX_VALUE;
        for (RefuelingDockRegistry.DockRecord record : registry.sorted()) {
            if (!record.pos().dimension().equals(level.dimension())) {
                continue;
            }
            if (record.routeId() != null && !record.routeId().equals(route.routeId())) {
                continue; // 属于别的航线
            }
            if (!NorthstarRocketAdapter.isWithinDockBox(rocket, record.pos(), radius)) {
                continue;
            }
            BlockPos dockPos = record.pos().pos();
            if (!level.isLoaded(dockPos) || !(level.getBlockEntity(dockPos) instanceof RefuelingDockBlockEntity dock)) {
                continue;
            }
            double distance = rocket.position().distanceToSqr(Vec3.atCenterOf(dockPos));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = record;
            }
        }
        if (best == null) {
            return null;
        }
        return level.getBlockEntity(best.pos().pos()) instanceof RefuelingDockBlockEntity dock ? dock : null;
    }

    /** 加载条件：没绑平台 → 直接放行；绑了平台 → 必须已经返回「装卸完成」。 */
    private static boolean loadingReady(ShuttleRuntime runtime) {
        return !runtime.loadingRequired || runtime.loadingComplete;
    }

    /** 这些错误只是“暂时没油”，应该原地等，而不是把航线冻在错误状态。 */
    private static boolean isWaitableFuelError(ShuttleError error) {
        return error == ShuttleError.NO_VALID_FUEL
                || error == ShuttleError.FUEL_BUFFER_EMPTY
                || error == ShuttleError.REFUEL_TRANSFER_FAILED;
    }

    /**
     * 预检阶段发现燃料不足/算不出来时该怎么处理。
     *
     * <p>始发站（A 端）回加注阶段继续等 —— 轨道距离随时间变化，需求可能又降回去；
     * 远端（B 端）<b>没有加油能力</b>，等下去只会永远等，必须直接报错让玩家处理。</p>
     *
     * <p>旧实现预检阶段一律 {@code setState(REFUELING)}，于是停在 B 端的火箭被切进
     * “加注中”：{@code tickRefueling} 一进来就把非 A 端推回 {@code WAITING_FOR_DEPARTURE}，
     * {@code tickDeparture} 又因为燃料不足推回 {@code REFUELING} —— 两个状态来回推、
     * 每 10 tick 一次，整条航线在 B 端永久振荡，火箭永远不回家。</p>
     */
    private static void failOrWaitForFuel(ShuttleRouteData route, ShuttleRouteSavedData data, String detail) {
        if (isHomeSide(route.currentEndpoint())) {
            route.setState(ShuttleState.REFUELING);
            data.markDirty();
            return;
        }
        manualFail(route, data, ShuttleError.FUEL_INSUFFICIENT_FOR_RETURN, detail);
    }

    /** 端点接口是否仍然登记在本航线的这一端上（绑定关系存在 {@link RefuelingDockRegistry}）。 */
    private static boolean isDockBound(MinecraftServer server, ShuttleRouteData route,
                                       ShuttleEndpointSide side, GlobalPos dockPos) {
        RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
        RefuelingDockRegistry.DockRecord record = registry.get(dockPos);
        return record != null
                && route.routeId().equals(record.routeId())
                && record.side() == side;
    }

    private static ShuttleEndpointSide resolveCurrentSide(MinecraftServer server, ShuttleRouteData route,
                                                          ShuttleRuntime runtime) {
        ShuttleEndpointSide side = route.currentEndpoint();
        if (side != ShuttleEndpointSide.UNKNOWN) {
            return side;
        }

        if (route.rocketIdentity() != null) {
            RocketContraptionEntity bound = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
            if (bound != null && NorthstarRocketAdapter.isLanded(bound)) {
                int radius = IndustryConfig.detectionRadius();
                for (ShuttleEndpointSide candidate : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
                    GlobalPos endpoint = route.endpoint(candidate);
                    if (endpoint != null && NorthstarRocketAdapter.isWithinDockBox(bound, endpoint, radius)) {
                        route.setCurrentEndpoint(candidate);
                        route.setNextEndpoint(candidate.opposite());
                        runtime.rocketId = bound.getUUID();
                        return candidate;
                    }
                }
            }
        }
        return ShuttleEndpointSide.A;
    }

    @Nullable
    private static RocketContraptionEntity pick(List<RocketContraptionEntity> candidates, @Nullable java.util.UUID identity) {
        if (candidates.isEmpty()) {
            return null;
        }
        if (identity == null) {
            return candidates.size() == 1 ? candidates.get(0) : null;
        }
        for (RocketContraptionEntity candidate : candidates) {
            if (identity.equals(candidate.getUUID())) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isEndpointLoaded(MinecraftServer server, @Nullable GlobalPos pos) {
        if (pos == null) {
            return false;
        }
        ServerLevel level = server.getLevel(pos.dimension());
        return level != null && level.isLoaded(pos.pos());
    }

    private static void autoFail(ShuttleRouteData route, ShuttleRouteSavedData data, ShuttleError error) {
        if (route.error() != error) {
            route.setError(error);
            data.markDirty();
        }
    }

    private static void manualFail(ShuttleRouteData route, ShuttleRouteSavedData data, ShuttleError error, String detail) {
        ShuttleState previous = route.state();
        route.setError(error);
        route.setState(ShuttleState.ERROR);
        data.markDirty();
        IndustryModule.LOGGER.warn("[industry] 航线 {} 进入错误状态 {}（原状态 {}，火箭 {}）：{}",
                route.routeId(), error, previous, route.rocketIdentity(), detail);
    }
}
