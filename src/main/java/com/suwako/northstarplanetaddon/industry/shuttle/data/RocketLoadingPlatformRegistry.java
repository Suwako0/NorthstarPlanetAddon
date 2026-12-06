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
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 火箭装卸平台 ↔ 自动航线控制器的<b>绑定表</b>（主世界 SavedData）。
 *
 * <p>绑定规则（需求 §1）：</p>
 * <ul>
 *   <li>装卸平台必须放在控制器的<b>相邻方块</b>位置；控制器检测到相邻平台就自动绑定，
 *       一个控制器<b>只能绑一个</b>平台；</li>
 *   <li>绑定关系保存在<b>主世界 SavedData</b> 而不是方块实体里：控制器与平台可能分处不同维度、
 *       区块也可能未加载，界面与状态机都要能在不加载对方区块的情况下读到“绑没绑”。</li>
 * </ul>
 *
 * <p>与 {@link RefuelingDockRegistry} 的分工：加注接口表是"全世界可选接口"的登记表，
 * 本表只记录"哪台平台属于哪个控制器"，因此只有已绑定/已登记的条目。</p>
 */
public final class RocketLoadingPlatformRegistry extends SavedData {

    public static final String DATA_NAME = "northstar_planet_addon_rocket_loading_platforms";
    private static final int DATA_VERSION = 1;

    /** 平台坐标 → 记录。 */
    private final Map<GlobalPos, LoadingPlatformRecord> platforms = new LinkedHashMap<>();

    // ------------------------------------------------------------------ 访问

    public static RocketLoadingPlatformRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RocketLoadingPlatformRegistry::new, RocketLoadingPlatformRegistry::load),
                DATA_NAME);
    }

    public static RocketLoadingPlatformRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        RocketLoadingPlatformRegistry registry = new RocketLoadingPlatformRegistry();
        ListTag list = tag.getList("Platforms", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            GlobalPos pos = readGlobalPos(entry, "Platform");
            if (pos == null) {
                continue;
            }
            LoadingPlatformRecord record = new LoadingPlatformRecord(pos);
            record.setController(readGlobalPos(entry, "Controller"));
            registry.platforms.put(pos, record);
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", DATA_VERSION);
        ListTag list = new ListTag();
        for (LoadingPlatformRecord record : platforms.values()) {
            CompoundTag entry = new CompoundTag();
            writeGlobalPos(entry, "Platform", record.platformPos());
            if (record.controllerPos() != null) {
                writeGlobalPos(entry, "Controller", record.controllerPos());
            }
            list.add(entry);
        }
        tag.put("Platforms", list);
        return tag;
    }

    // ------------------------------------------------------------------ 查询

    /** 平台是否已经登记在表里。 */
    public boolean contains(GlobalPos platformPos) {
        return platformPos != null && platforms.containsKey(platformPos);
    }

    @Nullable
    public LoadingPlatformRecord get(@Nullable GlobalPos platformPos) {
        return platformPos == null ? null : platforms.get(platformPos);
    }

    /**
     * 某个控制器绑定的平台坐标。
     *
     * <p>一个控制器最多一个平台；表里若出现多条（理论上不该发生）取排序后的第一条。</p>
     */
    @Nullable
    public GlobalPos platformOf(MinecraftServer server, @Nullable GlobalPos controllerPos) {
        return platformOf(controllerPos);
    }

    /** 某台平台绑定的控制器坐标。 */
    @Nullable
    public GlobalPos controllerOf(@Nullable GlobalPos platformPos) {
        LoadingPlatformRecord record = get(platformPos);
        return record == null ? null : record.controllerPos();
    }

    /**
     * 某台平台是否已经与控制器绑定。
     *
     * <p>只看表里的绑定关系（不要求控制器区块已加载）：平台界面就用它显示「被绑定 / 未被绑定」。</p>
     */
    public boolean isBound(@Nullable GlobalPos platformPos) {
        return controllerOf(platformPos) != null;
    }

    /** 按坐标排序后的全部记录，保证界面/日志顺序稳定。 */
    public List<LoadingPlatformRecord> sorted() {
        List<LoadingPlatformRecord> result = new ArrayList<>(platforms.values());
        result.sort(Comparator
                .comparing((LoadingPlatformRecord record) -> record.platformPos().dimension().location().toString())
                .thenComparingInt(record -> record.platformPos().pos().getX())
                .thenComparingInt(record -> record.platformPos().pos().getY())
                .thenComparingInt(record -> record.platformPos().pos().getZ()));
        return result;
    }

    public int size() {
        return platforms.size();
    }

    // ------------------------------------------------------------------ 修改

    /**
     * 登记平台（方块加载/放置时调用）。已存在则原样返回，不改动绑定。
     */
    public LoadingPlatformRecord ensure(GlobalPos platformPos) {
        LoadingPlatformRecord record = platforms.get(platformPos);
        if (record == null) {
            record = new LoadingPlatformRecord(platformPos);
            platforms.put(platformPos, record);
            setDirty();
        }
        return record;
    }

    /**
     * 把平台绑定到控制器。
     *
     * <p>控制器侧已经保证只绑一个平台；这里再保证一台平台同时只服务一个控制器。</p>
     *
     * @return false 表示该平台已被<b>另一个</b>控制器占用
     */
    public boolean bind(GlobalPos platformPos, GlobalPos controllerPos) {
        LoadingPlatformRecord record = ensure(platformPos);
        GlobalPos existing = record.controllerPos();
        if (existing != null && !existing.equals(controllerPos)) {
            return false;
        }
        if (!controllerPos.equals(existing)) {
            record.setController(controllerPos);
            setDirty();
        }
        return true;
    }

    /**
     * 「认领」：只在该控制器<b>还没有</b>绑定任何平台、且该平台未被别的控制器占用时成立。
     *
     * <p>控制器与平台是双向扫描的（控制器找相邻平台、平台找相邻控制器），两边都用这个方法，
     * 才能保证「一个控制器只绑一个平台」不会因为两台平台同时认领而决出两个赢家。</p>
     *
     * @return false 表示该平台已被别的控制器占用，或该控制器已经绑了另一台平台
     */
    public boolean claim(GlobalPos platformPos, GlobalPos controllerPos) {
        GlobalPos existingPlatform = platformOf(controllerPos);
        if (existingPlatform != null && !existingPlatform.equals(platformPos)) {
            return false;
        }
        LoadingPlatformRecord record = get(platformPos);
        if (record != null && record.controllerPos() != null
                && !record.controllerPos().equals(controllerPos)) {
            return false;
        }
        bind(platformPos, controllerPos);
        return true;
    }

    /** 控制器当前绑定的平台坐标（用当前存档里的绑定表判断）。 */
    @Nullable
    public GlobalPos platformOf(@Nullable GlobalPos controllerPos) {
        if (controllerPos == null) {
            return null;
        }
        for (LoadingPlatformRecord record : sorted()) {
            if (controllerPos.equals(record.controllerPos())) {
                return record.platformPos();
            }
        }
        return null;
    }

    /** 方块被破坏时注销；返回被删掉的记录（调用方据此让控制器改走原始逻辑）。 */
    @Nullable
    public LoadingPlatformRecord remove(GlobalPos platformPos) {
        LoadingPlatformRecord removed = platforms.remove(platformPos);
        if (removed != null) {
            setDirty();
        }
        return removed;
    }

    /** 只解除"仍指向该控制器"的绑定，避免误清别的控制器的平台。 */
    public void unbind(GlobalPos platformPos, GlobalPos expectedController) {
        LoadingPlatformRecord record = platforms.get(platformPos);
        if (record != null && expectedController.equals(record.controllerPos())) {
            record.setController(null);
            setDirty();
        }
    }

    public void markDirty() {
        setDirty();
    }

    // ------------------------------------------------------------------ 记录

    /** 一台装卸平台的登记信息。 */
    public static final class LoadingPlatformRecord {

        private final GlobalPos platformPos;
        @Nullable
        private GlobalPos controllerPos;

        private LoadingPlatformRecord(GlobalPos platformPos) {
            this.platformPos = platformPos;
        }

        public GlobalPos platformPos() {
            return platformPos;
        }

        @Nullable
        public GlobalPos controllerPos() {
            return controllerPos;
        }

        private void setController(@Nullable GlobalPos controllerPos) {
            this.controllerPos = controllerPos;
        }

        public boolean bound() {
            return controllerPos != null;
        }

        public ResourceLocation dimension() {
            return platformPos.dimension().location();
        }
    }

    // ------------------------------------------------------------------ NBT 工具

    private static void writeGlobalPos(CompoundTag tag, String prefix, GlobalPos pos) {
        tag.putString(prefix + "Dim", pos.dimension().location().toString());
        tag.putLong(prefix + "Pos", pos.pos().asLong());
    }

    @Nullable
    private static GlobalPos readGlobalPos(CompoundTag tag, String prefix) {
        if (!tag.contains(prefix + "Dim", Tag.TAG_STRING) || !tag.contains(prefix + "Pos", Tag.TAG_LONG)) {
            return null;
        }
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString(prefix + "Dim"));
        if (dim == null) {
            return null;
        }
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong(prefix + "Pos")));
    }

    @Override
    public String toString() {
        return "RocketLoadingPlatformRegistry[" + platforms.size() + " platforms]";
    }
}
