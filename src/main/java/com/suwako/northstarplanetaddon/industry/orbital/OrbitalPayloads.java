package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 轨道载荷注册表（{@link OrbitalPayload} 的扩展入口）。
 *
 * <p>内置 7 款载荷的行为在类末尾注册：</p>
 * <ul>
 *   <li>{@code orbital_piercer_rod} / {@code orbital_flare_pod}：独立实体（穿甲巨桩 / 照明弹）；</li>
 *   <li>{@code orbital_cluster_missile} / {@code orbital_shelter_pod} / {@code orbital_supply_pod}
 *       / {@code orbital_weather_rod} / {@code orbital_scanner_pod}：共用
 *       {@link OrbitalPayloadDropEntity}（按 {@link OrbitalPayloadDropEntity.Kind} 分支）。</li>
 * </ul>
 *
 * <p><b>扩展要点</b>：注册即生效——库存分槽（{@link OrbitalStockSavedData}）、定位信标切弹顺序
 * （{@link #ids()}）、冷却（{@link #cooldownFor(ResourceLocation)}）全部从这里读；
 * 注册同名 id 会覆盖内置实现。若只想补完现有 5 款支援载荷的玩法，改
 * {@link OrbitalPayloadDropEntity} 里对应 {@code Kind} 分支，或注册一个同 id 的新实现覆盖即可。</p>
 */
public final class OrbitalPayloads {

    private static final Map<ResourceLocation, OrbitalPayload> REGISTRY = new LinkedHashMap<>();

    static {
        // 内置 7 款载荷（顺序 = 定位信标潜行切弹循环顺序）
        register(new PiercerPayload());
        register(new FlarePayload());
        register(new SupportDropPayload(OrbitalPayloadDropEntity.Kind.CLUSTER_MISSILE));
        register(new SupportDropPayload(OrbitalPayloadDropEntity.Kind.SHELTER_POD));
        register(new SupportDropPayload(OrbitalPayloadDropEntity.Kind.SUPPLY_POD));
        register(new SupportDropPayload(OrbitalPayloadDropEntity.Kind.WEATHER_ROD));
        register(new SupportDropPayload(OrbitalPayloadDropEntity.Kind.SCANNER_POD));
        register(new SentryPayload());
    }

    private OrbitalPayloads() {
    }

    /**
     * 注册（或覆盖）一个轨道载荷行为。
     *
     * @return 之前同 id 的实现（没有则 {@code null}）
     */
    public static synchronized OrbitalPayload register(OrbitalPayload payload) {
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(payload.id(), "payload.id");
        return REGISTRY.put(payload.id(), payload);
    }

    /** 按载荷 id 取实现（未注册返回 {@code null}）。 */
    public static synchronized OrbitalPayload get(ResourceLocation payloadId) {
        return payloadId == null ? null : REGISTRY.get(payloadId);
    }

    /** 该 id 是否已注册为轨道载荷（发射井是否认这个物品为载荷）。 */
    public static synchronized boolean contains(ResourceLocation payloadId) {
        return payloadId != null && REGISTRY.containsKey(payloadId);
    }

    /** 已注册载荷 id 的不可变快照（顺序 = 库存展示 / 切弹顺序）。 */
    public static synchronized List<ResourceLocation> ids() {
        return List.copyOf(REGISTRY.keySet());
    }

    /** 该载荷的呼叫冷却（tick）；未注册按 200 tick。 */
    public static int cooldownFor(ResourceLocation payloadId) {
        OrbitalPayload payload = get(payloadId);
        return payload == null ? 200 : payload.cooldownTicks();
    }

    /**
     * 派发载荷（服务端）。未注册或载荷自身拒绝时返回 {@code false}。
     */
    public static boolean dispatch(ResourceLocation payloadId, ServerLevel level, Vec3 target, ServerPlayer player) {
        OrbitalPayload payload = get(payloadId);
        return payload != null && payload.dispatch(level, target, player);
    }

    /** 载荷注册名 → 对应物品的本地化名称。 */
    public static Component payloadName(ResourceLocation payloadId) {
        Item item = BuiltInRegistries.ITEM.get(payloadId);
        if (item == null || item == Items.AIR) {
            return Component.literal(payloadId.getPath());
        }
        return Component.translatable(item.getDescriptionId());
    }

    // ================================================================== 内置载荷行为

    /** 轨道穿甲弹头：落地生成 9 格穿甲巨桩（打断 Boss 回血 + 掩体）。 */
    private static final class PiercerPayload implements OrbitalPayload {

        @Override
        public ResourceLocation id() {
            return OrbitalStockSavedData.PAYLOAD_PIERCE_ROD;
        }

        @Override
        public int cooldownTicks() {
            return 240;
        }

        @Override
        public boolean dispatch(ServerLevel level, Vec3 target, ServerPlayer player) {
            OrbitalPiercerEntity piercer = OrbitalPiercerEntity.create(level, target, player.getUUID());
            level.addFreshEntity(piercer);
            int remaining = OrbitalStockSavedData.get(level.getServer()).getCount(id());
            player.displayClientMessage(
                    Component.translatable("message.northstar_planet_addon.orbital_designator.locked", remaining)
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }

    /** 轨道照明弹：高空开伞部署（照明 + 范围标敌，不打断 Boss、不提供掩体）。 */
    private static final class FlarePayload implements OrbitalPayload {

        @Override
        public ResourceLocation id() {
            return OrbitalStockSavedData.PAYLOAD_FLARE_POD;
        }

        @Override
        public int cooldownTicks() {
            return 160;
        }

        @Override
        public boolean dispatch(ServerLevel level, Vec3 target, ServerPlayer player) {
            OrbitalFlareEntity flare = OrbitalFlareEntity.create(level, target, player.getUUID());
            level.addFreshEntity(flare);
            int remaining = OrbitalStockSavedData.get(level.getServer()).getCount(id());
            player.displayClientMessage(
                    Component.translatable("message.northstar_planet_addon.orbital_designator.deployed_flare", remaining)
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }

    /**
     * 支援载荷（集束弹 / 庇护舱 / 补给舱 / 气象弹 / 声呐柱）：生成
     * {@link OrbitalPayloadDropEntity}。各型号的玩法在
     * {@link OrbitalPayloadDropEntity} 的 {@code onLanded} / {@code tickDeployed} 里按
     * {@link OrbitalPayloadDropEntity.Kind} 分支实现。
     */
    private static final class SupportDropPayload implements OrbitalPayload {

        private final OrbitalPayloadDropEntity.Kind kind;

        private SupportDropPayload(OrbitalPayloadDropEntity.Kind kind) {
            this.kind = kind;
        }

        @Override
        public ResourceLocation id() {
            return this.kind.payloadId();
        }

        @Override
        public int cooldownTicks() {
            return this.kind.cooldownTicks();
        }

        @Override
        public boolean dispatch(ServerLevel level, Vec3 target, ServerPlayer player) {
            OrbitalPayloadDropEntity drop = OrbitalPayloadDropEntity.create(level, this.kind, target, player.getUUID());
            level.addFreshEntity(drop);
            int remaining = OrbitalStockSavedData.get(level.getServer()).getCount(id());
            player.displayClientMessage(
                    Component.translatable("message.northstar_planet_addon.orbital_designator.deployed_payload",
                                    payloadName(id()), remaining)
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }

    /** 轨道哨戒机枪：空投自动索敌机枪（同时存在数量受配置上限约束）。 */
    private static final class SentryPayload implements OrbitalPayload {

        @Override
        public ResourceLocation id() {
            return OrbitalStockSavedData.PAYLOAD_SENTRY_GUN;
        }

        @Override
        public int cooldownTicks() {
            return IndustryConfig.orbitalSentryCooldownTicks();
        }

        @Override
        public boolean dispatch(ServerLevel level, Vec3 target, ServerPlayer player) {
            if (OrbitalSentryGunEntity.countActiveFor(level.getServer(), player.getUUID())
                    >= IndustryConfig.orbitalSentryMaxPerOwner()) {
                return false;
            }
            if (OrbitalSentryGunEntity.countActiveInLevel(level)
                    >= IndustryConfig.orbitalSentryMaxPerLevel()) {
                return false;
            }
            level.addFreshEntity(OrbitalSentryGunEntity.create(level, target, player.getUUID()));
            int remaining = OrbitalStockSavedData.get(level.getServer()).getCount(id());
            player.displayClientMessage(
                    Component.translatable("message.northstar_planet_addon.orbital_designator.deployed_sentry",
                                    remaining)
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }
}
