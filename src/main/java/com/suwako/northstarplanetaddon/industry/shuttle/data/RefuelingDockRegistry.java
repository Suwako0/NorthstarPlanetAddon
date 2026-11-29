package com.suwako.northstarplanetaddon.industry.shuttle.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 所有**已放置过**的火箭加注接口登记表（主世界 SavedData）。
 *
 * <p>为什么需要它：自动航线控制器要在 UI 里**列出全世界所有加注接口**（别名 + 维度 + 坐标），
 * 并且让玩家在控制器界面里直接完成绑定。如果接口所在区块没加载，
 * 控制器读不到它的 BlockEntity，所以别名与绑定关系不能只存在方块实体里。</p>
 *
 * <p>因此：<b>本表是别名与端点绑定的唯一权威</b>。加注接口方块实体只负责登记/注销与读写缓存罐；
 * 它在区块加载时向本表登记自己，被破坏时注销（连同它服务的航线端点一起清理）。</p>
 */
public final class RefuelingDockRegistry extends SavedData {

    public static final String DATA_NAME = "northstar_planet_addon_refueling_docks";
    private static final int DATA_VERSION = 1;

    private final Map<GlobalPos, DockRecord> docks = new LinkedHashMap<>();

    // ------------------------------------------------------------------ 访问

    public static RefuelingDockRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RefuelingDockRegistry::new, RefuelingDockRegistry::load),
                DATA_NAME);
    }

    public static RefuelingDockRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        RefuelingDockRegistry registry = new RefuelingDockRegistry();
        ListTag list = tag.getList("Docks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation dim = ResourceLocation.tryParse(entry.getString("Dim"));
            if (dim == null || !entry.contains("Pos", Tag.TAG_LONG)) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(entry.getLong("Pos")));
            DockRecord record = new DockRecord(pos);
            record.setAlias(entry.getString("Alias"));
            if (entry.hasUUID("Route")) {
                record.setRouteId(entry.getUUID("Route"));
                ShuttleEndpointSide side = ShuttleEndpointSide.byName(entry.getString("Side"));
                record.setSide(side == null ? ShuttleEndpointSide.UNKNOWN : side);
            }
            registry.docks.put(pos, record);
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", DATA_VERSION);

        ListTag list = new ListTag();
        for (DockRecord record : docks.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Dim", record.pos().dimension().location().toString());
            entry.putLong("Pos", record.pos().pos().asLong());
            if (!record.alias().isEmpty()) {
                entry.putString("Alias", record.alias());
            }
            if (record.routeId() != null) {
                entry.putUUID("Route", record.routeId());
                entry.putString("Side", record.side().name());
            }
            list.add(entry);
        }
        tag.put("Docks", list);
        return tag;
    }

    // ------------------------------------------------------------------ 查询

    @Nullable
    public DockRecord get(@Nullable GlobalPos pos) {
        return pos == null ? null : docks.get(pos);
    }

    /** 按维度名 + 坐标排序，保证 UI 列表顺序稳定。 */
    public List<DockRecord> sorted() {
        List<DockRecord> result = new ArrayList<>(docks.values());
        result.sort(Comparator
                .comparing((DockRecord record) -> record.pos().dimension().location().toString())
                .thenComparingInt(record -> record.pos().pos().getX())
                .thenComparingInt(record -> record.pos().pos().getY())
                .thenComparingInt(record -> record.pos().pos().getZ()));
        return result;
    }

    public int size() {
        return docks.size();
    }

    // ------------------------------------------------------------------ 修改

    public DockRecord ensure(GlobalPos pos) {
        DockRecord record = docks.get(pos);
        if (record == null) {
            record = new DockRecord(pos);
            docks.put(pos, record);
            setDirty();
        }
        return record;
    }

    /** 方块被破坏时注销；返回被删掉的记录（调用方据此清理航线端点）。 */
    @Nullable
    public DockRecord remove(GlobalPos pos) {
        DockRecord removed = docks.remove(pos);
        if (removed != null) {
            setDirty();
        }
        return removed;
    }

    public void setAlias(GlobalPos pos, @Nullable String alias) {
        DockRecord record = ensure(pos);
        String trimmed = alias == null ? "" : alias.trim();
        if (trimmed.length() > DockRecord.MAX_ALIAS_LENGTH) {
            trimmed = trimmed.substring(0, DockRecord.MAX_ALIAS_LENGTH);
        }
        record.setAlias(trimmed);
        setDirty();
    }

    /**
     * 把接口绑定到某条航线的某一端。
     *
     * @return false 表示该接口已经被另一条航线占用
     */
    public boolean bind(GlobalPos pos, UUID routeId, ShuttleEndpointSide side) {
        DockRecord record = ensure(pos);
        if (record.routeId() != null && !record.routeId().equals(routeId)) {
            return false;
        }
        record.setRouteId(routeId);
        record.setSide(side);
        setDirty();
        return true;
    }

    /** 只有当前持有者确实是 {@code expectedRouteId} 时才解除（避免误清别人的绑定）。 */
    public void clearBinding(@Nullable GlobalPos pos, UUID expectedRouteId) {
        DockRecord record = get(pos);
        if (record != null && expectedRouteId.equals(record.routeId())) {
            record.setRouteId(null);
            record.setSide(ShuttleEndpointSide.UNKNOWN);
            setDirty();
        }
    }

    public void clearBindingsOfRoute(UUID routeId) {
        boolean changed = false;
        for (DockRecord record : docks.values()) {
            if (routeId.equals(record.routeId())) {
                record.setRouteId(null);
                record.setSide(ShuttleEndpointSide.UNKNOWN);
                changed = true;
            }
        }
        if (changed) {
            setDirty();
        }
    }

    public void markDirty() {
        setDirty();
    }

    // ------------------------------------------------------------------ 记录

    /** 一个接口的登记信息。 */
    public static final class DockRecord {

        public static final int MAX_ALIAS_LENGTH = 32;

        private final GlobalPos pos;
        private String alias = "";
        @Nullable
        private UUID routeId;
        private ShuttleEndpointSide side = ShuttleEndpointSide.UNKNOWN;

        private DockRecord(GlobalPos pos) {
            this.pos = pos;
        }

        public GlobalPos pos() {
            return pos;
        }

        public String alias() {
            return alias;
        }

        private void setAlias(String alias) {
            this.alias = alias == null ? "" : alias;
        }

        @Nullable
        public UUID routeId() {
            return routeId;
        }

        private void setRouteId(@Nullable UUID routeId) {
            this.routeId = routeId;
        }

        public ShuttleEndpointSide side() {
            return side;
        }

        private void setSide(ShuttleEndpointSide side) {
            this.side = side;
        }

        /** 别名是否为空（空时界面显示“未命名”+坐标）。 */
        public boolean unnamed() {
            return alias.isEmpty();
        }

        public ResourceLocation dimension() {
            return pos.dimension().location();
        }

        @Nullable
        public static GlobalPos of(Level level, BlockPos pos) {
            return GlobalPos.of(level.dimension(), pos);
        }
    }

    /** 便于日志/诊断。 */
    @Override
    public String toString() {
        return "RefuelingDockRegistry[" + docks.size() + " docks]";
    }
}
