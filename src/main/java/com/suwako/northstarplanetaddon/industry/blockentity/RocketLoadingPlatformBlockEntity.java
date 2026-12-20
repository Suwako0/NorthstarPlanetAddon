package com.suwako.northstarplanetaddon.industry.blockentity;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.menu.RocketLoadingPlatformMenu;
import com.suwako.northstarplanetaddon.industry.network.RocketLoadingPlatformStatusPayload;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import com.suwako.northstarplanetaddon.industry.shuttle.data.LoadingPlatformMode;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import com.suwako.northstarplanetaddon.industry.shuttle.loading.RocketLoadingService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 火箭装卸平台方块实体。
 *
 * <p>职责（需求 §4）：</p>
 * <ol>
 *   <li><b>绑定</b>：放在自动航线控制器<b>相邻</b>方块时自动登记绑定（见
 *       {@link RocketLoadingPlatformRegistry}），一个控制器只绑一台；界面上显示「被绑定 / 未被绑定」。</li>
 *   <li><b>装卸</b>：火箭停靠期间扫描动态结构（{@code Contraption}）里所有 Create「物品保险库」
 *       （{@code ItemVaultMountedStorage}）：卸货模式把里面的东西搬进自己的缓存格，
 *       装货模式反过来把缓存的物品填回保险库。</li>
 *   <li><b>时长</b>：先等 {@link #waitSeconds()} 秒，再逐个保险库搬运（每 tick 每个保险库一格）；
 *       整个过程结束后向控制器返回「装卸完成」结果（{@link #isLoadedAt(BlockPos)}）。</li>
 * </ol>
 *
 * <p><b>缓存格是双向的</b>：侧面接安山/黄铜漏斗、下方接漏斗或溜槽都能对着它抽出/送入，
 * 因为 NeoForge 物品能力对它的 9 个格子同时开放 {@code insert} 与 {@code extract}。</p>
 *
 * <p>装卸平台<b>不</b>推进航线状态机，它只是控制器流程里的一个"门"：状态机在
 * {@code REFUELING / WAITING_FOR_DEPARTURE} 阶段轮询 {@link #isLoadedAt(BlockPos)}。</p>
 */
public class RocketLoadingPlatformBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    // ------------------------------------------------------------------ 常量

    /** 缓存格数：界面上正好一排。 */
    public static final int CACHE_SIZE = 9;
    /** 装卸等待时长的下限 / 上限（秒）。 */
    public static final int MIN_WAIT_SECONDS = 10;
    public static final int MAX_WAIT_SECONDS = 60;
    /** 等待时长每次调整的步长（秒）。 */
    public static final int WAIT_STEP_SECONDS = 5;
    /** 构造器里用的固定默认等待时长（秒）。真实默认值在首次服务端 tick 从配置读入。 */
    private static final int FALLBACK_WAIT_SECONDS = 15;

    /** 界面数值（状态快照）同步间隔。 */
    private static final int STATUS_INTERVAL_TICKS = 5;

    // ------------------------------------------------------------------ 数据

    private final ItemStackHandler cache = new ItemStackHandler(CACHE_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            // 任何内容变化（自己搬运、或外部管道/漏斗抽走与送入）都算「有进展」：
            // 卸货模式下缓存被抽空正是继续搬运的前提，不能被当成卡死。
            cacheRevision++;
            if (level != null) {
                level.blockEntityChanged(worldPosition);
            }
        }
    };

    /** 对外暴露的缓存能力（9 格全部可进可出）。 */
    private final IItemHandler itemHandler = cache;

    /** 缓存内容的单调递增版本号：用于识别「外部管道把缓存抽走了」这种进展。 */
    private int cacheRevision;
    /** 上一 tick 观察到的版本号。 */
    private int lastCacheRevision = -1;

    private LoadingPlatformMode mode = LoadingPlatformMode.UNLOAD;
    private int waitSeconds = FALLBACK_WAIT_SECONDS;
    /** 等待时长是否已经从配置初始化过（构造器里不能读配置，见 {@link #applyConfiguredWaitSeconds()}）。 */
    private boolean waitSecondsConfigured;
    /** 是否是从存档还原出来的（还原过的平台不要用配置默认值覆盖它的等待时长）。 */
    private boolean loadedFromDisk;

    /** 绑定的控制器位置（由 {@link RocketLoadingPlatformRegistry} 维护；方块实体里只是缓存副本）。 */
    @Nullable
    private GlobalPos controllerPos;

    /** 本周期服务过的加注接口（决定「装卸完成」对哪一端有效）。 */
    @Nullable
    private GlobalPos cycleDockPos;
    @Nullable
    private UUID cycleRocketId;

    private int waitTicks;
    private int transferTicks;
    private int movedCount;

    /** 本周期是否已经开始 / 已经搬完。 */
    private boolean cycleStarted;
    private boolean cycleDone;

    /** 连续没有搬运进展的 tick 数。 */
    private int noProgressTicks;

    private int tickCounter;

    // ------------------------------------------------------------------ 客户端镜像（WP-9 / 9.1.6）
    //
    // 护目镜信息是在客户端算的，而这个方块实体原来只把状态推给「打开界面的玩家」。
    // 于是客户端那份 BlockEntity 全是默认值：模式永远 UNLOAD、缓存 0/9、永远显示「未绑定」。
    // 下面几个字段只由 block-entity 更新标签填充（服务端 tick 里对比快照后 sendBlockUpdated）。
    private boolean syncedBound;
    private int syncedCachedCount;
    private boolean syncedCacheEmpty = true;
    /** 上一次推给客户端的快照，用来避免每 5 tick 无脑发包。 */
    @Nullable
    private CompoundTag lastClientSnapshot;

    public RocketLoadingPlatformBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ROCKET_LOADING_PLATFORM.get(), pos, state);
        // 构造器里**不读** IndustryConfig：方块实体可能早于服务端配置加载就被创建，
        // 那时 SPEC 未加载，直接 get() 会抛异常。真实默认值在首次 serverTick 补齐。
        this.waitSeconds = FALLBACK_WAIT_SECONDS;
    }

    /**
     * 首次服务端 tick 时从配置补上「新建平台的默认等待时长」。
     *
     * <p>读档进来的平台 {@code WaitSeconds} 已经在 {@code loadAdditional} 里还原过，这里不再覆盖。</p>
     */
    private void applyConfiguredWaitSeconds() {
        if (waitSecondsConfigured) {
            return;
        }
        waitSecondsConfigured = true;
        if (loadedFromDisk) {
            return;
        }
        waitSeconds = IndustryConfig.defaultLoadingPlatformWaitSeconds();
    }

    // ------------------------------------------------------------------ 对外访问

    /** 缓存（9 格）——界面的槽位与漏斗/管道都用它。 */
    public ItemStackHandler cache() {
        return cache;
    }

    /** 对外物品能力：所有面都可进可出（漏斗 / 溜槽 / 管道 / 动力臂通用）。 */
    public IItemHandler itemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    public LoadingPlatformMode mode() {
        return mode;
    }

    public int waitSeconds() {
        return waitSeconds;
    }

    /** 设置等待时长（秒），自动夹在 10–60 秒。 */
    public void setWaitSeconds(int seconds) {
        int clamped = Math.max(MIN_WAIT_SECONDS, Math.min(MAX_WAIT_SECONDS, seconds));
        if (clamped == waitSeconds) {
            return;
        }
        waitSeconds = clamped;
        setChanged();
    }

    /** 切换装货 / 卸货模式：进行中的周期作废，下一 tick 按新模式重新开始。 */
    public void setMode(LoadingPlatformMode mode) {
        if (this.mode == mode) {
            return;
        }
        this.mode = mode;
        resetCycle();
        setChanged();
    }

    public void toggleMode() {
        setMode(mode.opposite());
    }

    public void adjustWaitSeconds(int delta) {
        setWaitSeconds(waitSeconds + delta);
    }

    /** 等待时长的剩余 tick。 */
    public int remainingTicks() {
        return Math.max(0, waitTicks);
    }

    /** 是否正在装卸（含等待）。 */
    public boolean isActive() {
        return cycleStarted && !cycleDone;
    }

    /** 本周期搬了多少个保险库格。 */
    public int movedCount() {
        return movedCount;
    }

    @Nullable
    public GlobalPos controllerPos() {
        return controllerPos;
    }

    /** 平台是否已经绑定控制器（界面显示「被绑定 / 未被绑定」）。 */
    public boolean bound() {
        return controllerPos != null || syncedBound;
    }

    @Nullable
    public GlobalPos cycleDockPos() {
        return cycleDockPos;
    }

    /** 缓存是否为空（卸货模式启动前必须为空）。 */
    public boolean cacheEmpty() {
        if (isClientMirror()) {
            // 客户端拿不到缓存内容，用同步下来的布尔值（容器内容不会为了护目镜整包同步）。
            return syncedCacheEmpty;
        }
        for (int i = 0; i < cache.getSlots(); i++) {
            if (!cache.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 卸货模式就绪判定：缓存非空时平台会一直等玩家/管道把它清空，界面据此给出提示。
     */
    public boolean waitingForEmptyCache() {
        return mode == LoadingPlatformMode.UNLOAD && !cycleStarted && !cacheEmpty();
    }

    /** 缓存里所有物品的总数（界面/日志用）。 */
    public int cachedItemCount() {
        if (isClientMirror()) {
            return syncedCachedCount;
        }
        int total = 0;
        for (int i = 0; i < cache.getSlots(); i++) {
            ItemStack stack = cache.getStackInSlot(i);
            if (!stack.isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 客户端那份方块实体（只吃同步标签，缓存内容不同步）。 */
    private boolean isClientMirror() {
        return level != null && level.isClientSide();
    }

    /**
     * 工程师护目镜信息：模式 / 控制器绑定 / 行程进度 / 缓存占用。
     *
     * <p>装卸平台最常见的问题是「没绑控制器所以永远不动」和「缓存没清空所以一直在等」，
     * 这两条直接报出来，玩家不用为了确认状态反复开界面。</p>
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.rocket_loading_platform");
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.platform.mode",
                net.minecraft.network.chat.Component.translatable(mode.translationKey()));
        if (!bound()) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.platform.no_controller");
        } else if (isActive()) {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.platform.active",
                    movedCount);
        } else if (waitingForEmptyCache()) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.platform.cache_full");
        }
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.platform.cache",
                cachedItemCount(), cache.getSlots());
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.platform.wait", waitSeconds);
        return true;
    }

    /** 取消进行中的周期（火箭起飞 / 链路断开 / 切模式时）。 */
    public void resetCycle() {
        cycleStarted = false;
        cycleDone = false;
        waitTicks = 0;
        transferTicks = 0;
        movedCount = 0;
        noProgressTicks = 0;
        cacheRevision = 0;
        lastCacheRevision = -1;
        cycleDockPos = null;
        cycleRocketId = null;
        setChanged();
    }

    /**
     * 「装卸完成」结果：只有<b>真正服务过</b> {@code dockPos} 这一端、并且已经搬完才返回 true。
     *
     * <p>控制器状态机每 tick 用它判断是否放行后续流程（停靠倒计时 / 预检 / 发射）。</p>
     */
    public boolean isLoadedAt(BlockPos dockPos) {
        return cycleDone
                && cycleDockPos != null
                && cycleDockPos.pos().equals(dockPos);
    }

    // ------------------------------------------------------------------ 绑定

    /**
     * 服务端每 tick 检查相邻方块：控制器在就自动绑定（只绑一个），不在就解除。
     *
     * @return 本平台服务的控制器位置，没有则 null
     */
    @Nullable
    private GlobalPos refreshControllerBinding(ServerLevel serverLevel) {
        RocketLoadingPlatformRegistry registry = RocketLoadingPlatformRegistry.get(serverLevel.getServer());
        GlobalPos here = GlobalPos.of(level.dimension(), worldPosition);

        // 1) 优先保留登记表里已经绑定的控制器（只要它仍然相邻且方块还在）：
        //    避免平台同时紧贴两台控制器时，因为遍历方向先撞上另一台被占用的控制器而永久返回 null（死锁）。
        GlobalPos registered = registry.controllerOf(here);
        if (registered != null && isAdjacentControllerLoaded(registered)) {
            if (!registered.equals(controllerPos)) {
                controllerPos = registered;
                resetCycle();
                setChanged();
            }
            return registered;
        }
        if (registered != null && (!registered.dimension().equals(level.dimension()) || level.isLoaded(registered.pos()))) {
            // 登记表里指向的控制器已经不在相邻位置（已加载可确认），先解除旧记录再尝试重新认领。
            registry.unbind(here, registered);
        }

        // 2) 扫描全部 6 个方向，尝试认领任意一台尚未绑定平台的相邻控制器（不在第一个控制器就 break）。
        GlobalPos claimed = null;
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(direction);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            if (!level.getBlockState(neighbor).is(ModBlocks.SHUTTLE_CONTROLLER.get())) {
                continue;
            }
            GlobalPos candidate = GlobalPos.of(level.dimension(), neighbor);
            if (registry.claim(here, candidate)) {
                claimed = candidate;
                break;
            }
        }

        // 没有任何可绑定的相邻控制器 → 解除绑定，控制器改走原始逻辑。
        if (claimed == null) {
            if (controllerPos != null) {
                registry.unbind(here, controllerPos);
                controllerPos = null;
                resetCycle();
                setChanged();
            }
            return null;
        }

        if (!claimed.equals(controllerPos)) {
            controllerPos = claimed;
            resetCycle();
            setChanged();
        }
        return claimed;
    }

    private boolean isAdjacentControllerLoaded(GlobalPos target) {
        if (!target.dimension().equals(level.dimension())) {
            return false;
        }
        BlockPos pos = target.pos();
        if (pos.distManhattan(worldPosition) != 1 || !level.isLoaded(pos)) {
            return false;
        }
        return level.getBlockState(pos).is(ModBlocks.SHUTTLE_CONTROLLER.get());
    }

    // ------------------------------------------------------------------ tick

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        tickCounter++;
        applyConfiguredWaitSeconds();

        GlobalPos controller = refreshControllerBinding(serverLevel);
        if (controller == null) {
            // 没有相邻控制器：不做装卸（装卸只服务自动航线流程），缓存照常对外供料。
            if (cycleStarted) {
                resetCycle();
            }
            syncMenuData(serverLevel);
            return;
        }

        try {
            tickCycle(serverLevel);
        } catch (RuntimeException exception) {
            // 装卸失败不能拖垮服务器 tick：记录一次并中止本周期，下一周期会重试。
            IndustryModule.LOGGER.error("[industry] 火箭装卸平台 {} 装卸周期异常", worldPosition, exception);
            resetCycle();
        }

        syncMenuData(serverLevel);
    }

    private void tickCycle(ServerLevel serverLevel) {
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(serverLevel.getServer());
        ShuttleRouteData route = routeOf(data, serverLevel);
        BlockPos dockPos = currentDockPos(route);
        RocketContraptionEntity rocket = findDockedRocket(serverLevel, dockPos,
                route == null ? null : route.rocketIdentity());

        // 1) 本周期是否还能继续：控制器阶段、火箭、加注接口都必须对得上。
        if (cycleStarted && !canContinueCycle(route, dockPos, rocket)) {
            resetCycle();
        }

        // 2) 尚未开始：满足全部前置条件才启动（含「卸货前缓存必须为空」）。
        if (!cycleStarted) {
            if (rocket == null || dockPos == null || !platformMayLoad(route, dockPos)) {
                return;
            }
            if (mode == LoadingPlatformMode.UNLOAD && !cacheEmpty()) {
                return; // 缓存没清空，卸出来的东西没地方放
            }
            cycleStarted = true;
            cycleDone = false;
            waitTicks = waitSeconds * 20;
            transferTicks = 0;
            movedCount = 0;
            noProgressTicks = 0;
            cacheRevision = 0;
            lastCacheRevision = 0;
            cycleDockPos = GlobalPos.of(level.dimension(), dockPos);
            cycleRocketId = rocket.getUUID();
            setChanged();
            IndustryModule.LOGGER.info("[industry] 火箭装卸平台 {} 开始{}（等待 {} 秒，火箭 {}）",
                    worldPosition, mode == LoadingPlatformMode.UNLOAD ? "卸货" : "装货", waitSeconds, cycleRocketId);
            return;
        }

        if (cycleDone) {
            return;
        }

        // 3) 等待时长。
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }

        // 4) 搬运：每 tick 每个保险库搬一格。
        //
        // 收尾条件从「固定 60 tick 窗口」改为「无进展空闲超时 + 安全上限」：
        // 固定窗口太短时，大保险库还没搬完就被硬切走（物品留在火箭里，看着像吞物）。
        //   - 真的搬动了物品（moved > 0）→ 重置空闲计时；
        //   - 缓存内容被外部管道/漏斗改动过（cacheRevision 变化）→ 也算进展：
        //     卸货模式下缓存满了就搬不动，只有外面把它抽走才能继续；
        //   - 连续 loadingInactivityTicks 毫无变化 → 收尾（管道堵死 / 保险库空了）；
        //   - 另加 loadingMaxCycleTicks 安全上限，避免任何情况下永久滞留在装卸阶段。
        int moved = RocketLoadingService.transfer(rocket, cache, mode);
        movedCount += moved;
        transferTicks++;
        boolean cacheChanged = cacheRevision != lastCacheRevision;
        lastCacheRevision = cacheRevision;
        if (moved > 0 || cacheChanged) {
            noProgressTicks = 0;
        } else {
            noProgressTicks++;
        }
        int inactivityLimit = IndustryConfig.loadingPlatformInactivityTicks();
        int cycleLimit = IndustryConfig.loadingPlatformMaxCycleTicks();
        if (noProgressTicks >= inactivityLimit || transferTicks >= cycleLimit) {
            cycleDone = true;
            noProgressTicks = 0;
            setChanged();
            IndustryModule.LOGGER.info("[industry] 火箭装卸平台 {} 完成{}：搬动 {} 格物品（火箭 {}，保险库 {} 个，耗时 {} tick）",
                    worldPosition, mode == LoadingPlatformMode.UNLOAD ? "卸货" : "装货",
                    movedCount, cycleRocketId, RocketLoadingService.vaultCount(rocket), transferTicks);
        }
    }

    private boolean canContinueCycle(@Nullable ShuttleRouteData route, @Nullable BlockPos dockPos,
                                     @Nullable RocketContraptionEntity rocket) {
        if (route == null || dockPos == null || rocket == null) {
            return false;
        }
        if (cycleDockPos == null || !cycleDockPos.pos().equals(dockPos)) {
            return false;
        }
        if (cycleRocketId != null && !cycleRocketId.equals(rocket.getUUID())) {
            return false;
        }
        return platformMayLoad(route, dockPos);
    }

    /**
     * 装卸平台允许在哪些航线状态下工作。
     *
     * <p><b>只排除"不该装卸"的状态</b>（飞行中、已关闭），地面上的任何阶段都允许 ——
     * 包括 {@link ShuttleState#PREFLIGHT_CHECK}。</p>
     *
     * <p>为什么不能只允许「加注中 / 等待起飞」：控制器可能在平台绑定<b>之前</b>就已经走到
     * 发射前检查（例如先把平台拆了重放、或后放平台），此时若平台拒绝启动，
     * 状态机「等装卸完成」就永远等不到 → 整条航线锁死在「发射前检查」。这是实测到的问题。</p>
     */
    public static boolean isLoadablePhase(ShuttleState state) {
        return !state.inFlightLike() && state != ShuttleState.DISABLED;
    }

    /**
     * 平台什么时候可以装卸：始发站（A 端）+ 已启用 + 通电 + 处于可装卸的阶段。
     */
    private boolean platformMayLoad(@Nullable ShuttleRouteData route, @Nullable BlockPos dockPos) {
        if (route == null || dockPos == null) {
            return false;
        }
        if (!route.enabled() || !route.redstonePowered()) {
            return false;
        }
        if (!isLoadablePhase(route.state())) {
            return false;
        }
        if (route.currentEndpoint() != ShuttleEndpointSide.A) {
            return false;
        }
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        return home != null && home.pos().equals(dockPos);
    }

    @Nullable
    private ShuttleRouteData routeOf(ShuttleRouteSavedData data, ServerLevel serverLevel) {
        ShuttleControllerBlockEntity controller = controllerBlockEntity(serverLevel);
        return controller == null ? null : controller.route(data);
    }

    @Nullable
    private ShuttleControllerBlockEntity controllerBlockEntity(ServerLevel serverLevel) {
        if (controllerPos == null || !controllerPos.dimension().equals(level.dimension())) {
            return null;
        }
        BlockPos pos = controllerPos.pos();
        if (!level.isLoaded(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof ShuttleControllerBlockEntity controller ? controller : null;
    }

    /** 当前端点（A 端）的加注接口位置（必须在同一维度）。 */
    @Nullable
    private BlockPos currentDockPos(@Nullable ShuttleRouteData route) {
        if (route == null) {
            return null;
        }
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home == null || !home.dimension().equals(level.dimension())) {
            return null;
        }
        return home.pos();
    }

    @Nullable
    private RocketContraptionEntity findDockedRocket(ServerLevel serverLevel, @Nullable BlockPos dockPos,
                                                     @Nullable UUID expectedRocketId) {
        if (dockPos == null || !serverLevel.isLoaded(dockPos)) {
            return null;
        }
        GlobalPos dock = GlobalPos.of(level.dimension(), dockPos);
        int radius = IndustryConfig.detectionRadius();
        List<RocketContraptionEntity> candidates = NorthstarRocketAdapter.findLandedNear(serverLevel, dockPos, radius);
        for (RocketContraptionEntity candidate : candidates) {
            if (!NorthstarRocketAdapter.isWithinDockBox(candidate, dock, radius)) {
                continue;
            }
            // 航线已绑定火箭身份时只操作那一艘，绝不误装/误卸停在附近的其它火箭。
            if (expectedRocketId != null && !expectedRocketId.equals(candidate.getUUID())) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    // ------------------------------------------------------------------ 界面同步

    /** 每 5 tick 把界面需要的快照推给正在看本平台界面的玩家。 */
    private void syncMenuData(ServerLevel serverLevel) {
        if (tickCounter % STATUS_INTERVAL_TICKS != 0) {
            return;
        }
        // 护目镜读的是客户端方块实体，跟界面快照一起按同一个节拍推。
        syncClientState();
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() == serverLevel
                    && player.containerMenu instanceof RocketLoadingPlatformMenu menu
                    && menu.pos().equals(worldPosition)) {
                RocketLoadingPlatformStatusPayload.sendTo(player, status());
            }
        }
    }

    // ------------------------------------------------------------------ 客户端同步（WP-9 / 9.1.6）

    /** 护目镜要用的轻量字段：模式 / 等待时长 / 是否绑定 / 进度 / 缓存占用。 */
    private CompoundTag writeClientSnapshot() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Mode", mode.name());
        tag.putInt("WaitSeconds", waitSeconds);
        tag.putInt("Moved", movedCount);
        tag.putBoolean("CycleStarted", cycleStarted);
        tag.putBoolean("CycleDone", cycleDone);
        tag.putBoolean("Bound", controllerPos != null);
        tag.putInt("CachedCount", cachedItemCount());
        tag.putBoolean("CacheEmpty", cacheEmpty());
        return tag;
    }

    /** 快照有变化才发包（缓存被管道抽空 / 绑定变化 / 装卸进度变化都在这里体现）。 */
    private void syncClientState() {
        if (level == null || level.isClientSide()) {
            return;
        }
        CompoundTag snapshot = writeClientSnapshot();
        if (snapshot.equals(lastClientSnapshot)) {
            return;
        }
        lastClientSnapshot = snapshot.copy();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state,
                net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return writeClientSnapshot();
    }

    @Override
    public net.minecraft.network.protocol.Packet<
            net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /** 界面用状态快照（打开界面时立即推一次）。 */
    public RocketLoadingPlatformStatusPayload status() {
        boolean docked = false;
        int vaults = 0;
        if (level instanceof ServerLevel serverLevel) {
            ShuttleRouteData route = routeOf(ShuttleRouteSavedData.get(serverLevel.getServer()), serverLevel);
            RocketContraptionEntity rocket = findDockedRocket(serverLevel, currentDockPos(route),
                    route == null ? null : route.rocketIdentity());
            docked = rocket != null;
            vaults = rocket == null ? 0 : RocketLoadingService.vaultCount(rocket);
        }
        return new RocketLoadingPlatformStatusPayload(worldPosition, bound(), mode.ordinal(), waitSeconds,
                remainingTicks(), cycleDone, docked, vaults, movedCount,
                controllerPos == null ? "" : controllerPos.pos().toShortString(),
                waitingForEmptyCache(), cycleStarted, cachedItemCount());
    }

    public void sendStatus(ServerPlayer player) {
        RocketLoadingPlatformStatusPayload.sendTo(player, status());
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Cache", cache.serializeNBT(registries));
        tag.putString("Mode", mode.name());
        tag.putInt("WaitSeconds", waitSeconds);
        if (controllerPos != null) {
            tag.putString("ControllerDim", controllerPos.dimension().location().toString());
            tag.putLong("ControllerPos", controllerPos.pos().asLong());
        }
        if (cycleDockPos != null) {
            tag.putString("CycleDockDim", cycleDockPos.dimension().location().toString());
            tag.putLong("CycleDockPos", cycleDockPos.pos().asLong());
        }
        if (cycleRocketId != null) {
            tag.putUUID("CycleRocket", cycleRocketId);
        }
        tag.putInt("WaitTicks", waitTicks);
        tag.putInt("TransferTicks", transferTicks);
        tag.putInt("Moved", movedCount);
        tag.putBoolean("CycleStarted", cycleStarted);
        tag.putBoolean("CycleDone", cycleDone);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Cache")) {
            cache.deserializeNBT(registries, tag.getCompound("Cache"));
        }
        mode = LoadingPlatformMode.read(tag, "Mode", LoadingPlatformMode.UNLOAD);
        waitSeconds = Math.max(MIN_WAIT_SECONDS, Math.min(MAX_WAIT_SECONDS,
                tag.contains("WaitSeconds") ? tag.getInt("WaitSeconds") : IndustryConfig.defaultLoadingPlatformWaitSeconds()));
        // 读档来的平台：等待时长以存档为准，别再被配置默认值覆盖。
        loadedFromDisk = true;
        waitSecondsConfigured = true;
        controllerPos = readGlobalPos(tag, "ControllerDim", "ControllerPos");
        cycleDockPos = readGlobalPos(tag, "CycleDockDim", "CycleDockPos");
        cycleRocketId = tag.hasUUID("CycleRocket") ? tag.getUUID("CycleRocket") : null;
        waitTicks = tag.getInt("WaitTicks");
        transferTicks = tag.getInt("TransferTicks");
        movedCount = tag.getInt("Moved");
        cycleStarted = tag.getBoolean("CycleStarted");
        cycleDone = tag.getBoolean("CycleDone");
        // 只出现在 block-entity 更新标签里的镜像字段（见 writeClientSnapshot）。
        if (tag.contains("Bound")) {
            syncedBound = tag.getBoolean("Bound");
        }
        if (tag.contains("CachedCount")) {
            syncedCachedCount = tag.getInt("CachedCount");
        }
        if (tag.contains("CacheEmpty")) {
            syncedCacheEmpty = tag.getBoolean("CacheEmpty");
        }
    }

    @Nullable
    private static GlobalPos readGlobalPos(CompoundTag tag, String dimKey, String posKey) {
        if (!tag.contains(dimKey) || !tag.contains(posKey)) {
            return null;
        }
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString(dimKey));
        if (dim == null) {
            return null;
        }
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong(posKey)));
    }
}
