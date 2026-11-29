package com.suwako.northstarplanetaddon.industry.shuttle.data;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** 航线端点。一条航线永远只有 A 与 B 两端。 */
public enum ShuttleEndpointSide {

    A,
    B,
    UNKNOWN;

    public ShuttleEndpointSide opposite() {
        return switch (this) {
            case A -> B;
            case B -> A;
            case UNKNOWN -> UNKNOWN;
        };
    }

    public String translationKey() {
        return "gui.northstar_planet_addon.shuttle.side." + name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static ShuttleEndpointSide byName(String name) {
        for (ShuttleEndpointSide side : values()) {
            if (side.name().equalsIgnoreCase(name)) {
                return side;
            }
        }
        return null;
    }
}
