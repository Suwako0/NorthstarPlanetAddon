package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import org.jetbrains.annotations.Nullable;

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
 *       服务器重启后自动恢复。</li>
 * </ul>
 *
 * <p>owner 之所以必须是「航线控制器坐标」而不是端点坐标：{@link TicketController#forceChunk}
 * 的 owner 参与票据键的相等比较，释放时必须用<b>同一个</b> owner 才能找到并移除票据。
 * 控制器坐标在航线生命周期内是稳定的（{@code ShuttleRouteData#controllerPos}），
 * 而端点可以被玩家改绑。</p>
 */
public final class ShuttleChunkLoader {

    /** 票据控制器 id：{@code northstar_planet_addon:shuttle}。 */
    public static final ResourceLocation CONTROLLER_ID =
            ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, "shuttle");

    /**
     * 没有校验回调：票据的生命周期完全由状态机管理（启用时加、关闭/拆除时释放），
     * 因此不需要在载入存档时再筛一次。
     */
    private static final TicketController CONTROLLER = new TicketController(CONTROLLER_ID);

    private ShuttleChunkLoader() {
    }

    /** 由 {@code IndustryModule.init} 挂到 mod 事件总线上。 */
    public static void onRegisterTicketControllers(RegisterTicketControllersEvent event) {
        event.register(CONTROLLER);
    }

    /**
     * 强制 / 释放某个端点周围 {@code (2 × radiusChunks + 1)²} 个区块。
     *
     * @param radiusChunks 半径（区块）。{@code 0} 表示<b>只加载 1×1</b>（端点自己那一块）——
     *                     旧实现写的是 {@code radiusChunks <= 0 → return}，于是配置成 0
     *                     反而一个区块都不加载，端点永远不 tick。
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
}
