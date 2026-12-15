package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局轨道载荷库存（挂载于主世界 {@code DataStorage}，与 {@code ShuttleRouteSavedData} 同款）。
 *
 * <p>按载荷注册名分弹种存储（{@code Map<ResourceLocation, Integer>}）：任意维度的露天轨道发射井
 * 发射载荷后均存入此处；任意维度的玩家持轨道定位信标呼叫空投时均从此库存扣减，
 * 彻底消除跨维度区块未加载问题。后续扩展新载荷只需实现 {@link OrbitalPayload} 并
 * 调用 {@link OrbitalPayloads#register(OrbitalPayload)}（库存分槽按载荷 id 自动建）。</p>
 */
public final class OrbitalStockSavedData extends SavedData {

    public static final String DATA_NAME = "northstar_planet_addon_orbital_stock";

    /** 轨道穿甲弹头：唯一能打断金星 Boss 回血的破甲重弹。 */
    public static final ResourceLocation PAYLOAD_PIERCE_ROD = IndustryModule.id("orbital_piercer_rod");
    /** 轨道照明弹：高空伞降照明 + 范围标敌的战术支援弹。 */
    public static final ResourceLocation PAYLOAD_FLARE_POD = IndustryModule.id("orbital_flare_pod");
    /** 轨道集束温压弹：落地六连爆裂范围清场。 */
    public static final ResourceLocation PAYLOAD_CLUSTER_MISSILE = IndustryModule.id("orbital_cluster_missile");
    /** 轨道应急庇护舱：临时治疗穹顶。 */
    public static final ResourceLocation PAYLOAD_SHELTER_POD = IndustryModule.id("orbital_shelter_pod");
    /** 轨道补给空投舱：抛出跨星补给物资。 */
    public static final ResourceLocation PAYLOAD_SUPPLY_POD = IndustryModule.id("orbital_supply_pod");
    /** 轨道气象干预弹：驱散雷雨 / 沙尘。 */
    public static final ResourceLocation PAYLOAD_WEATHER_ROD = IndustryModule.id("orbital_weather_rod");
    /** 轨道声呐勘探柱：声呐脉冲标敌。 */
    public static final ResourceLocation PAYLOAD_SCANNER_POD = IndustryModule.id("orbital_scanner_pod");
    /** 轨道哨戒机枪。 */
    public static final ResourceLocation PAYLOAD_SENTRY_GUN = IndustryModule.id("orbital_sentry_gun");

    // 已实装载荷列表不再写死在这里：见 OrbitalPayloads.ids()（顺序 = 定位信标潜行切弹循环顺序）。

    private static final String TAG_STOCK = "StockByPayload";
    /** 旧版单弹种存档键，读取时迁移进穿甲弹头分槽。 */
    private static final String TAG_LEGACY_RODS = "StoredRods";

    private final Map<ResourceLocation, Integer> stockByPayload = new LinkedHashMap<>();

    public OrbitalStockSavedData() {
    }

    public static OrbitalStockSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(OrbitalStockSavedData::new, OrbitalStockSavedData::load),
                DATA_NAME);
    }

    public static OrbitalStockSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        OrbitalStockSavedData data = new OrbitalStockSavedData();
        int max = data.getMaxCapacity();
        if (tag.contains(TAG_STOCK, Tag.TAG_COMPOUND)) {
            CompoundTag stock = tag.getCompound(TAG_STOCK);
            for (String key : stock.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id == null) {
                    continue;
                }
                int value = clamp(stock.getInt(key), 0, max);
                if (value > 0) {
                    data.stockByPayload.put(id, value);
                }
            }
        }
        if (tag.contains(TAG_LEGACY_RODS, Tag.TAG_INT)) {
            int legacy = clamp(tag.getInt(TAG_LEGACY_RODS), 0, max);
            if (legacy > data.getCount(PAYLOAD_PIERCE_ROD)) {
                data.stockByPayload.put(PAYLOAD_PIERCE_ROD, legacy);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag stock = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : this.stockByPayload.entrySet()) {
            int value = entry.getValue() == null ? 0 : entry.getValue();
            if (value > 0) {
                stock.putInt(entry.getKey().toString(), value);
            }
        }
        tag.put(TAG_STOCK, stock);
        return tag;
    }

    /** 指定载荷类型的当前库存（未存过的载荷返回 0）。 */
    public int getCount(ResourceLocation payloadId) {
        if (payloadId == null) {
            return 0;
        }
        return this.stockByPayload.getOrDefault(payloadId, 0);
    }

    /** 单弹种库存上限（由 {@link IndustryConfig#orbitalStockMaxCapacity()} 配置，默认 64）。 */
    public int getMaxCapacity() {
        return IndustryConfig.orbitalStockMaxCapacity();
    }

    /**
     * 尝试向指定载荷分槽存入指定数量。
     *
     * @return 未超出单弹种上限并成功存入返回 {@code true}，否则不修改并返回 {@code false}
     */
    public boolean tryDeposit(ResourceLocation payloadId, int amount) {
        if (payloadId == null || amount <= 0) {
            return false;
        }
        int current = getCount(payloadId);
        int max = getMaxCapacity();
        if (current > max - amount) {
            return false;
        }
        this.stockByPayload.put(payloadId, current + amount);
        setDirty();
        return true;
    }

    /**
     * 尝试从指定载荷分槽扣减指定数量。
     *
     * @return 余量充足并成功扣减返回 {@code true}，否则不修改并返回 {@code false}
     */
    public boolean tryConsume(ResourceLocation payloadId, int amount) {
        if (payloadId == null || amount <= 0) {
            return false;
        }
        int current = getCount(payloadId);
        if (current < amount) {
            return false;
        }
        int left = current - amount;
        if (left <= 0) {
            this.stockByPayload.remove(payloadId);
        } else {
            this.stockByPayload.put(payloadId, left);
        }
        setDirty();
        return true;
    }

    /** 只读快照，供护目镜与定位信标切换展示。 */
    public Map<ResourceLocation, Integer> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.stockByPayload));
    }

    /** 直接设置某载荷的库存（限幅到 {@code [0, maxCapacity]}），供测试与管理指令复位使用。 */
    public void setCount(ResourceLocation payloadId, int count) {
        if (payloadId == null) {
            return;
        }
        int clamped = clamp(count, 0, getMaxCapacity());
        int previous = getCount(payloadId);
        if (clamped == 0) {
            if (previous != 0) {
                this.stockByPayload.remove(payloadId);
                setDirty();
            }
        } else if (previous != clamped) {
            this.stockByPayload.put(payloadId, clamped);
            setDirty();
        }
    }

    /** 清空所有载荷分槽（测试使用）。 */
    public void clearAll() {
        if (!this.stockByPayload.isEmpty()) {
            this.stockByPayload.clear();
            setDirty();
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
