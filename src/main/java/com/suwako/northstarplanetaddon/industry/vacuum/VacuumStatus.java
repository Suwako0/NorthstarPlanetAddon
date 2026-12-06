package com.suwako.northstarplanetaddon.industry.vacuum;

import java.util.Locale;

/**
 * 真空装置的状态（对应需求 2.1 的状态显示）。
 *
 * <p>顺序即界面优先级：先报没电、再报关机、再报未密封、再报空间过大、最后才是工作中。</p>
 */
public enum VacuumStatus {

    /** 没有转速（没有动力输入）。 */
    NO_POWER,
    /** 有动力但被玩家/红石关掉了。 */
    OFF,
    /** 腔体不密封（BFS 找到了与外界连通的出口）。 */
    NOT_SEALED,
    /** 腔体体积超过当前转速允许的容量。 */
    TOO_LARGE,
    /** 正在抽真空。 */
    WORKING;

    /** 语言键：{@code northstar_planet_addon.industry.vacuum.status.<name>}（PLAN §2.7）。 */
    public String translationKey() {
        return "northstar_planet_addon.industry.vacuum.status." + name().toLowerCase(Locale.ROOT);
    }
}
