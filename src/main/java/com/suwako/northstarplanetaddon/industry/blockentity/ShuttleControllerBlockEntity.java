package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.machine.GoggleText;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
import com.suwako.northstarplanetaddon.industry.network.ShuttleStatusPayload;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleRuntime;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleTickHandler;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 自动航线控制器方块实体。
 *
 * <p>它只做三件事：</p>
 * <ol>
 *   <li>认领并持有 {@code routeId}（航线数据本体在 {@link ShuttleRouteSavedData}）；</li>
 *   <li>把自己的状态快照推送给正在看界面的玩家；</li>
 *   <li>本身<b>不</b>驱动状态机——状态机由 {@link ShuttleTickHandler} 按“哪一端区块加载就哪一端跑”推进，
 *       这样控制器所在的区块卸载也不会中断另一端的工作。</li>
 * </ol>
 */
public class ShuttleControllerBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    @Nullable
    private UUID routeId;

    /** 红石日志节流用的时间戳（不持久化）。 */
    private long lastRedstoneLogTick = Long.MIN_VALUE;

    // ------------------------------------------------------------------ 客户端镜像（WP-9 / 9.1.6）
    //
    // 航线数据本体在 SavedData 里，只在服务端存在；客户端那份 BlockEntity 拿不到它，
    // 于是护目镜里永远是「航线丢失」/未设置端点。现在把护目镜要读的轻量摘要
    // （状态 / 错误 / 两端点 / 火箭）写进 block-entity 更新标签，客户端只读这些字段。
    private boolean goggleRoutePresent;
    private ShuttleState goggleState = ShuttleState.DISABLED;
    private ShuttleError goggleError = ShuttleError.NONE;
    private String goggleEndpointA = "";
    private String goggleEndpointB = "";
    private String goggleRocket = "";
    /** 上一次推给客户端的摘要，用来避免无变化时每 10 tick 空发包。 */
    @Nullable
    private CompoundTag lastGoggleSnapshot;

    public ShuttleControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHUTTLE_CONTROLLER.get(), pos, state);
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            ensureRoute(ShuttleRouteSavedData.get(serverLevel.getServer()));
        }
    }

    /** 控制器认领航线：按方块位置复用已有航线，没有就新建。 */
    public ShuttleRouteData ensureRoute(ShuttleRouteSavedData data) {
        GlobalPos here = GlobalPos.of(level.dimension(), worldPosition);

        ShuttleRouteData route = data.byId(routeId);
        if (route == null) {
            route = data.byController(here);
        }
        if (route == null) {
            route = data.create(here, IndustryConfig.defaultDwellTicks(), IndustryConfig.reservePercent());
            route.setState(ShuttleState.DISABLED);
        }
        route.setControllerPos(here);
        if (routeId == null || !routeId.equals(route.routeId())) {
            routeId = route.routeId();
            setChanged();
        }
        return route;
    }

    @Nullable
    public ShuttleRouteData route(ShuttleRouteSavedData data) {
        return ensureRoute(data);
    }

    @Nullable
    public UUID routeId() {
        return routeId;
    }

    /**
     * 工程师护目镜信息：状态 / 错误 / 两端点 / 火箭绑定。
     *
     * <p>控制器的最小可用信息量就是「状态 + 为什么停」：错误码是玩家最常见的困惑点
     * （例如「端点没配置」「燃料不足」，界面要右键才看得到，护目镜站着就能读）。</p>
     */
    @Override
    public boolean addToGoggleTooltip(List<net.minecraft.network.chat.Component> tooltip, boolean isPlayerSneaking) {
        GoggleText.header(tooltip, "block.northstar_planet_addon.shuttle_controller");
        // WP-9（9.1.6）：只读同步下来的字段 —— 客户端没有 ShuttleRouteSavedData。
        if (!goggleRoutePresent) {
            GoggleText.highlight(tooltip, "gui.northstar_planet_addon.shuttle.msg.route_missing");
            return true;
        }
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.controller.state",
                net.minecraft.network.chat.Component.translatable(goggleState.translationKey()));
        if (goggleError != ShuttleError.NONE) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.controller.error",
                    net.minecraft.network.chat.Component.translatable(goggleError.translationKey()));
        }
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.controller.endpoint_a",
                endpointComponent(goggleEndpointA));
        GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.controller.endpoint_b",
                endpointComponent(goggleEndpointB));
        if (goggleRocket.isEmpty()) {
            GoggleText.highlight(tooltip, "northstar_planet_addon.industry.goggles.controller.no_rocket");
        } else {
            GoggleText.line(tooltip, "northstar_planet_addon.industry.goggles.controller.rocket",
                    goggleRocket);
        }
        return true;
    }

    /** 已同步的端点文本 → 组件；空串表示「未设置」。 */
    private static net.minecraft.network.chat.Component endpointComponent(String text) {
        if (text.isEmpty()) {
            return net.minecraft.network.chat.Component.translatable(
                    "gui.northstar_planet_addon.shuttle.label.not_set");
        }
        return net.minecraft.network.chat.Component.literal(text);
    }

    /** 端点摘要：压缩维度名 + 坐标；未配置时返回空串（由护目镜换成「未设置」）。 */
    static String endpointText(@Nullable GlobalPos endpoint) {
        if (endpoint == null) {
            return "";
        }
        String dimension = endpoint.dimension().location().toString();
        if (dimension.startsWith("minecraft:")) {
            dimension = dimension.substring("minecraft:".length());
        } else if (dimension.startsWith("northstar_planet_addon:")) {
            dimension = dimension.substring("northstar_planet_addon:".length());
        }
        BlockPos pos = endpoint.pos();
        return dimension + " @ " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    // ------------------------------------------------------------------ 状态快照

    public ShuttleStatusPayload status() {
        ShuttleRouteSavedData data = level instanceof ServerLevel serverLevel
                ? ShuttleRouteSavedData.get(serverLevel.getServer())
                : null;
        ShuttleRouteData route = data == null ? null : data.byId(routeId);

        if (route == null) {
            return new ShuttleStatusPayload(worldPosition, ShuttleStatusPayload.KIND_CONTROLLER,
                    false, false, true, false,
                    ShuttleState.DISABLED,
                    ShuttleError.NONE,
                    "", BlockPos.ZERO, "", BlockPos.ZERO,
                    IndustryConfig.defaultDwellTicks(), 0L, IndustryConfig.reservePercent(),
                    0, 0, 0, "", false, false, -1, ShuttleEndpointSide.UNKNOWN.ordinal(),
                    0, 0, "", "",
                    false, ShuttleStatusPayload.NO_LOADING_PLATFORM, BlockPos.ZERO, false, false);
        }

        ShuttleRuntime runtime = ShuttleTickHandler.runtimeOf(route.routeId());

        String dimA = "";
        BlockPos posA = BlockPos.ZERO;
        GlobalPos a = route.endpoint(ShuttleEndpointSide.A);
        if (a != null) {
            dimA = a.dimension().location().toString();
            posA = a.pos();
        }
        String dimB = "";
        BlockPos posB = BlockPos.ZERO;
        GlobalPos b = route.endpoint(ShuttleEndpointSide.B);
        if (b != null) {
            dimB = b.dimension().location().toString();
            posB = b.pos();
        }

        int rocketStatus = -1;
        boolean rocketPresent = false;
        if (runtime != null) {
            rocketPresent = runtime.rocketId != null;
        }

        GlobalPos platformPos = route.loadingPlatformPos();
        int platformDirection = ShuttleStatusPayload.NO_LOADING_PLATFORM;
        if (platformPos != null && platformPos.dimension().equals(level.dimension())) {
            for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
                if (worldPosition.relative(direction).equals(platformPos.pos())) {
                    platformDirection = direction.ordinal();
                    break;
                }
            }
        }

        return new ShuttleStatusPayload(worldPosition, ShuttleStatusPayload.KIND_CONTROLLER,
                true, route.enabled(), route.redstonePowered(), route.stopAfterReturn(),
                route.state(), route.error(),
                dimA, posA, dimB, posB,
                route.dwellTicks(), route.remainingDwellTicks(), route.reservePercent(),
                runtime == null ? 0 : runtime.currentMb,
                runtime == null ? 0 : runtime.targetMb,
                runtime == null ? 0 : runtime.requiredMb,
                // Fluid 没有覆写 toString()，直接写进快照会变成 Class@hash 这种垃圾字符串；
                // 统一用注册名，和加注接口（RefuelingDockBlockEntity）里的写法保持同一个口径。
                runtime == null || runtime.fuel == null
                        ? ""
                        : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(runtime.fuel).toString(),
                rocketPresent, route.rocketIdentity() != null, rocketStatus,
                route.currentEndpoint().ordinal(),
                0, 0, "", "",
                platformPos != null, platformDirection,
                platformPos == null ? BlockPos.ZERO : platformPos.pos(),
                runtime != null && runtime.loadingRequired,
                runtime != null && runtime.loadingComplete);
    }

    /** 把快照推给所有打开了本控制器界面的玩家（每 10 tick 一次，代价可忽略）。 */
    public void sendStatusToViewers() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() == serverLevel
                    && player.containerMenu instanceof ShuttleControllerMenu menu
                    && menu.pos().equals(worldPosition)) {
                ShuttleStatusPayload.sendTo(player, status());
            }
        }
    }

    /** 方块实体每 tick 调用一次（服务端）：红石状态要实时跟上，状态快照按 10 tick 推。 */
    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(serverLevel.getServer());
        ShuttleRouteData route = ensureRoute(data);
        updateRedstoneState(route, data);
        detectLoadingPlatform(serverLevel, route, data);

        if (serverLevel.getGameTime() % 10L == 0L) {
            sendStatusToViewers();
            syncGoggleSnapshot(data);
        }
    }

    // ------------------------------------------------------------------ 客户端同步（WP-9 / 9.1.6）

    /** 护目镜摘要：状态 / 错误 / 两端点 / 火箭（纯展示，不含任何存档数据）。 */
    private CompoundTag writeGoggleSnapshot(@Nullable ShuttleRouteSavedData data) {
        CompoundTag tag = new CompoundTag();
        ShuttleRouteData route = data == null ? null : data.byId(routeId);
        tag.putBoolean("GoggleRoute", route != null);
        if (route == null) {
            return tag;
        }
        tag.putString("GoggleState", route.state().name());
        tag.putString("GoggleError", route.error().name());
        tag.putString("GoggleA", endpointText(route.endpoint(ShuttleEndpointSide.A)));
        tag.putString("GoggleB", endpointText(route.endpoint(ShuttleEndpointSide.B)));
        tag.putString("GoggleRocket", route.rocketIdentity() == null
                ? ""
                : route.rocketIdentity().toString().substring(0, 8));
        return tag;
    }

    /** 把同步标签写进客户端镜像字段（服务端与客户端共用同一份读取路径）。 */
    private void applyGoggleSnapshot(CompoundTag tag) {
        goggleRoutePresent = tag.getBoolean("GoggleRoute");
        goggleState = readState(tag.getString("GoggleState"));
        goggleError = readError(tag.getString("GoggleError"));
        goggleEndpointA = tag.getString("GoggleA");
        goggleEndpointB = tag.getString("GoggleB");
        goggleRocket = tag.getString("GoggleRocket");
    }

    /** 摘要变化时才发包；护目镜站在旁边就能看到状态翻转。 */
    private void syncGoggleSnapshot(@Nullable ShuttleRouteSavedData data) {
        if (level == null || level.isClientSide()) {
            return;
        }
        CompoundTag snapshot = writeGoggleSnapshot(data);
        if (snapshot.equals(lastGoggleSnapshot)) {
            return;
        }
        lastGoggleSnapshot = snapshot.copy();
        applyGoggleSnapshot(snapshot);
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    private static ShuttleState readState(String name) {
        for (ShuttleState value : ShuttleState.values()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return ShuttleState.DISABLED;
    }

    private static ShuttleError readError(String name) {
        for (ShuttleError value : ShuttleError.values()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return ShuttleError.NONE;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return writeGoggleSnapshot(level instanceof ServerLevel serverLevel
                ? ShuttleRouteSavedData.get(serverLevel.getServer())
                : null);
    }

    @Override
    public net.minecraft.network.protocol.Packet<
            net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * 检测相邻的火箭装卸平台并写进航线数据（需求 §1）。
     *
     * <p>一个控制器只绑一个平台：找到第一台相邻平台就绑定并停止扫描；
     * 相邻平台都被拆掉时清空绑定，状态机随即回到原始逻辑（需求 §2）。</p>
     */
    private void detectLoadingPlatform(ServerLevel serverLevel, ShuttleRouteData route, ShuttleRouteSavedData data) {
        GlobalPos here = GlobalPos.of(level.dimension(), worldPosition);

        // 已绑定：确认那台平台仍然相邻（方块还在），否则解除。
        // 注意：若控制器与平台跨区块边界、且平台所在邻区块尚未加载，必须等待而不能当成被拆除误解绑。
        GlobalPos bound = route.loadingPlatformPos();
        if (bound != null) {
            if (bound.dimension().equals(level.dimension()) && bound.pos().distManhattan(worldPosition) == 1) {
                if (!level.isLoaded(bound.pos())) {
                    return;
                }
                if (level.getBlockState(bound.pos()).is(ModBlocks.ROCKET_LOADING_PLATFORM.get())) {
                    return;
                }
            }
            // WP-9（9.2.1）：清 `loadingPlatformPos` 之前必须先释放平台那一格的强加载票据。
            // 票据的 owner 是控制器坐标；先清位置再释放就再也算不出票据键，那个区块会被永久占用
            // （跨区块装卸平台拆除后服务器一直替它加载区块）。
            NorthstarRocketAdapter.applyPlatformChunkLoading(serverLevel.getServer(), bound, here.pos(), false);
            RocketLoadingPlatformRegistry.get(serverLevel.getServer()).unbind(bound, here);
            route.setLoadingPlatformPos(null);
            data.markDirty();
        }

        // 找第一个相邻装卸平台。
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            BlockPos neighbor = worldPosition.relative(direction);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            if (level.getBlockState(neighbor).is(ModBlocks.ROCKET_LOADING_PLATFORM.get())) {
                GlobalPos platformPos = GlobalPos.of(level.dimension(), neighbor);
                RocketLoadingPlatformRegistry registry = RocketLoadingPlatformRegistry.get(serverLevel.getServer());
                // 认领：平台被别的控制器占用、或本控制器已经绑了另一台平台时都不成立（一个控制器只绑一个）。
                if (!registry.claim(platformPos, here)) {
                    continue;
                }
                route.setLoadingPlatformPos(platformPos);
                data.markDirty();
                IndustryModule.LOGGER.info("[industry] 航线 {} 绑定火箭装卸平台 {} @ {}（{} 方向）",
                        route.routeId(), platformPos.dimension().location(),
                        platformPos.pos(), direction.getName());
                return;
            }
        }
    }

    /**
     * 读取本方块的红石信号并写进航线数据。
     *
     * <p>信号写进 {@link ShuttleRouteData} 并持久化，是因为状态机可能在“另一端的区块”里跑，
     * 那时控制器方块本身并未加载，读不到红石；沿用最后一次真实观测值才是正确语义。</p>
     */
    public void updateRedstoneState(ShuttleRouteData route, ShuttleRouteSavedData data) {
        boolean powered = level != null && level.hasNeighborSignal(worldPosition);
        if (route.redstonePowered() == powered) {
            return;
        }
        route.setRedstonePowered(powered);
        data.markDirty();

        // 红石时钟会让状态反复翻转，日志做节流，避免刷屏。
        long now = level == null ? 0L : level.getGameTime();
        if (now - lastRedstoneLogTick >= 40L) {
            lastRedstoneLogTick = now;
            IndustryModule.LOGGER.info("[industry] 航线 {} 红石信号{}",
                    route.routeId(), powered ? "接通，恢复运行" : "断开，暂停后续流程");
        }
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (routeId != null) {
            tag.putUUID("RouteId", routeId);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        routeId = tag.hasUUID("RouteId") ? tag.getUUID("RouteId") : null;
        // 只出现在 block-entity 更新标签里的护目镜摘要（见 writeGoggleSnapshot）。
        if (tag.contains("GoggleRoute")) {
            applyGoggleSnapshot(tag);
        }
    }
}
