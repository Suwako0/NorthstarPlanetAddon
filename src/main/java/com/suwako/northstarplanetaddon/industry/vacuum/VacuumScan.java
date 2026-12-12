package com.suwako.northstarplanetaddon.industry.vacuum;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;

/**
 * 密闭空间检测 + 容量判定（纯函数，无副作用）。
 *
 * <p>从起点开始 6 方向 BFS。<b>气密判定</b>是这一版的重点：</p>
 * <ul>
 *   <li><b>气密块</b>（完整实心碰撞箱，见 {@link #isAirtight}）才算墙体，BFS 不会穿过它；</li>
 *   <li><b>非气密块</b>（火把、营火、栅栏、半砖、敞开的门、压力板……）挡不住空气：BFS 继续穿过它，
 *       并且它自己也作为「腔体格」写进 {@code collector}。这正是
 *       {@code VacuumPumpBlockEntity#enqueueUpdates} 能把火把/营火真正熄灭的前提 ——
 *       旧实现把所有非空气方块都当墙，火把那一格从不进真空区域，于是永远不灭。</li>
 * </ul>
 *
 * <p>其余要点：</p>
 * <ul>
 *   <li><b>先扫完再判</b>：超过容量才报超限。「超限」与「不密闭」是两种不同的失败原因，
 *       早退会把「面向开放天空的区域」误报成「空间超限」。</li>
 *   <li>扫描预算有硬上限（{@link #HARD_LIMIT_PADDING}），病态大空腔不会拖死服务器。</li>
 * </ul>
 */
public final class VacuumScan {

    /** 除 capacity 之外的硬上限保险：最多再往外扫这么多格，超过就判「敞开」。 */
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
     * @param size        统计到的可通行格数（{@code sealed} 为 false 时是「至少这么多」）
     * @param tooLarge    {@code sealed} 且格数超过 capacity
     * @param unloaded    BFS 撞到未加载区块（结果不可信，调用方应保留上一次结论）
     * @param openToWorld 扫到了世界高度边界或保险上限 —— 也就是这个空间对外敞开
     */
    public record Result(boolean sealed, int size, boolean tooLarge, boolean unloaded, boolean openToWorld,
                         int extraCapacity) {
    }

    /**
     * 「撞到某格墙时问一句」的回调：{@code apply(墙的位置, 从哪里走过来的腔体格)}，参数都是
     * {@link BlockPos#asLong()} 的编码值。
     *
     * <p>第二个参数是**必要的**：一台真空装置只有把吸气口对着本腔体时才算在抽同一个空间，
     * 朝外放的泵不应该把自己的档位容量白送进来。</p>
     */
    @FunctionalInterface
    public interface WallCapacity {
        int apply(long wallAsLong, long cavityAsLong);
    }

    private VacuumScan() {
    }

    /**
     * 从 {@code from} 开始扫描。
     *
     * @param level    目标维度（必须是服务端维度；客户端调用无意义）
     * @param from     起始格（通常是真空装置吸气口前方那一格）
     * @param capacity 允许的最大格数，超过即 {@code tooLarge}（仅在空间闭合时判定）
     */
    public static Result scan(Level level, BlockPos from, int capacity) {
        return scan0(level, from, capacity, null, null);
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
     * 允许「真空叠加」的扫描：撞到墙体时会问
     * {@code wallCapacity(wallPos, cavityPos)}「这堵墙是另一台对着本腔体工作的真空装置吗？它贡献多少容量？」。
     * 是就把它的档位容量并进本机的允许上限。
     *
     * <p>这样多台低转速装置可以合起来覆盖一个更大的房间，而且不依赖谁先登记成功
     * （旧实现靠「已登记区域」判断，双方同时首扫时会互相等待，永远报超限）。</p>
     */
    public static Result scanInto(Level level, BlockPos from, int capacity, LongSet collector,
                                  WallCapacity wallCapacity) {
        return scan0(level, from, capacity, collector, wallCapacity);
    }

    private static Result scan0(Level level, BlockPos from, int capacity, LongSet collector,
                                WallCapacity wallCapacity) {
        if (level == null || from == null) {
            return new Result(false, 0, false, false, false, 0);
        }
        int baseBudget = Math.max(Math.max(0, capacity) + HARD_LIMIT_PADDING,
                MAX_SEALED_VOLUME + HARD_LIMIT_PADDING);
        // 只装「腔体格」：气密墙体不进 visited（否则先扫到非吸气面就会漏掉叠泵容量）。
        LongSet visited = new LongOpenHashSet();
        // 已经贡献过容量的泵（按墙体位置去重）。只有在真的拿到 > 0 容量时才记入，
        // 于是「先扫到非吸气面 → 返回 0」不会挡住后面真正的吸气面。
        LongSet countedPumps = new LongOpenHashSet();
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
            if (isAirtight(level, pos, state)) {
                // 只入队可通行的格子，这里属于保险分支（起始格本身是实心方块时走这条）。
                continue;
            }

            size++;
            if (collector != null) {
                collector.add(pos.asLong());
            }
            if (size > MAX_SEALED_VOLUME) {
                // WP-9（9.1.5 第 2 条）：第 2501 格先看「它还有没有没访问过的可穿透邻格」。
                // 旧实现直接看 queue 是否为空 —— 而队列在「刚 poll 出最后一个格子」时本来就是空的，
                // 于是 1×1 超长直管（比如一口几千格深的竖井）在还有下文时就被判成 tooLarge。
                // 现在只有确认「四周再也没有可穿透的新格子」才算「空间闭合、单纯太大」。
                if (hasUnvisitedOpenNeighbour(level, pos, visited)) {
                    return new Result(false, size, false, false, true, extraCapacity);
                }
                return new Result(false, size, true, false, false, extraCapacity);
            }
            if (visited.size() > baseBudget + extraCapacity) {
                // 保险：即便 capacity 很大也不无限扩散。此时无法确定是否闭合，按「敞开」处理。
                return new Result(false, size, false, false, true, extraCapacity);
            }
            if (pos.getY() >= level.getMaxBuildHeight() || pos.getY() < level.getMinBuildHeight()) {
                // 触顶 / 触底 = 这个空间对外敞开（典型例子：没有屋顶的房间）。
                openToWorld = true;
                break;
            }

            for (Direction direction : DIRECTIONS) {
                BlockPos neighbourPos = pos.relative(direction);
                long neighbour = neighbourPos.asLong();
                if (!level.isLoaded(neighbourPos)) {
                    return new Result(false, size, false, true, false, extraCapacity);
                }
                BlockState neighbourState = level.getBlockState(neighbourPos);
                if (isAirtight(level, neighbourPos, neighbourState)) {
                    // 墙体：**不进 visited**，也不入队，只问一句「这堵墙是不是另一台对着本腔体
                    // 工作的真空装置」。
                    //
                    // WP-9（9.1.5 第 1 条）：旧实现先把每堵墙写进 visited，于是「先被扫到的
                    // 非吸气面」会把整台叠放的泵标记成已访问，之后真正的吸气面再也不会问一次，
                    // 叠泵容量就丢了。现在墙体不在 visited 里，用独立的 countedPumps 去重，
                    // 并且只在真的拿到 > 0 的容量时才记入 —— 无论 BFS 先扫到哪一面，
                    // 只要碰到吸气口就一定计入。
                    if (wallCapacity != null && !countedPumps.contains(neighbour)) {
                        int contributed = Math.max(0, wallCapacity.apply(neighbour, pos.asLong()));
                        if (contributed > 0) {
                            countedPumps.add(neighbour);
                            extraCapacity += contributed;
                        }
                    }
                    continue;
                }
                if (!visited.add(neighbour)) {
                    continue;
                }
                queue.addLast(neighbour);
            }
        }
        if (openToWorld) {
            return new Result(false, size, false, false, true, extraCapacity);
        }
        return new Result(true, size, size > (capacity + extraCapacity), false, false, extraCapacity);
    }

    /**
     * 第 {@value #MAX_SEALED_VOLUME} 格之后的分档依据：它四周还有没有「没访问过的可穿透邻格」。
     *
     * <p>有 → 空间还在继续（无法确认闭合，按「敞开 / 不可判定」报）；
     * 没有 → 四周全是墙体或已访问过的格，空间确实闭合，只是太大了（{@code tooLarge}）。</p>
     */
    private static boolean hasUnvisitedOpenNeighbour(Level level, BlockPos pos, LongSet visited) {
        for (Direction direction : DIRECTIONS) {
            BlockPos neighbourPos = pos.relative(direction);
            if (visited.contains(neighbourPos.asLong())) {
                continue;
            }
            if (!isAirtight(level, neighbourPos, level.getBlockState(neighbourPos))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 这一格能不能挡住空气。
     *
     * <p>判定口径：非空气，且碰撞箱是<b>完整实心一整格</b>。于是火把、营火、栅栏、半砖、台阶、
     * 敞开的门、压力板、告示牌、活板门这些「看着有方块、其实挡不住气」的东西全部算不气密 ——
     * 它们既不会切断 BFS，本身也算在腔体里，因此真空装置能把它们一起熄灭 / 冻结。</p>
     *
     * <p>阶梯、楼梯这类占满大半格的形状同样不算气密：用楼梯砌出来的房间本来就漏气，
     * 判成「不密闭」比判成「密封」更符合玩家预期。</p>
     */
    public static boolean isAirtight(Level level, BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        return Block.isShapeFullBlock(state.getCollisionShape(level, pos));
    }
}
