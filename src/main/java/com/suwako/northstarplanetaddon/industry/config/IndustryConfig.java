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
    private static final ModConfigSpec.IntValue LOADING_PLATFORM_DEFAULT_WAIT_SECONDS;
    private static final ModConfigSpec.IntValue LOADING_PLATFORM_INACTIVITY_TICKS;
    private static final ModConfigSpec.IntValue LOADING_PLATFORM_MAX_CYCLE_TICKS;

    // ---------------------------------------------------------------- 机器 / 合金（PLAN §3.2）
    private static final ModConfigSpec.DoubleValue VACUUM_PUMP_STRESS_IMPACT;
    private static final ModConfigSpec.DoubleValue CENTRIFUGE_STRESS_IMPACT;
    private static final ModConfigSpec.DoubleValue MINER_STRESS_IMPACT;
    private static final ModConfigSpec.IntValue VACUUM_RESCAN_INTERVAL_TICKS;
    private static final ModConfigSpec.BooleanValue DEBUG_VACUUM_SCAN;
    private static final ModConfigSpec.IntValue CENTRIFUGE_FLUID_CAPACITY;
    private static final ModConfigSpec.IntValue ARMOR_SELF_REPAIR_INTERVAL_TICKS;
    private static final ModConfigSpec.IntValue FULL_SET_DODGE_CHANCE_PERCENT;
    private static final ModConfigSpec.IntValue GRAVITY_RADIUS;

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

        LOADING_PLATFORM_DEFAULT_WAIT_SECONDS = builder
                .comment(
                        "火箭装卸平台新建时的默认装卸等待时长（秒），可在平台界面里按 5 秒步长在 10–60 秒之间调整。",
                        "Default wait time of the rocket loading platform, adjustable in its UI between 10 and 60 seconds.")
                .defineInRange("loadingPlatformDefaultWaitSeconds", 15, 10, 60);

        LOADING_PLATFORM_INACTIVITY_TICKS = builder
                .comment(
                        "火箭装卸平台「无进展」多久就收尾（tick）。",
                        "每次真的搬动了物品、或外部管道从缓存抽走/送入物品，都会重置这个计时器；",
                        "因此大保险库不会因为固定窗口太短被硬切走，而真正堵死的场景仍会结束本轮。")
                .defineInRange("loadingInactivityTicks", 45, 10, 600);

        LOADING_PLATFORM_MAX_CYCLE_TICKS = builder
                .comment(
                        "火箭装卸平台单轮搬运的安全上限（tick，600 = 30 秒），防止管道堵死时永久滞留。",
                        "Safety cap of one loading cycle, in ticks.")
                .defineInRange("loadingMaxCycleTicks", 600, 100, 7200);

        builder.pop();

        // ------------------------------------------------------------ 机器（PLAN §1.3 / §3.2）
        // 应力数值是【待确认】的默认值：本模块是工程里第一台 Create 动力方块，没有既有数值可抄，
        // 只能按 Create 同级机器的公开量级取（真空装置 ≈ 鼓风机 8，离心机 16，集矿器 32）。
        // 消耗应力 = impact × 转速，因此「转速越快消耗越大」天然成立。
        builder.comment(
                "三台机器的应力与运行参数。",
                "Stress impacts are PENDING CONFIRMATION defaults, adjustable here.").push("machines");

        VACUUM_PUMP_STRESS_IMPACT = builder
                .comment("【待确认】真空装置的应力影响（1 RPM 时的基础消耗）。")
                .defineInRange("vacuumPumpStressImpact", 8.0D, 0.0D, 256.0D);

        CENTRIFUGE_STRESS_IMPACT = builder
                .comment("【待确认】钛离心机的应力影响（1 RPM 时的基础消耗）。")
                .defineInRange("centrifugeStressImpact", 16.0D, 0.0D, 256.0D);

        MINER_STRESS_IMPACT = builder
                .comment("【待确认】纯净集矿器的应力影响（1 RPM 时的基础消耗）。")
                .defineInRange("minerStressImpact", 32.0D, 0.0D, 256.0D);

        VACUUM_RESCAN_INTERVAL_TICKS = builder
                .comment("真空装置重扫密闭空间的周期（tick）；区域内方块变化时也会立即重扫。")
                .defineInRange("vacuumRescanIntervalTicks", 20, 1, 200);

        
        DEBUG_VACUUM_SCAN = builder
                .comment("真空检测诊断日志：每次重扫打一行（转速/上限/实测格数/是否密闭/是否敞开）。排障用，平时关掉。")
                .define("debugVacuumScan", false);
CENTRIFUGE_FLUID_CAPACITY = builder
                .comment("钛离心机输出流体罐容量（mB）。需求固定 4000，这里只做可调。")
                .defineInRange("centrifugeFluidCapacity", 4000, 250, 64000);

        builder.pop();

        // ------------------------------------------------------------ 宇宙合金（PLAN §2.6）
        builder.comment("宇宙合金装备的被动效果参数。").push("alloy");

        ARMOR_SELF_REPAIR_INTERVAL_TICKS = builder
                .comment("真空自愈间隔（tick）：每件穿着的宇宙合金装备 +1 耐久。",
                        "默认 40 tick = 2 秒（20 tick = 1 秒）；下限 20 tick = 1 秒，上限 2000 tick = 100 秒。",
                        "物品提示里的秒数由这里换算，改这里提示会跟着变。")
                .defineInRange("armorSelfRepairIntervalTicks", 40, 20, 2000);

        FULL_SET_DODGE_CHANCE_PERCENT = builder
                .comment("四件套齐时的闪避概率（%）。需求固定 20。")
                .defineInRange("fullSetDodgeChancePercent", 20, 0, 100);

        GRAVITY_RADIUS = builder
                .comment("「引力」被动把掉落物拉向玩家的半径（格）。需求固定 6。")
                .defineInRange("gravityRadius", 6, 1, 16);

        builder.pop();

        SPEC = builder.build();
    }

    private IndustryConfig() {
    }

    // ------------------------------------------------------------------ 读取

    /**
     * 安全读取一个配置项。
     *
     * <p>{@code ModConfig.Type.SERVER} 的 {@code SPEC} 在服务端配置真正加载之前是<b>未加载</b>状态，
     * 这时直接 {@code value.get()} 会抛 {@code IllegalStateException}。方块实体构造器、物品提示、
     * 界面构造这些“可能早于配置加载”的位置必须走这里：未加载时返回 {@code getDefault()}，
     * 加载完成后自然读到真实值。</p>
     */
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static int bufferCapacity() {
        return clampInt(get(DOCK_BUFFER_CAPACITY), 100, 4_000_000);
    }

    public static int transferRateMbPerTick() {
        return clampInt(get(TRANSFER_RATE_MB_PER_TICK), 1, 100_000);
    }

    public static int detectionIntervalTicks() {
        return clampInt(get(DOCK_DETECTION_INTERVAL_TICKS), 1, 200);
    }

    public static int detectionRadius() {
        return clampInt(get(DOCK_DETECTION_RADIUS), 2, 64);
    }

    public static boolean loadEndpointChunks() {
        return get(LOAD_ENDPOINT_CHUNKS);
    }

    public static int endpointChunkRadius() {
        return clampInt(get(ENDPOINT_CHUNK_RADIUS), 0, 4);
    }

    public static int defaultDwellTicks() {
        return Math.max(ShuttleRouteData.MIN_DWELL_TICKS, clampInt(get(DEFAULT_DWELL_SECONDS), 10, 3600) * 20);
    }

    /** 新建航线的默认应急余量（%）。 */
    public static int reservePercent() {
        return clampInt(get(FUEL_RESERVE_PERCENT), 0, 100);
    }

    public static boolean allowAutomaticLaunchWithoutPassenger() {
        return get(ALLOW_AUTOMATIC_LAUNCH_WITHOUT_PASSENGER);
    }

    /** 火箭装卸平台新建时的默认等待时长（秒，10–60）。 */
    public static int defaultLoadingPlatformWaitSeconds() {
        return clampInt(get(LOADING_PLATFORM_DEFAULT_WAIT_SECONDS), 10, 60);
    }

    /** 火箭装卸平台连续这么多 tick 没有任何进展就收尾本轮装卸。 */
    public static int loadingPlatformInactivityTicks() {
        return clampInt(get(LOADING_PLATFORM_INACTIVITY_TICKS), 10, 600);
    }

    /** 火箭装卸平台单轮搬运的安全上限（tick）。 */
    public static int loadingPlatformMaxCycleTicks() {
        return clampInt(get(LOADING_PLATFORM_MAX_CYCLE_TICKS), 100, 7200);
    }

    // ---------------------------------------------------------------- 机器 / 合金（PLAN §3.2）

    /** 【待确认】真空装置的应力影响。 */
    public static double vacuumPumpStressImpact() {
        return clampDouble(get(VACUUM_PUMP_STRESS_IMPACT), 0.0D, 256.0D);
    }

    /** 【待确认】钛离心机的应力影响。 */
    public static double centrifugeStressImpact() {
        return clampDouble(get(CENTRIFUGE_STRESS_IMPACT), 0.0D, 256.0D);
    }

    /** 【待确认】纯净集矿器的应力影响。 */
    public static double minerStressImpact() {
        return clampDouble(get(MINER_STRESS_IMPACT), 0.0D, 256.0D);
    }

    /** 真空装置重扫周期（tick）。 */
    /** 真空检测诊断日志开关。 */
    public static boolean debugVacuumScan() {
        return get(DEBUG_VACUUM_SCAN);
    }

    public static int vacuumRescanIntervalTicks() {
        return clampInt(get(VACUUM_RESCAN_INTERVAL_TICKS), 1, 200);
    }

    /** 钛离心机输出流体罐容量（mB）。 */
    public static int centrifugeFluidCapacity() {
        return clampInt(get(CENTRIFUGE_FLUID_CAPACITY), 250, 64000);
    }

    /** 真空自愈间隔（tick）。提示文案里的秒数 = 该值 / 20。 */
    public static int armorSelfRepairIntervalTicks() {
        return clampInt(get(ARMOR_SELF_REPAIR_INTERVAL_TICKS), 20, 2000);
    }

    /** 四件套闪避概率（%）。 */
    public static int fullSetDodgeChancePercent() {
        return clampInt(get(FULL_SET_DODGE_CHANCE_PERCENT), 0, 100);
    }

    /** 「引力」被动半径（格）。 */
    public static int gravityRadius() {
        return clampInt(get(GRAVITY_RADIUS), 1, 16);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
