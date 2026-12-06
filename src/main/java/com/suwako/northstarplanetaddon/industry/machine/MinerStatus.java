package com.suwako.northstarplanetaddon.industry.machine;

import java.util.Locale;

/**
 * 纯净集矿器的运行状态（需求 3.1.4「工作规则」/ 验收 4.4）。
 *
 * <p>顺序即界面与渲染的判定顺序：无动力 → 非真空 → 地面不满足 → 无钻头 → 缓存满 → 工作中。</p>
 *
 * <p>注意「无动力」涵盖 {@code 0 <= |speed| < 16}：需求把低于 16 RPM 定义为「不工作（间隔 0）」，
 * 所以 1–15 RPM 的极慢转动与完全静止在界面上同属 {@link #NO_POWER}（转速文案仍会显示实际值）。</p>
 *
 * <p>只用于纯净集矿器；钛离心机用 {@link CentrifugeStatus}，真空装置用
 * {@code industry.vacuum.VacuumStatus}。</p>
 */
public enum MinerStatus {

    /** 转速 {@code |speed| < 16}（含完全静止、被应力压停）。 */
    NO_POWER,
    /** 所在位置不处于真空（非太空维度、不在本模块真空区域内，或未被密封）。 */
    NOT_VACUUM,
    /** 下方一格不是完整方块（没有可开采的地面）。 */
    NO_GROUND,
    /** 钻头槽为空，或钻头耐久已耗尽。 */
    NO_DRILL,
    /** 抽到的矿物无法存入 3 格缓存（三格都已放满不同矿物）：暂停，不消耗钻头耐久。 */
    OUTPUT_FULL,
    /** 正在采矿（每达到一次间隔产出 1 份矿物并消耗 1 点钻头耐久）。 */
    WORKING;

    /** 语言键：{@code northstar_planet_addon.industry.gui.pure_miner.status.<name>}。 */
    public String translationKey() {
        return "northstar_planet_addon.industry.gui.pure_miner.status." + name().toLowerCase(Locale.ROOT);
    }

    /** 钻头动画是否应该转 / 掘进（需求 4.4「工作和非工作模型动画正确」）。 */
    public boolean isWorking() {
        return this == WORKING;
    }

    public static MinerStatus byOrdinal(int ordinal) {
        MinerStatus[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NO_POWER;
    }
}
