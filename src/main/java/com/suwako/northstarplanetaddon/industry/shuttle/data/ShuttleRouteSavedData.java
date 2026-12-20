package com.suwako.northstarplanetaddon.industry.shuttle.data;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 全部航线配置与持久化状态的唯一权威来源（主世界 SavedData）。
 *
 * <p>约定：</p>
 * <ul>
 *   <li>本类只存数据，不执行飞行、不写流体、不访问 {@code Level}/{@code BlockEntity}；</li>
 *   <li>所有修改由 {@code ShuttleControllerService} / 状态机在服务端线程完成；</li>
 *   <li>带 {@code dataVersion}，为将来数据迁移预留。</li>
 * </ul>
 */
public final class ShuttleRouteSavedData extends SavedData {

    public static final String DATA_NAME = "northstar_planet_addon_shuttle_routes";

    private final Map<UUID, ShuttleRouteData> routes = new LinkedHashMap<>();
    private int dataVersion = ShuttleRouteData.DATA_VERSION;

    public static ShuttleRouteSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ShuttleRouteSavedData::new, ShuttleRouteSavedData::load),
                DATA_NAME);
    }

    public static ShuttleRouteSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ShuttleRouteSavedData data = new ShuttleRouteSavedData();
        data.dataVersion = tag.contains("DataVersion", Tag.TAG_INT)
                ? tag.getInt("DataVersion")
                : ShuttleRouteData.DATA_VERSION;

        ListTag list = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            try {
                ShuttleRouteData route = ShuttleRouteData.load(entry);
                data.routes.put(route.routeId(), route);
            } catch (RuntimeException exception) {
                IndustryModule.LOGGER.error("[industry] 丢弃一条损坏的自动往返航线数据：{}", exception.getMessage());
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", dataVersion);

        ListTag list = new ListTag();
        for (ShuttleRouteData route : routes.values()) {
            list.add(route.save());
        }
        tag.put("Routes", list);
        return tag;
    }

    // ------------------------------------------------------------------ 查询

    public Collection<ShuttleRouteData> routes() {
        return routes.values();
    }

    @Nullable
    public ShuttleRouteData byId(@Nullable UUID id) {
        return id == null ? null : routes.get(id);
    }

    /** 控制器认领自己的航线：同一控制器方块位置只能有一条航线。 */
    @Nullable
    public ShuttleRouteData byController(@Nullable GlobalPos controllerPos) {
        if (controllerPos == null) {
            return null;
        }
        for (ShuttleRouteData route : routes.values()) {
            if (controllerPos.equals(route.controllerPos())) {
                return route;
            }
        }
        return null;
    }

    /** 加注接口反查自己服务的航线（端点匹配）。 */
    @Nullable
    public ShuttleRouteData byEndpoint(@Nullable GlobalPos endpoint) {
        if (endpoint == null) {
            return null;
        }
        for (ShuttleRouteData route : routes.values()) {
            if (endpoint.equals(route.endpointA()) || endpoint.equals(route.endpointB())) {
                return route;
            }
        }
        return null;
    }

    /** 检查某艘火箭是否已经被「其它」航线绑定（一艘火箭同时只能服务一条航线）。 */
    @Nullable
    public ShuttleRouteData ownerOfRocket(@Nullable UUID rocketId, @Nullable UUID excludeRouteId) {
        if (rocketId == null) {
            return null;
        }
        for (ShuttleRouteData route : routes.values()) {
            if (excludeRouteId != null && excludeRouteId.equals(route.routeId())) {
                continue;
            }
            if (rocketId.equals(route.rocketIdentity())) {
                return route;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 修改

    public ShuttleRouteData create(GlobalPos controllerPos, int dwellTicks, int reservePercent) {
        ShuttleRouteData route = new ShuttleRouteData(UUID.randomUUID(), dwellTicks, reservePercent);
        route.setControllerPos(controllerPos);
        routes.put(route.routeId(), route);
        setDirty();
        return route;
    }

    public void remove(UUID routeId) {
        if (routes.remove(routeId) != null) {
            setDirty();
        }
    }

    /** 任何字段改动后都要调用，保证存档落盘。 */
    public void markDirty() {
        setDirty();
    }

    public int size() {
        return routes.size();
    }
}
