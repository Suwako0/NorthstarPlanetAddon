package com.suwako.northstarplanetaddon.industry.miner;

import net.minecraft.world.item.Item;

/**
 * 钻头物品：最大堆叠 1，原版耐久，只用于集矿器钻头槽。
 *
 * <p>注册三件：{@code iron_drill_bit}(LOW, 500) / {@code gold_drill_bit}(HIGH, 200) /
 * {@code cosmic_alloy_drill_bit}(HIGH, 2500)。</p>
 */
public class DrillBitItem extends Item {

    private final DrillPoolTier tier;

    public DrillBitItem(DrillPoolTier tier, int maxDamage, Properties properties) {
        super(properties.stacksTo(1).durability(maxDamage));
        this.tier = tier;
    }

    public DrillPoolTier tier() {
        return tier;
    }
}
