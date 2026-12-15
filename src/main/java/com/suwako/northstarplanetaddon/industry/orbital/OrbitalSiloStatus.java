package com.suwako.northstarplanetaddon.industry.orbital;

import java.util.Locale;

/**
 * 轨道发射井运行状态（按检查优先级排列，规格书 §1.3）。
 *
 * <p>优先级：动力不足 → 井壁结构不完整 → 井口非露天 → 轨道库存已满 → 待机（无载荷） → 发射中。</p>
 */
public enum OrbitalSiloStatus {

    /** 转速 {@code |speed| < 64} RPM。 */
    NO_POWER,
    /** 3×3×3 空心井壁不完整或中央 2 格井道被阻挡。 */
    INCOMPLETE_STRUCTURE,
    /** 井口未露天（{@code !level.canSeeSky(pos.above(3))}）。 */
    SKY_BLOCKED,
    /** 当前载荷的全局轨道库存已达到单弹种上限。 */
    STOCK_FULL,
    /** 条件全部满足但内部载荷槽为空。 */
    IDLE,
    /** 正在将槽内载荷发射入轨。 */
    LAUNCHING;

    public String translationKey() {
        return "northstar_planet_addon.industry.goggles.orbital_silo.status." + name().toLowerCase(Locale.ROOT);
    }

    public boolean isWarning() {
        return this == NO_POWER || this == INCOMPLETE_STRUCTURE || this == SKY_BLOCKED || this == STOCK_FULL;
    }

    public static OrbitalSiloStatus byOrdinal(int ordinal) {
        OrbitalSiloStatus[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NO_POWER;
    }
}
