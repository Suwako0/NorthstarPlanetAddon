package com.suwako.northstarplanetaddon.industry.shuttle.data;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 航线状态机。转换规则集中在
 * {@link com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleStateMachine}。
 */
public enum ShuttleState {

    /** 玩家未启用（或刚建好还没启用）。 */
    DISABLED,
    /** 已启用，正在等待绑定火箭停靠到当前端点。 */
    WAITING_FOR_DOCK,
    /** 确认火箭已停靠，准备进入加注。 */
    DOCKED,
    /** 正在把接口缓存罐里的燃料转移进火箭。 */
    REFUELING,
    /** 下一程燃料已达标，等待停靠倒计时结束。 */
    WAITING_FOR_DEPARTURE,
    /** 发射前最后检查（会重新调用 Northstar 原生燃料需求计算）。 */
    PREFLIGHT_CHECK,
    /** 已向 Northstar 发出原生起飞请求（倒计时已启动），等待其状态变化。 */
    LAUNCH_REQUESTED,
    /** Northstar 已接管飞行，等待在另一端确认着陆。 */
    IN_FLIGHT,
    /** 需要玩家处理的错误；点击「重试」才继续。 */
    ERROR;

    public String translationKey() {
        return "gui.northstar_planet_addon.shuttle.state." + name().toLowerCase(Locale.ROOT);
    }

    /** 是否处于“Northstar 正在飞”的阶段。 */
    public boolean inFlightLike() {
        return this == LAUNCH_REQUESTED || this == IN_FLIGHT;
    }

    @Nullable
    public static ShuttleState byName(String name) {
        for (ShuttleState state : values()) {
            if (state.name().equalsIgnoreCase(name)) {
                return state;
            }
        }
        return null;
    }
}
