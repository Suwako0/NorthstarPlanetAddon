package com.suwako.northstarplanetaddon.industry.shuttle.data;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 航线错误。
 *
 * <p>{@link #needsPlayer()} 为 {@code true} 的错误会把状态机冻结在 {@link ShuttleState#ERROR}，
 * 只有玩家在控制器界面点「重试」才会重新走预检；其余错误是「等待类」，状态机继续低频重试，
 * 避免缓存暂时没燃料之类的正常情况把航线锁死。</p>
 */
public enum ShuttleError {

    NONE(false),
    ENDPOINT_NOT_CONFIGURED(true),
    ENDPOINTS_IDENTICAL(true),
    /** A 端（始发站）接口必须与自动航线控制器处在同一维度。 */
    HOME_ENDPOINT_WRONG_DIMENSION(true),
    /** 端点区块未加载或端点没有加注接口：等待，不强制加载区块。 */
    DOCK_NOT_FOUND(false),
    ROCKET_NOT_FOUND(false),
    ROCKET_NOT_LANDED(false),
    ROCKET_IDENTITY_MISMATCH(true),
    AUTO_LANDER_MISSING(true),
    NAVIGATION_NOT_READY(true),
    THRUSTERS_INSUFFICIENT(true),
    HEAT_SHIELDING_INSUFFICIENT(true),
    DESTINATION_INVALID(true),
    NO_VALID_FUEL(false),
    FUEL_TYPE_MISMATCH(true),
    FUEL_BUFFER_EMPTY(false),
    FUEL_TANK_FULL_BUT_INSUFFICIENT(true),
    FUEL_CAPACITY_INSUFFICIENT(true),
    /** Northstar 原生燃料需求计算拿不到星球/维度数据，绝不允许用默认值起飞。 */
    FUEL_CALCULATION_FAILED(true),
    REFUEL_TRANSFER_FAILED(false),
    /** 远端接口不提供燃料，而剩下的油不够飞回始发站 —— 只能玩家处理。 */
    FUEL_INSUFFICIENT_FOR_RETURN(true),
    LAUNCH_REJECTED(true),
    UNEXPECTED_ROCKET_STATE(true);

    private final boolean needsPlayer;

    ShuttleError(boolean needsPlayer) {
        this.needsPlayer = needsPlayer;
    }

    public boolean needsPlayer() {
        return needsPlayer;
    }

    public String translationKey() {
        return "gui.northstar_planet_addon.shuttle.error." + name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static ShuttleError byName(String name) {
        for (ShuttleError error : values()) {
            if (error.name().equalsIgnoreCase(name)) {
                return error;
            }
        }
        return null;
    }
}
