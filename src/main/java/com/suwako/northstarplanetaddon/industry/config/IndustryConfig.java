package com.suwako.northstarplanetaddon.industry.config;

import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 工业线服务端配置。
 *
 * <p>Northstar 自己的燃料公式系数（{@code takeoffFuelScale} / {@code landingFuelScale} /
 * {@code travelFuelScale} / {@code thrusterPower} …）已经由 Northstar 的服务端配置暴露，
 * <b>这里不重复声明</b>，直接尊重原版配置。</p>
 */
public final class IndustryConfig {

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.IntValue DOCK_BUFFER_CAPACITY;
    private static final ModConfigSpec.IntValue TRANSFER_RATE_MB_PER_TICK;
    private static final ModConfigSpec.IntValue DEFAULT_DWELL_SECONDS;
    private static final ModConfigSpec.IntValue FUEL_RESERVE_PERCENT;
    private static final ModConfigSpec.IntValue DOCK_DETECTION_INTERVAL_TICKS;
    private static final ModConfigSpec.IntValue DOCK_DETECTION_RADIUS;
    private static final ModConfigSpec.BooleanValue LOAD_ENDPOINT_CHUNKS;
    private static final ModConfigSpec.IntValue ENDPOINT_CHUNK_RADIUS;
    private static final ModConfigSpec.BooleanValue ALLOW_AUTOMATIC_LAUNCH_WITHOUT_PASSENGER;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment(
                "火箭加注接口内部缓存罐容量（mB）。单程燃料需求可能远大于此，接口允许边接收边向火箭转移。",
                "Internal buffer capacity of the refueling dock, in mB.").push("refueling");

        DOCK_BUFFER_CAPACITY = builder
                .comment("接口缓存罐容量，单位 mB。")
                .defineInRange("bufferCapacity", 8000, 100, 4_000_000);

        TRANSFER_RATE_MB_PER_TICK = builder
                .comment("每 tick 从接口缓存罐转入火箭燃料储罐的最大量，单位 mB/t。")
                .defineInRange("transferRate", 100, 1, 100_000);

        DOCK_DETECTION_INTERVAL_TICKS = builder
                .comment("停靠检测与燃料需求重算的间隔（tick）。只在端点区块已加载时执行。")
                .defineInRange("dockDetectionIntervalTicks", 10, 1, 200);

        DOCK_DETECTION_RADIUS = builder
                .comment("以加注接口为中心的水平停靠检测半径（格）；垂直方向固定为 ±64 格。")
                .defineInRange("dockDetectionRadius", 16, 2, 64);

        LOAD_ENDPOINT_CHUNKS = builder
                .comment(
                        "自动往返启用期间强制加载两个端点所在的区块（3×3，可用 chunkLoadRadius 调整）。",
                        "关闭后回到“端点区块不加载就整条航线暂停”的行为：无人值守时火箭既不会在另一端着陆，也不会被检测到。")
                .define("loadEndpointChunks", true);

        ENDPOINT_CHUNK_RADIUS = builder
                .comment("端点强制加载的区块半径（1 = 3×3 区块 = 48×48 格）。")
                .defineInRange("chunkLoadRadius", 1, 0, 4);

        builder.pop();

        builder.comment(
                "自动往返航线默认参数。",
                "Default parameters for automatic shuttle routes.").push("shuttle");

        DEFAULT_DWELL_SECONDS = builder
                .comment("新建航线默认的停靠等待时间（秒）。最小值 10 秒。")
                .defineInRange("defaultDwellSeconds", 30, 10, 3600);

        FUEL_RESERVE_PERCENT = builder
                .comment(
                        "应急余量（%，按本程原生需求计，0–100）：要求到达另一端时燃料罐里至少还剩本程需求的这么多。",
                        "起飞门槛 = 本程需求 + 本程需求 × 该值；加注目标仍然是“加满储罐”，所以只有储罐容量不够大时它才真正起作用。")
                .defineInRange("reservePercent", 5, 0, 100);

        ALLOW_AUTOMATIC_LAUNCH_WITHOUT_PASSENGER = builder
                .comment(
                        "是否允许无玩家乘坐时自动发射。",
                        "本附属通过服务端复刻原生发射前置校验并调用 Northstar 原生倒计时实现无人发射，",
                        "因此该项固定为 true；若未来 Northstar 改变了发射架构，把它改成 false 会让自动航线进入错误状态而不是绕过检查。")
                .define("allowAutomaticLaunchWithoutPassenger", true);

        builder.pop();

        SPEC = builder.build();
    }

    private IndustryConfig() {
    }

    // ------------------------------------------------------------------ 读取

    public static int bufferCapacity() {
        return clampInt(DOCK_BUFFER_CAPACITY.get(), 100, 4_000_000);
    }

    public static int transferRateMbPerTick() {
        return clampInt(TRANSFER_RATE_MB_PER_TICK.get(), 1, 100_000);
    }

    public static int detectionIntervalTicks() {
        return clampInt(DOCK_DETECTION_INTERVAL_TICKS.get(), 1, 200);
    }

    public static int detectionRadius() {
        return clampInt(DOCK_DETECTION_RADIUS.get(), 2, 64);
    }

    public static boolean loadEndpointChunks() {
        return LOAD_ENDPOINT_CHUNKS.get();
    }

    public static int endpointChunkRadius() {
        return clampInt(ENDPOINT_CHUNK_RADIUS.get(), 0, 4);
    }

    public static int defaultDwellTicks() {
        return Math.max(ShuttleRouteData.MIN_DWELL_TICKS, clampInt(DEFAULT_DWELL_SECONDS.get(), 10, 3600) * 20);
    }

    /** 新建航线的默认应急余量（%）。 */
    public static int reservePercent() {
        return clampInt(FUEL_RESERVE_PERCENT.get(), 0, 100);
    }

    public static boolean allowAutomaticLaunchWithoutPassenger() {
        return ALLOW_AUTOMATIC_LAUNCH_WITHOUT_PASSENGER.get();
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
