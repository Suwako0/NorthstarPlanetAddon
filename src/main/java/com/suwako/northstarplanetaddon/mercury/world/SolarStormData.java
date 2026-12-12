package com.suwako.northstarplanetaddon.mercury.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Persisted state of Mercury's solar storm.
 * <p>
 * It lives in the overworld's data storage (the one dimension that is always loaded), so the storm
 * survives a server restart and is the single source of truth for both the tick handler and the
 * command.
 */
public class SolarStormData extends SavedData {

    private static final String ACTIVE = "Active";
    private static final String END_TIME = "EndTime";
    private static final String KING_SPAWNED = "KingSpawned";

    /** {@link Long#MAX_VALUE} marks a storm that was started without an end. */
    private long endTime = Long.MAX_VALUE;

    private boolean active;

    /**
     * 本场风暴是否已经刷过灼阳鱼王（WP-4.2）。
     *
     * <p>原来这个标记是 {@code MercuryBossEvents} 里的静态字段：服务器重启后静态字段清零，
     * 但风暴还在（风暴状态是持久化的），于是「每场风暴最多一只」变成了「每次重启最多一只」。
     * 放进 SavedData 后两边的时间尺度一致。</p>
     */
    private boolean kingSpawned;

    public static SolarStormData load(CompoundTag tag, HolderLookup.Provider registries) {
        SolarStormData data = new SolarStormData();
        data.active = tag.getBoolean(ACTIVE);
        data.endTime = tag.contains(END_TIME) ? tag.getLong(END_TIME) : Long.MAX_VALUE;
        data.kingSpawned = tag.getBoolean(KING_SPAWNED);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean(ACTIVE, this.active);
        tag.putLong(END_TIME, this.endTime);
        tag.putBoolean(KING_SPAWNED, this.kingSpawned);
        return tag;
    }

    public boolean isActive() {
        return this.active;
    }

    public long endTime() {
        return this.endTime;
    }

    /** Ticks left, or {@code -1} for a storm without an end. */
    public long remaining(long gameTime) {
        if (!this.active || this.endTime == Long.MAX_VALUE) {
            return -1L;
        }
        return Math.max(0L, this.endTime - gameTime);
    }

    /**
     * Starts (or restarts) the storm.
     *
     * @param gameTime     current overworld game time
     * @param durationTicks length in ticks, or anything {@code <= 0} for a storm without an end
     */
    public void start(long gameTime, int durationTicks) {
        this.active = true;
        this.endTime = durationTicks <= 0 ? Long.MAX_VALUE : gameTime + durationTicks;
        // 新的一场风暴 = 新的刷新名额。
        this.kingSpawned = false;
        this.setDirty();
    }

    /** Stops the storm. Returns whether it had been running. */
    public boolean stop() {
        boolean wasActive = this.active;
        this.active = false;
        this.endTime = Long.MAX_VALUE;
        this.kingSpawned = false;
        this.setDirty();
        return wasActive;
    }

    /** 本场风暴是否已经刷出过灼阳鱼王。 */
    public boolean isKingSpawned() {
        return this.kingSpawned;
    }

    /** 记录「本场风暴已经刷出灼阳鱼王」。 */
    public void setKingSpawned(boolean spawned) {
        if (this.kingSpawned == spawned) {
            return;
        }
        this.kingSpawned = spawned;
        this.setDirty();
    }
}
