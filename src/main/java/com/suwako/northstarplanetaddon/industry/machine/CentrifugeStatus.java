package com.suwako.northstarplanetaddon.industry.machine;

import java.util.Locale;

/**
 * 钛离心机的运行状态（需求 3.1.3「模型与动画」/「工作与缓存规则」）。
 *
 * <p>顺序即界面优先级：没动力 → 没配方 → 真空中断 → 输出满 → （真空配方）工作中 → 工作中。</p>
 *
 * <p>只用于钛离心机；真空装置用 {@code industry.vacuum.VacuumStatus}（语义不同：一个是
 * 「抽真空是否成立」，一个是「这一台加工机器为什么停/在不在转」）。</p>
 */
public enum CentrifugeStatus {

    /** 没有动力（转速为 0，含被应力压停 / 时间冻结）。 */
    NO_POWER,
    /** 有动力但输入槽为空或没有可用配方。 */
    IDLE,
    /** 正在加工任意环境的配方。 */
    RUNNING,
    /** 正在加工真空配方（界面与渲染显示真空指示）。 */
    RUNNING_VACUUM,
    /** 真空配方加工途中失去真空：暂停，进度保留。 */
    PAUSED_NO_VACUUM,
    /** 流体缓存或固体缓存无法完整容纳本次产物：暂停，进度保留、不消耗输入。 */
    OUTPUT_FULL;

    /** 语言键：{@code northstar_planet_addon.industry.gui.titanium_centrifuge.status.<name>}。 */
    public String translationKey() {
        return "northstar_planet_addon.industry.gui.titanium_centrifuge.status." + name().toLowerCase(Locale.ROOT);
    }

    /** 转子是否应该转（需求 3.1.3：只有工作态旋转，其余状态停转）。 */
    public boolean isRunning() {
        return this == RUNNING || this == RUNNING_VACUUM;
    }

    /** 是否为需要真空的加工态（渲染层的真空指示）。 */
    public boolean isVacuumWork() {
        return this == RUNNING_VACUUM || this == PAUSED_NO_VACUUM;
    }

    public static CentrifugeStatus byOrdinal(int ordinal) {
        CentrifugeStatus[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : IDLE;
    }
}
