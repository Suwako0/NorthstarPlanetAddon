package com.suwako.northstarplanetaddon.industry.shuttle.recovery;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 自动航线火箭的**保险柜**：每条航线保存最近一次自动起飞前的整艘火箭快照。
 *
 * <p>火箭造价很高，任何“实体在区块卸载/存档往返里消失”的意外都不能接受。
 * 这里在每次自动发射前把火箭实体的完整 NBT（含 contraption 的全部方块、储罐、保险库内容）
 * 存一份到主世界存档数据里，配合 {@link RocketRecovery} 提供恢复能力。</p>
 *
 * <p>每条航线只保留<b>最后一份</b>快照（覆盖写），避免存档无限膨胀。</p>
 */
public final class ShuttleRocketBackup extends SavedData {

    public static final String DATA_NAME = "northstar_planet_addon_rocket_backups";
    private static final int DATA_VERSION = 1;

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    /**
     * @param routeId     所属航线
     * @param dimension   快照时火箭所在维度
     * @param entityType  实体类型 id（正常就是 {@code northstar:rocket_contraption}）
     * @param nbt         火箭实体 {@code saveWithoutId} 的完整数据
     * @param gameTime    快照时间
     * @param blockCount  快照时 contraption 的方块数（用于提示“这确实是那艘火箭”）
     */
    public record Entry(UUID routeId, String dimension, String entityType, CompoundTag nbt,
                        long gameTime, int blockCount) {
    }

    public static ShuttleRocketBackup get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ShuttleRocketBackup::new, ShuttleRocketBackup::load),
                DATA_NAME);
    }

    public static ShuttleRocketBackup load(CompoundTag tag, HolderLookup.Provider registries) {
        ShuttleRocketBackup data = new ShuttleRocketBackup();
        ListTag list = tag.getList("Backups", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("Route")) {
                continue;
            }
            CompoundTag nbt = entry.getCompound("Nbt");
            if (nbt.isEmpty()) {
                continue;
            }
            data.entries.put(entry.getUUID("Route"), new Entry(
                    entry.getUUID("Route"),
                    entry.getString("Dim"),
                    entry.getString("Type"),
                    nbt,
                    entry.getLong("Time"),
                    entry.getInt("Blocks")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", DATA_VERSION);
        ListTag list = new ListTag();
        for (Entry entry : entries.values()) {
            CompoundTag out = new CompoundTag();
            out.putUUID("Route", entry.routeId());
            out.putString("Dim", entry.dimension());
            out.putString("Type", entry.entityType());
            out.put("Nbt", entry.nbt().copy());
            out.putLong("Time", entry.gameTime());
            out.putInt("Blocks", entry.blockCount());
            list.add(out);
        }
        tag.put("Backups", list);
        return tag;
    }

    public void store(UUID routeId, String dimension, String entityType, CompoundTag nbt,
                      long gameTime, int blockCount) {
        entries.put(routeId, new Entry(routeId, dimension, entityType, nbt, gameTime, blockCount));
        setDirty();
    }

    @Nullable
    public Entry get(@Nullable UUID routeId) {
        return routeId == null ? null : entries.get(routeId);
    }

    public boolean has(@Nullable UUID routeId) {
        return get(routeId) != null;
    }

    public void clear(UUID routeId) {
        if (entries.remove(routeId) != null) {
            setDirty();
        }
    }

    public int size() {
        return entries.size();
    }

    /** 便于诊断日志。 */
    @Override
    public String toString() {
        return "ShuttleRocketBackup[" + entries.size() + " entries]";
    }
}
