package com.suwako.northstarplanetaddon.industry.shuttle.data;

import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 火箭装卸平台的工作模式。
 *
 * <p>卸货 = 把火箭动态结构里所有「物品保险库」里的东西搬进平台缓存；
 * 装货 = 反过来，把平台缓存里的东西填进火箭的物品保险库。</p>
 */
public enum LoadingPlatformMode {

    /** 卸货：火箭 → 平台缓存。 */
    UNLOAD,
    /** 装货：平台缓存 → 火箭。 */
    LOAD;

    public String translationKey() {
        return "gui.northstar_planet_addon.loading_platform.mode." + name().toLowerCase(Locale.ROOT);
    }

    public LoadingPlatformMode opposite() {
        return this == UNLOAD ? LOAD : UNLOAD;
    }

    @Nullable
    public static LoadingPlatformMode byName(String name) {
        for (LoadingPlatformMode mode : values()) {
            if (mode.name().equalsIgnoreCase(name)) {
                return mode;
            }
        }
        return null;
    }

    public static LoadingPlatformMode byOrdinal(int ordinal) {
        LoadingPlatformMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : UNLOAD;
    }

    public static LoadingPlatformMode read(CompoundTag tag, String key, LoadingPlatformMode fallback) {
        LoadingPlatformMode mode = tag.contains(key) ? byName(tag.getString(key)) : null;
        return mode == null ? fallback : mode;
    }
}
