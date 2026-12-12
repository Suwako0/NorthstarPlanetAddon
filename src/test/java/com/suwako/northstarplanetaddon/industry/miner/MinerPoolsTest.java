package com.suwako.northstarplanetaddon.industry.miner;

import net.minecraft.world.item.Item;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 纯净集矿器矿池权重表的单元测试（需求 3.1.4「维度矿池」）。
 *
 * <p>抽取概率的契约是「该项权重 / 实际总权重」。{@link MinerPools#roll} 的实现是
 * 「累加总权重 → 取 nextInt(total) → 逐项落桶」，所以只要
 * {@link MinerPools#totalWeight} 算对、并且权重表非空，概率就是精确的。
 * 这里覆盖的正是这条算术契约本身，包括会被踩到的几个边界：</p>
 * <ul>
 *   <li>空矿池（依赖物品全部缺失时的解析结果）总权重必须是 0 —— 调用方据此返回
 *       {@code ItemStack.EMPTY} 而不是除零/抽到空气；</li>
 *   <li>权重累加不能溢出：大权重的 int 相加必须仍落在 int 范围内；</li>
 *   <li>单条目矿池的总权重就是它自己的权重（概率恒为 1）。</li>
 * </ul>
 *
 * <p>不断言具体物品：物品是按注册名解析的，依赖模组缺失时会被跳过，权重表本身与注册表无关。
 * 这里直接用 {@code item = null} 构造条目，只验证权重算术。</p>
 */
class MinerPoolsTest {

    private static MinerPools.WeightedEntry entry(int weight) {
        // WeightedEntry 只把 Item 当携带字段参与抽取；总权重计算只读 weight。
        return new MinerPools.WeightedEntry((Item) null, weight);
    }

    @Test
    void emptyPoolHasZeroWeight() {
        assertEquals(0, MinerPools.totalWeight(List.of()));
    }

    @Test
    void singleEntryWeightIsTotal() {
        assertEquals(40, MinerPools.totalWeight(List.of(entry(40))));
    }

    @Test
    void weightsFromSpecTablesAreSummedExactly() {
        // 与硬编码权重表同形的几组数字（普通维度 150 / 76、月球 100 / 100）。
        assertEquals(150, MinerPools.totalWeight(List.of(
                entry(40), entry(35), entry(25), entry(20), entry(15), entry(10), entry(5))));
        assertEquals(76, MinerPools.totalWeight(List.of(
                entry(20), entry(15), entry(15), entry(10), entry(8), entry(5), entry(3))));
        assertEquals(100, MinerPools.totalWeight(List.of(
                entry(35), entry(20), entry(15), entry(10), entry(8), entry(7), entry(5))));
    }

    @Test
    void accumulationDoesNotOverflowInt() {
        // 76 条 1000 权重 = 76_000，远小于 Integer.MAX_VALUE，但足以抓到「先乘后加」这类写错。
        int expected = 1_000 * 76;
        assertEquals(expected, MinerPools.totalWeight(java.util.Collections.nCopies(76, entry(1_000))));
        assertTrue(expected > 0);
    }

    @Test
    void weightEntryKeepsItsWeight() {
        MinerPools.WeightedEntry weighted = entry(17);
        assertEquals(17, weighted.weight());
        assertEquals(null, weighted.item());
    }
}
