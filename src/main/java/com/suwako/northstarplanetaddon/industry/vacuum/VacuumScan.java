package com.suwako.northstarplanetaddon.industry.vacuum;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;

/**
 * 密闭空间检测 + 容量判定（纯函数，无副作用）。
 *
 * <p>从起点开始 6 方向 BFS，只把 {@code isAir} 的方块算作空间。要点：</p>
 * <ul>
 *   <li><b>先扫完再判</b>：这一版不再「一超过容量就报超限」。因为「超限」和「不密闭」是两种
 *       完全不同的失败原因，早退会把「面向开放天空的区域」误报成「空间超限」——玩家看到的是
 *       「我明明围了个很小的房间，怎么超限」。现在只有真正扫到边界闭合、且格数超过容量时
 *       才叫超限；扫到世界高度边界 / 保险上限则判定为「对外敞开」。</li>
 *   <li>扫描预算有硬上限（{@link #HARD_LIMIT_PADDING}），病态大空腔不会拖死服务器。</li>
 * </ul>
 */
public final class VacuumScan {

    /** 除 capacity 之外的硬上限保险：最多再往外扫这么多格，超过就判「太大 / 敞开」。 */
    public static final int HARD_LIMIT_PADDING = 512;

    /**
     * 单台真空装置能确认的最大密闭空间（格）。超过这个体积无论转速/叠加多少都判「空间超限」，
     * 避免出现几千格的大厅被抽成真空这种明显不合理的局面，也把单次 BFS 的开销钉死。
     */
    public static final int MAX_SEALED_VOLUME = 2500;

    private static final Direction[] DIRECTIONS = Direction.values();

    /**
     * 扫描结果。
     *
     * @param sealed      空间是否闭合（BFS 自然结束，没有撞到世界边界，也没撞到保险上限）
     * @param size        统计到的空气格数（{@code sealed} 为 false 时是「至少这么多」）
     * @param tooLarge    {@code sealed} 且格数超过 capacity
     * @param unloaded    BFS 撞到未加载区块（结果不可信，调用方应保留上一次结论）
     * @param openToWorld 扫到了世界高度边界或保险上限 —— 也就是这个空间对外敞开
     */
    public record Result(boolean sealed, int size, boolean tooLarge, boolean unloaded, boolean openToWorld,
                         int extraCapacity) {
    }

    private VacuumScan() {
    }

    /**
     * 从 {@code from} 开始扫描。
     *
     * @param level    目标维度（必须是服务端维度；客户端调用无意义）
     * @param from     起始格（通常是真空装置吸气口前方那一格）
     * @param capacity 允许的最大空气格数，超过即 {@code tooLarge}（仅在空间闭合时判定）
     */
    public static Result scan(Level level, BlockPos from, int capacity) {
        return scanInto(level, from, capacity, null);
    }

    /**
     * 允许「真空叠加」的扫描：{@code sharedCell} 为真的格子（已被同一密闭空间里**别的**工作中的
     * 真空装置覆盖）不计入本机容量上限，也不写进 {@code collector}（那些格子由别的装置继续登记）。
     *
     * <p>于是多台低转速装置可以合起来覆盖一个更大的房间：每台只负责「自己新增」的那部分格数，
     * 房间整体由各装置的并集覆盖。任何一台单独面对超容量的房间仍然照旧报超限。</p>
     */
    public static Result scanInto(Level level, BlockPos from, int capacity, LongSet collector,
                                  java.util.function.ToIntFunction<BlockPos> wallCapacity) {
        return scan0(level, from, capacity, collector, wallCapacity);
    }

    /**
     * 同 {@link #scan}，但把属于空间的格子（{@code BlockPos.asLong()}）顺便收进 {@code collector}。
     *
     * @param collector 可为 null；判定失败时其中可能是残缺集合，调用方应自行忽略
     */
    public static Result scanInto(Level level, BlockPos from, int capacity, LongSet collector) {
        return scan0(level, from, capacity, collector, null);
    }

    /**
     * @param wallCapacity 撞到墙体时问一下「这堵墙是另一台工作中的真空装置吗？它贡献多少容量？」。
     *                     多台装置叠加容量的关键：扫描途中就能看见同一密闭空间里的其它装置，
     *                     不依赖任何一方先登记成功（旧实现靠「已登记区域」判断，双方同时首扫时会互相等待，
     *                     谁都登记不上，于是永远报超限）。
     */
    private static Result scan0(Level level, BlockPos from, int capacity, LongSet collector,
                                java.util.function.ToIntFunction<BlockPos> wallCapacity) {
        if (level == null || from == null) {
            return new Result(false, 0, false, false, false, 0);
        }
        int baseBudget = Math.max(Math.max(0, capacity) + HARD_LIMIT_PADDING,
                MAX_SEALED_VOLUME + HARD_LIMIT_PADDING);
        LongSet visited = new LongOpenHashSet();
        ArrayDeque<Long> queue = new ArrayDeque<>();

        long start = from.asLong();
        visited.add(start);
        queue.addLast(start);

        int size = 0;
        int extraCapacity = 0;
        boolean openToWorld = false;
        while (!queue.isEmpty()) {
            BlockPos pos = BlockPos.of(queue.pollFirst());
            if (!level.isLoaded(pos)) {
                // 撞到未加载区块：结果不可信。
                return new Result(false, size, false, true, false, extraCapacity);
            }
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) {
                // 墙体：该方向停止扩展，但墙体本身不算空间。
                // 如果这堵墙是另一台工作中的真空装置，它的档位容量并进本机的允许上限。
                if (wallCapacity != null) {
                    extraCapacity += Math.max(0, wallCapacity.applyAsInt(pos));
                }
                continue;
            }

            size++;
            if (collector != null) {
                collector.add(pos.asLong());
            }
            if (size > MAX_SEALED_VOLUME) {
                // 硬上限：房间本身大到不该被抽真空，直接按「空间超限」处理。
                return new Result(false, size, true, false, false, extraCapacity);
            }
            if (visited.size() > baseBudget + extraCapacity) {
                // 保险：即便 capacity 很大也不无限扩散。此时无法确定是否闭合，按「敞开」处理。
                return new Result(false, size, true, false, true, extraCapacity);
            }
            if (pos.getY() >= level.getMaxBuildHeight() || pos.getY() < level.getMinBuildHeight()) {
                // 触顶 / 触底 = 这个空间对外敞开（典型例子：没有屋顶的房间）。
                openToWorld = true;
                break;
            }

            for (Direction direction : DIRECTIONS) {
                long next = pos.relative(direction).asLong();
                if (visited.add(next)) {
                    queue.addLast(next);
                }
            }
        }
        if (openToWorld) {
            return new Result(false, size, false, false, true, extraCapacity);
        }
        return new Result(true, size, size > (capacity + extraCapacity), false, false, extraCapacity);
    }
}
