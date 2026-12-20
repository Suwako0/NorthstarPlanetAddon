package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * 自动航线用的区块强加载票据（NeoForge {@link TicketController}）。
 *
 * <p><b>为什么不再用 {@code level.setChunkForced(...)}</b>：那个 API 只有一个全局的
 * {@code "forced"} 命名空间，多条航线（以及玩家手动 {@code /forceload}）共用同一份票据。
 * 结果是一条航线释放自己的端点时，会把<b>另一条航线</b>或玩家正在用的同名区块一起放掉 ——
 * 多航线并存时就会出现“火箭飞到一半区块被卸载、实体丢失”的随机故障。</p>
 *
 * <p>这里改用 NeoForge 的票据控制器：</p>
 * <ul>
 *   <li>按控制器 id {@code northstar_planet_addon:shuttle} 单独命名空间；</li>
 *   <li><b>owner</b> 取航线控制器方块的坐标 —— 于是每条航线维护自己的强加载集合，
 *       互不影响，释放时也只释放自己的那一份；</li>
 *   <li>票据随存档持久化（{@code ForcedChunksSavedData#getBlockForcedChunks}），
 *       服务器重启后自动恢复，并在世界加载时通过回调清理历史残留的孤立票据。</li>
 * </ul>
 *
 * <p>同时提供 {@link #ensurePortalDestinationReady(ServerLevel, BlockPos, boolean)}：
 * Northstar 在 {@code RocketContraptionEntity#tickContraption} 跨维度传送时传入
 * {@code DimensionTransition.DO_NOTHING}（不挂原版传送门区块票据），无人火箭如果落进一个
 * 尚未晋升到 {@code ENTITY_TICKING} 的区块，就会被塞进 {@code Visibility.HIDDEN} 的段里，
 * 既不 tick 降落也不被 {@code getEntity(uuid)} 查到，表现为“两头都找不见火箭”。
 * 挂上原版 {@link TicketType#PORTAL} 票据并同步推进目标维度的区块状态即可彻底规避。</p>
 */
public final class ShuttleChunkLoader {

    /** 票据控制器 id：{@code northstar_planet_addon:shuttle}。 */
    public static final ResourceLocation CONTROLLER_ID =
            ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, "shuttle");

    /**
     * 世界加载时校验残留票据：如果某条历史航线已被删除（或早期版本因改绑/拆接口泄漏了票据），
     * 这里在恢复持久化区块时自动回收。
     */
    private static final TicketController CONTROLLER = new TicketController(CONTROLLER_ID, ShuttleChunkLoader::validateTickets);

    private ShuttleChunkLoader() {
    }

    /** 由 {@code IndustryModule.init} 挂到 mod 事件总线上。 */
    public static void onRegisterTicketControllers(RegisterTicketControllersEvent event) {
        event.register(CONTROLLER);
    }

    private static void validateTickets(ServerLevel level, TicketHelper helper) {
        MinecraftServer server = level.getServer();
        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        Set<BlockPos> activeOwners = new HashSet<>();
        for (ShuttleRouteData route : data.routes()) {
            GlobalPos controller = route.controllerPos();
            if (controller != null && (route.enabled() || route.state().inFlightLike())) {
                activeOwners.add(controller.pos());
            }
        }
        int removed = 0;
        for (BlockPos owner : helper.getBlockTickets().keySet()) {
            if (!activeOwners.contains(owner)) {
                helper.removeAllTickets(owner);
                removed++;
            }
        }
        if (removed > 0) {
            IndustryModule.LOGGER.info("[industry] 维度 {} 载入时回收了 {} 组不再活跃的自动航线强加载票据",
                    level.dimension().location(), removed);
        }
    }

    /**
     * 强制 / 释放某个端点周围 {@code (2 × radiusChunks + 1)²} 个区块。
     *
     * @param radiusChunks 半径（区块）。{@code 0} 表示<b>只加载 1×1</b>（端点自己那一块）
     * @param ownerPos     票据 owner（航线控制器坐标）
     * @return 实际改变状态的区块数（用于日志/诊断）
     */
    public static int setEndpointForced(MinecraftServer server, @Nullable GlobalPos endpoint,
                                        int radiusChunks, BlockPos ownerPos, boolean forced) {
        if (endpoint == null || radiusChunks < 0) {
            return 0;
        }
        ServerLevel level = server.getLevel(endpoint.dimension());
        if (level == null) {
            return 0;
        }
        int centerX = endpoint.pos().getX() >> 4;
        int centerZ = endpoint.pos().getZ() >> 4;
        int changed = 0;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                if (CONTROLLER.forceChunk(level, ownerPos, centerX + dx, centerZ + dz, forced, true)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    /**
     * 强制 / 释放单个区块（装卸平台、控制器本身用）。
     *
     * @param ownerPos 票据 owner（航线控制器坐标）
     * @return {@code true} 表示票据状态确实发生了变化
     */
    public static boolean setChunkForced(MinecraftServer server, @Nullable GlobalPos pos,
                                         BlockPos ownerPos, boolean forced) {
        if (pos == null) {
            return false;
        }
        ServerLevel level = server.getLevel(pos.dimension());
        if (level == null) {
            return false;
        }
        return CONTROLLER.forceChunk(level, ownerPos,
                pos.pos().getX() >> 4, pos.pos().getZ() >> 4, forced, true);
    }

    /**
     * 用原版 {@link TicketType#PORTAL} 票据（300 tick 自动过期，不会永久泄漏）临时保住某个坐标周围 5×5 区块为
     * {@code ENTITY_TICKING}，并重置该维度的空置计时器。
     *
     * <p>专门用于两处关键时机：</p>
     * <ul>
     *   <li>火箭跨维度传送前（{@code EntityTravelToDimensionEvent}）：补偿 Northstar 的
     *       {@code DimensionTransition.DO_NOTHING}，保证 {@code addDuringTeleport} 时目标区块已经处于
     *       {@code Visibility.TICKING}；</li>
     *   <li>火箭起飞/飞行期间：就算火箭停在检测半径边缘（跨出接口所在区块），也能保证火箭自身所在区块持续 tick。</li>
     * </ul>
     *
     * @param flushDistanceUpdates 是否立刻推进目标维度的区块距离表（仅在目标维度 != 当前正在 tick 的维度时传 true）
     */
    public static void ensurePortalDestinationReady(@Nullable ServerLevel level, @Nullable BlockPos pos,
                                                    boolean flushDistanceUpdates) {
        if (level == null || pos == null) {
            return;
        }
        ChunkPos chunkPos = new ChunkPos(pos);
        // 与原版 Entity#placePortalTicket 完全一致：radius=3（5×5 区块，中心及周围为 ENTITY_TICKING），300 tick 后自动过期。
        level.getChunkSource().addRegionTicket(TicketType.PORTAL, chunkPos, 3, pos);
        level.resetEmptyTime();
        // 同步确保中心区块已加载到 FULL，并在需要时刷新 DistanceManager 以晋升至 ENTITY_TICKING。
        level.getChunk(chunkPos.x, chunkPos.z);
        if (flushDistanceUpdates && !level.isPositionEntityTicking(pos)) {
            level.getChunkSource().tick(() -> false, false);
        }
    }
}
