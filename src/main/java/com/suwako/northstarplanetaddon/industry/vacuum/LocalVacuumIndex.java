package com.suwako.northstarplanetaddon.industry.vacuum;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 本模块真空装置产生的局部真空区域索引（服务端权威，<b>不持久化</b>）。
 *
 * <p>一台真空装置登记一份格子集合；装置被拆/停止/不再密封时必须 {@link #withdraw}。
 * 索引只存服务端内存：维度卸载、服务器停止都要清空，重新加载后由各装置自己重扫重建
 * （见 {@link VacuumLifecycle}）。</p>
 *
 * <p>线程安全：外层按维度分表（{@link ConcurrentHashMap}），内层按装置坐标分表；格子集合本身
 * 只在主线程读写（publish/withdraw 都在服务端 tick 内），查询方可能来自渲染线程，因此存的是
 * 不可变快照而不是可变集合的引用。</p>
 */
public final class LocalVacuumIndex {

    /** 维度 → (装置坐标 → 该装置抽出的格子集合)。键用 {@link ResourceKey}，不会跨维度串味。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, LongSet>> REGIONS = new ConcurrentHashMap<>();

    /** 区域内容每变一次就 +1：传感器靠它判断「要不要立刻重新读一次红石状态」。 */
    private static final AtomicLong REVISION = new AtomicLong();

    private LocalVacuumIndex() {
    }

    /**
     * 覆盖式登记一台装置抽出的格子集合。
     *
     * @param level   所属服务端维度
     * @param pumpPos 装置坐标（用作这份集合的键；一台装置只有一份）
     * @param cells   绝对坐标打包成的 long（{@code BlockPos.asLong()}）
     */
    public static void publish(ServerLevel level, BlockPos pumpPos, LongSet cells) {
        if (level == null || pumpPos == null || cells == null) {
            return;
        }
        LongSet snapshot = new LongOpenHashSet(cells);
        REGIONS.compute(level.dimension(), (dimension, byPump) -> {
            Map<BlockPos, LongSet> map = byPump == null ? new ConcurrentHashMap<>() : byPump;
            if (snapshot.isEmpty()) {
                map.remove(pumpPos.immutable());
            } else {
                map.put(pumpPos.immutable(), snapshot);
            }
            return map.isEmpty() ? null : map;
        });
        REVISION.incrementAndGet();
    }

    /** 撤销一台装置登记的格子集合。 */
    public static void withdraw(ServerLevel level, BlockPos pumpPos) {
        if (level == null || pumpPos == null) {
            return;
        }
        REGIONS.computeIfPresent(level.dimension(), (dimension, byPump) -> {
            byPump.remove(pumpPos.immutable());
            return byPump.isEmpty() ? null : byPump;
        });
        REVISION.incrementAndGet();
    }

    /** 该位置是否落在任何一台装置登记的真空区域里。 */
    public static boolean contains(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        Map<BlockPos, LongSet> byPump = REGIONS.get(level.dimension());
        if (byPump == null || byPump.isEmpty()) {
            return false;
        }
        long key = pos.asLong();
        for (LongSet cells : byPump.values()) {
            if (cells.contains(key)) {
                return true;
            }
        }
        return false;
    }

    /** 区域内容版本号：任何 publish/withdraw 都会 +1（传感器用它做「立刻刷新」判据）。 */
    public static long revision() {
        return REVISION.get();
    }

    /** 维度卸载 / 服务器停止时清掉这个维度的全部登记。 */
    public static void clearLevel(ServerLevel level) {
        if (level == null) {
            return;
        }
        REGIONS.remove(level.dimension());
        REVISION.incrementAndGet();
    }

    /** 服务器停止时清空所有维度。 */
    public static void clearAll() {
        REGIONS.clear();
        REVISION.incrementAndGet();
    }
}
