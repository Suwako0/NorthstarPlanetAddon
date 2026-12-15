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
    private static final ModConfigSpec.DoubleValue ORBITAL_SILO_STRESS_IMPACT;
    private static final ModConfigSpec.IntValue ORBITAL_STOCK_MAX_CAPACITY;
    // ---------------------------------------------------------------- 轨道支援载荷（5 款数值）
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_CLUSTER_DROP_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_FALL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_LIFE_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_CLUSTER_DAMAGE;
    private static final ModConfigSpec.DoubleValue ORBITAL_CLUSTER_RADIUS;
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_BURST_COUNT;
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_BURST_INTERVAL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_CLUSTER_FIRST_BURST_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_CLUSTER_SCATTER_MIN;
    private static final ModConfigSpec.DoubleValue ORBITAL_CLUSTER_SCATTER_MAX;
    private static final ModConfigSpec.IntValue ORBITAL_SHELTER_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SHELTER_DROP_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_SHELTER_FALL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SHELTER_LIFE_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SHELTER_HEAL_AMOUNT;
    private static final ModConfigSpec.IntValue ORBITAL_SHELTER_HEAL_INTERVAL_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SHELTER_RADIUS;
    private static final ModConfigSpec.BooleanValue ORBITAL_SHELTER_PROTECT_ACID_RAIN;
    private static final ModConfigSpec.BooleanValue ORBITAL_SHELTER_PROTECT_SANDSTORM;
    private static final ModConfigSpec.BooleanValue ORBITAL_SHELTER_PROTECT_SOLAR_STORM;
    private static final ModConfigSpec.BooleanValue ORBITAL_SHELTER_PROTECT_SUFFOCATION;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SUPPLY_DROP_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_FALL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_LIFE_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_OXYGEN_TANKS;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_MARTIAN_STRAWBERRIES;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_ACID_VEGETABLES;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_CLOUD_ALGAE_JELLIES;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_IRON_INGOTS;
    private static final ModConfigSpec.IntValue ORBITAL_SUPPLY_TITANIUM_INGOTS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SUPPLY_SCATTER_RADIUS;
    private static final ModConfigSpec.IntValue ORBITAL_WEATHER_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_WEATHER_HOVER_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_WEATHER_LIFE_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_WEATHER_CLEAR_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_WEATHER_NOTIFY_RADIUS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_DROP_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_FALL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_LIFE_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_HORIZONTAL_RADIUS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_VERTICAL_RANGE;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_GLOW_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_PING_INTERVAL_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_NOTIFY_RADIUS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_ORE_SCAN_RADIUS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_ORE_SCAN_VERTICAL_RANGE;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_ORE_VEIN_MIN_BLOCKS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_ORE_VEIN_MAX_RESULTS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SCANNER_RUIN_SCAN_RADIUS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_RUIN_MAX_RESULTS;
    private static final ModConfigSpec.IntValue ORBITAL_SCANNER_SURVEY_INTERVAL_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_FLARE_LIGHT_RADIUS;
    // ---------------------------------------------------------------- 轨道哨戒机枪
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_COOLDOWN_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SENTRY_DROP_HEIGHT;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_FALL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_DEPLOY_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_LIFE_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_AMMO;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_FIRE_INTERVAL_TICKS;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_SCAN_INTERVAL_TICKS;
    private static final ModConfigSpec.DoubleValue ORBITAL_SENTRY_RANGE;
    private static final ModConfigSpec.DoubleValue ORBITAL_SENTRY_ATTACK_DAMAGE;
    private static final ModConfigSpec.DoubleValue ORBITAL_SENTRY_BOSS_DAMAGE_MULTIPLIER;
    private static final ModConfigSpec.DoubleValue ORBITAL_SENTRY_BOSS_PRIORITY_PENALTY;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_MAX_PER_OWNER;
    private static final ModConfigSpec.IntValue ORBITAL_SENTRY_MAX_PER_LEVEL;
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

        ORBITAL_SILO_STRESS_IMPACT = builder
                .comment("轨道发射井的应力影响（1 RPM 时的基础消耗，默认 8.0）。")
                .defineInRange("orbitalSiloStressImpact", 8.0D, 0.0D, 256.0D);

        ORBITAL_STOCK_MAX_CAPACITY = builder
                .comment("全局轨道弹头库存上限（默认 64）。")
                .defineInRange("orbitalStockMaxCapacity", 64, 1, 1024);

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

        // ------------------------------------------------------------ 轨道支援载荷（5 款数值）
        // 数值全部服务端权威；客户端渲染需要的下落高度/下落时长通过实体 SynchedEntityData 同步，
        // 所以客户端连远端服务器时不会因为读不到服务端配置而画错下落轨迹。
        builder.comment(
                "轨道支援载荷（集束温压弹 / 应急庇护舱 / 补给空投舱 / 气象干预弹 / 声呐勘探柱）数值。",
                "Gameplay numbers of the five orbital support payloads.").push("orbital");

        builder.comment("集束温压弹 orbital_cluster_missile：落地后向四周抛撒多枚子母弹并连环爆裂。")
                .push("clusterMissile");
        ORBITAL_CLUSTER_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 200, 0, 72000);
        ORBITAL_CLUSTER_DROP_HEIGHT = builder
                .comment("空投下落视觉起点高出落点的格数。")
                .defineInRange("dropHeight", 36.0D, 0.0D, 256.0D);
        ORBITAL_CLUSTER_FALL_TICKS = builder
                .comment("空投下落耗时（tick）。")
                .defineInRange("fallTicks", 20, 0, 1200);
        ORBITAL_CLUSTER_LIFE_TICKS = builder
                .comment("落成后的存活时长（tick）；不足时按最后一发子母弹之后 2 tick 自动延长。")
                .defineInRange("lifeTicks", 60, 1, 72000);
        ORBITAL_CLUSTER_DAMAGE = builder
                .comment("每发子母弹的爆炸伤害（点）。普通僵尸 20 点生命，默认 24 点可一发击杀。")
                .defineInRange("damage", 24.0D, 0.0D, 1024.0D);
        ORBITAL_CLUSTER_RADIUS = builder
                .comment("每发子母弹的杀伤半径（格）。")
                .defineInRange("radius", 4.0D, 0.5D, 32.0D);
        ORBITAL_CLUSTER_BURST_COUNT = builder
                .comment("子母弹爆裂发数。")
                .defineInRange("burstCount", 6, 1, 32);
        ORBITAL_CLUSTER_BURST_INTERVAL_TICKS = builder
                .comment("相邻两发子母弹的间隔（tick）。")
                .defineInRange("burstIntervalTicks", 8, 1, 200);
        ORBITAL_CLUSTER_FIRST_BURST_TICKS = builder
                .comment("落成后第一发子母弹的延迟（tick）。")
                .defineInRange("firstBurstTicks", 4, 0, 200);
        ORBITAL_CLUSTER_SCATTER_MIN = builder
                .comment("子母弹落点距中心落点的最小距离（格）；默认 0，保证中心落点也在杀伤范围内。")
                .defineInRange("scatterMin", 0.0D, 0.0D, 64.0D);
        ORBITAL_CLUSTER_SCATTER_MAX = builder
                .comment("子母弹落点距中心落点的最大距离（格）。")
                .defineInRange("scatterMax", 4.0D, 0.0D, 64.0D);
        builder.pop();

        builder.comment("应急庇护舱 orbital_shelter_pod：展开临时庇护场，周期治疗并清除负面效果。")
                .push("shelterPod");
        ORBITAL_SHELTER_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 200, 0, 72000);
        ORBITAL_SHELTER_DROP_HEIGHT = builder
                .comment("空投下落视觉起点高出落点的格数。")
                .defineInRange("dropHeight", 28.0D, 0.0D, 256.0D);
        ORBITAL_SHELTER_FALL_TICKS = builder
                .comment("空投下落耗时（tick）。")
                .defineInRange("fallTicks", 18, 0, 1200);
        ORBITAL_SHELTER_LIFE_TICKS = builder
                .comment("庇护场持续时长（tick，600 = 30 秒）。")
                .defineInRange("lifeTicks", 600, 1, 72000);
        ORBITAL_SHELTER_HEAL_AMOUNT = builder
                .comment("每次治疗恢复的生命值（点）。")
                .defineInRange("healAmount", 2.0D, 0.0D, 200.0D);
        ORBITAL_SHELTER_HEAL_INTERVAL_TICKS = builder
                .comment("治疗与清除负面效果的周期（tick）。")
                .defineInRange("healIntervalTicks", 20, 1, 1200);
        ORBITAL_SHELTER_RADIUS = builder
                .comment("庇护场作用半径（格）。")
                .defineInRange("radius", 8.0D, 1.0D, 64.0D);
        ORBITAL_SHELTER_PROTECT_ACID_RAIN = builder
                .comment("庇护场内是否免疫金星酸雨（腐蚀累积与酸蚀伤害）。")
                .define("protectAcidRain", true);
        ORBITAL_SHELTER_PROTECT_SANDSTORM = builder
                .comment("庇护场内是否免疫火星沙尘暴（装备磨损）。")
                .define("protectSandstorm", true);
        ORBITAL_SHELTER_PROTECT_SOLAR_STORM = builder
                .comment("庇护场内是否免疫水星太阳风暴（露天灼烧、减速与陨石落地伤害）。")
                .define("protectSolarStorm", true);
        ORBITAL_SHELTER_PROTECT_SUFFOCATION = builder
                .comment("庇护场内是否提供氧气（免疫 Northstar 缺氧窒息与局部真空窒息，且不消耗宇航服氧气）。")
                .define("protectSuffocation", true);
        builder.pop();

        builder.comment("补给空投舱 orbital_supply_pod：落地开启货舱并抛出补给。")
                .push("supplyPod");
        ORBITAL_SUPPLY_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 140, 0, 72000);
        ORBITAL_SUPPLY_DROP_HEIGHT = builder
                .comment("空投下落视觉起点高出落点的格数。")
                .defineInRange("dropHeight", 24.0D, 0.0D, 256.0D);
        ORBITAL_SUPPLY_FALL_TICKS = builder
                .comment("空投下落耗时（tick）。")
                .defineInRange("fallTicks", 16, 0, 1200);
        ORBITAL_SUPPLY_LIFE_TICKS = builder
                .comment("补给舱停留时长（tick，1200 = 60 秒）。")
                .defineInRange("lifeTicks", 1200, 1, 72000);
        ORBITAL_SUPPLY_OXYGEN_TANKS = builder
                .comment("抛出的氧气罐（northstar:oxygen_bucket）数量（0 = 不抛）。")
                .defineInRange("oxygenTanks", 2, 0, 64);
        ORBITAL_SUPPLY_MARTIAN_STRAWBERRIES = builder
                .comment("抛出的火星草莓（northstar:martian_strawberry）数量（0 = 不抛）。")
                .defineInRange("martianStrawberries", 4, 0, 64);
        ORBITAL_SUPPLY_ACID_VEGETABLES = builder
                .comment("抛出的酸渍蔬菜（northstar_planet_addon:acid_vegetable）数量（0 = 不抛）。")
                .defineInRange("acidVegetables", 4, 0, 64);
        ORBITAL_SUPPLY_CLOUD_ALGAE_JELLIES = builder
                .comment("抛出的云藻冻（northstar_planet_addon:cloud_algae_jelly）数量（0 = 不抛）。")
                .defineInRange("cloudAlgaeJellies", 2, 0, 64);
        ORBITAL_SUPPLY_IRON_INGOTS = builder
                .comment("抛出的铁锭（修复耐久材料）数量（0 = 不抛）。")
                .defineInRange("ironIngots", 8, 0, 64);
        ORBITAL_SUPPLY_TITANIUM_INGOTS = builder
                .comment("抛出的钛锭（修复耐久材料）数量（0 = 不抛）。")
                .defineInRange("titaniumIngots", 2, 0, 64);
        ORBITAL_SUPPLY_SCATTER_RADIUS = builder
                .comment("抛出物品的散落半径（格）。")
                .defineInRange("scatterRadius", 1.2D, 0.0D, 8.0D);
        builder.pop();

        builder.comment("气象干预弹 orbital_weather_rod：高空悬停驱散雷雨。")
                .push("weatherRod");
        ORBITAL_WEATHER_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 200, 0, 72000);
        ORBITAL_WEATHER_HOVER_HEIGHT = builder
                .comment("悬停高度相对落点的格数。")
                .defineInRange("hoverHeight", 26.0D, 0.0D, 256.0D);
        ORBITAL_WEATHER_LIFE_TICKS = builder
                .comment("悬停持续时长（tick，600 = 30 秒）。")
                .defineInRange("lifeTicks", 600, 1, 72000);
        ORBITAL_WEATHER_CLEAR_TICKS = builder
                .comment("驱散后放晴的持续时长（tick，6000 = 5 分钟）。")
                .defineInRange("clearWeatherTicks", 6000, 0, 1000000);
        ORBITAL_WEATHER_NOTIFY_RADIUS = builder
                .comment("放晴提示的播报半径（格）。")
                .defineInRange("notifyRadius", 48.0D, 1.0D, 256.0D);
        builder.pop();

        builder.comment("声呐勘探柱 orbital_scanner_pod：声呐脉冲标记附近敌对目标。")
                .push("scannerPod");
        ORBITAL_SCANNER_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 160, 0, 72000);
        ORBITAL_SCANNER_DROP_HEIGHT = builder
                .comment("空投下落视觉起点高出落点的格数。")
                .defineInRange("dropHeight", 20.0D, 0.0D, 256.0D);
        ORBITAL_SCANNER_FALL_TICKS = builder
                .comment("空投下落耗时（tick）。")
                .defineInRange("fallTicks", 16, 0, 1200);
        ORBITAL_SCANNER_LIFE_TICKS = builder
                .comment("勘探柱停留时长（tick，400 = 20 秒）。")
                .defineInRange("lifeTicks", 400, 1, 72000);
        ORBITAL_SCANNER_HORIZONTAL_RADIUS = builder
                .comment("声呐扫描水平半径（格）。")
                .defineInRange("horizontalRadius", 40.0D, 1.0D, 128.0D);
        ORBITAL_SCANNER_VERTICAL_RANGE = builder
                .comment("声呐扫描垂直范围（格，向上/向下各这么多）。")
                .defineInRange("verticalRange", 24.0D, 1.0D, 128.0D);
        ORBITAL_SCANNER_GLOW_TICKS = builder
                .comment("被标记目标获得 Glowing 的时长（tick）。")
                .defineInRange("glowTicks", 60, 1, 1200);
        ORBITAL_SCANNER_PING_INTERVAL_TICKS = builder
                .comment("声呐脉冲的周期（tick）。")
                .defineInRange("pingIntervalTicks", 40, 1, 1200);
        ORBITAL_SCANNER_NOTIFY_RADIUS = builder
                .comment("声呐播报的播报半径（格）。")
                .defineInRange("notifyRadius", 64.0D, 1.0D, 256.0D);
        ORBITAL_SCANNER_ORE_SCAN_RADIUS = builder
                .comment("矿脉勘探的水平扫描半径（格）。只扫描已加载区块，不触发区块加载。")
                .defineInRange("oreScanRadius", 16.0D, 4.0D, 48.0D);
        ORBITAL_SCANNER_ORE_SCAN_VERTICAL_RANGE = builder
                .comment("矿脉勘探的垂直扫描范围（格，以勘探柱为中心向上下各扫这么多）。")
                .defineInRange("oreScanVerticalRange", 24.0D, 4.0D, 128.0D);
        ORBITAL_SCANNER_ORE_VEIN_MIN_BLOCKS = builder
                .comment("一个 4×4×4 网格内至少有多少个同类矿石才算作一条矿脉。")
                .defineInRange("oreVeinMinBlocks", 3, 2, 64);
        ORBITAL_SCANNER_ORE_VEIN_MAX_RESULTS = builder
                .comment("每次勘探最多播报几条最近的矿脉。")
                .defineInRange("oreVeinMaxResults", 2, 1, 8);
        ORBITAL_SCANNER_RUIN_SCAN_RADIUS = builder
                .comment("遗迹（世界生成结构）的勘探半径（格）。只扫描已加载区块，不触发区块生成。")
                .defineInRange("ruinScanRadius", 64.0D, 16.0D, 256.0D);
        ORBITAL_SCANNER_RUIN_MAX_RESULTS = builder
                .comment("每次勘探最多播报几处最近的遗迹。")
                .defineInRange("ruinMaxResults", 1, 1, 8);
        ORBITAL_SCANNER_SURVEY_INTERVAL_TICKS = builder
                .comment("遗迹 + 矿脉勘探的周期（tick）；落成后的第一个 tick 也会先勘探一次。")
                .defineInRange("surveyIntervalTicks", 200, 20, 72000);
        builder.pop();

        builder.comment("轨道照明弹 orbital_flare_pod：地面照明光块环的半径。")
                .push("flarePod");
        ORBITAL_FLARE_LIGHT_RADIUS = builder
                .comment("落地后在地面布置临时光源的环半径（格）；0 = 只保留高空吊灯自身的光。")
                .defineInRange("lightRadius", 12.0D, 0.0D, 48.0D);
        builder.pop();

        builder.comment("轨道哨戒机枪 orbital_sentry_gun：空投落地、展开三脚架、自动索敌、有限弹链清场。")
                .push("sentryGun");
        ORBITAL_SENTRY_COOLDOWN_TICKS = builder
                .comment("定位信标呼叫后的冷却（tick）。")
                .defineInRange("cooldownTicks", 200, 0, 72000);
        ORBITAL_SENTRY_DROP_HEIGHT = builder
                .comment("空投下落视觉起点高度（格）。")
                .defineInRange("dropHeight", 24.0D, 0.0D, 256.0D);
        ORBITAL_SENTRY_FALL_TICKS = builder
                .comment("空投下落耗时（tick）。")
                .defineInRange("fallTicks", 18, 0, 1200);
        ORBITAL_SENTRY_DEPLOY_TICKS = builder
                .comment("落地后三脚架展开耗时（tick）。")
                .defineInRange("deployTicks", 16, 0, 1200);
        ORBITAL_SENTRY_LIFE_TICKS = builder
                .comment("进入 ACTIVE 后的最长寿命（tick）。默认 900 与 300 发 × 3 tick/发 对齐。")
                .defineInRange("lifeTicks", 900, 1, 72000);
        ORBITAL_SENTRY_AMMO = builder
                .comment("弹链总发数；打完立即回收消失。")
                .defineInRange("ammo", 300, 1, 2000);
        ORBITAL_SENTRY_FIRE_INTERVAL_TICKS = builder
                .comment("每几 tick 尝试开一枪。")
                .defineInRange("fireIntervalTicks", 3, 1, 200);
        ORBITAL_SENTRY_SCAN_INTERVAL_TICKS = builder
                .comment("重新索敌周期（tick）。")
                .defineInRange("scanIntervalTicks", 10, 1, 200);
        ORBITAL_SENTRY_RANGE = builder
                .comment("索敌 3D 距离（格）。")
                .defineInRange("range", 18.0D, 4.0D, 64.0D);
        ORBITAL_SENTRY_ATTACK_DAMAGE = builder
                .comment("单发基础伤害（点）。")
                .defineInRange("attackDamage", 3.0D, 0.1D, 100.0D);
        ORBITAL_SENTRY_BOSS_DAMAGE_MULTIPLIER = builder
                .comment("对 Boss 的额外伤害倍率（再进 Boss 伤害管线）。")
                .defineInRange("bossDamageMultiplier", 0.5D, 0.0D, 1.0D);
        ORBITAL_SENTRY_BOSS_PRIORITY_PENALTY = builder
                .comment("索敌评分中给 Boss 加的等效距离（越大越优先打小怪）。")
                .defineInRange("bossPriorityPenalty", 8.0D, 0.0D, 64.0D);
        ORBITAL_SENTRY_MAX_PER_OWNER = builder
                .comment("每名玩家全维度同时存在的哨戒机枪上限。")
                .defineInRange("maxActivePerOwner", 1, 1, 8);
        ORBITAL_SENTRY_MAX_PER_LEVEL = builder
                .comment("单个维度同时存在的哨戒机枪上限。")
                .defineInRange("maxActivePerLevel", 4, 1, 32);
        builder.pop();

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

    /** 轨道发射井的应力影响（默认 8.0 SU/RPM）。 */
    public static double orbitalSiloStressImpact() {
        return clampDouble(get(ORBITAL_SILO_STRESS_IMPACT), 0.0D, 256.0D);
    }

    /** 全局轨道库存最大弹头容量（默认 64）。 */
    public static int orbitalStockMaxCapacity() {
        return clampInt(get(ORBITAL_STOCK_MAX_CAPACITY), 1, 1024);
    }

    // ---------------------------------------------------------------- 轨道支援载荷（5 款数值）

    public static int orbitalClusterCooldownTicks() {
        return clampInt(get(ORBITAL_CLUSTER_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalClusterDropHeight() {
        return clampDouble(get(ORBITAL_CLUSTER_DROP_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalClusterFallTicks() {
        return clampInt(get(ORBITAL_CLUSTER_FALL_TICKS), 0, 1200);
    }

    public static int orbitalClusterLifeTicks() {
        return clampInt(get(ORBITAL_CLUSTER_LIFE_TICKS), 1, 72000);
    }

    public static double orbitalClusterDamage() {
        return clampDouble(get(ORBITAL_CLUSTER_DAMAGE), 0.0D, 1024.0D);
    }

    public static double orbitalClusterRadius() {
        return clampDouble(get(ORBITAL_CLUSTER_RADIUS), 0.5D, 32.0D);
    }

    public static int orbitalClusterBurstCount() {
        return clampInt(get(ORBITAL_CLUSTER_BURST_COUNT), 1, 32);
    }

    public static int orbitalClusterBurstIntervalTicks() {
        return clampInt(get(ORBITAL_CLUSTER_BURST_INTERVAL_TICKS), 1, 200);
    }

    public static int orbitalClusterFirstBurstTicks() {
        return clampInt(get(ORBITAL_CLUSTER_FIRST_BURST_TICKS), 0, 200);
    }

    public static double orbitalClusterScatterMin() {
        return clampDouble(get(ORBITAL_CLUSTER_SCATTER_MIN), 0.0D, 64.0D);
    }

    public static double orbitalClusterScatterMax() {
        return clampDouble(get(ORBITAL_CLUSTER_SCATTER_MAX), 0.0D, 64.0D);
    }

    public static int orbitalShelterCooldownTicks() {
        return clampInt(get(ORBITAL_SHELTER_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalShelterDropHeight() {
        return clampDouble(get(ORBITAL_SHELTER_DROP_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalShelterFallTicks() {
        return clampInt(get(ORBITAL_SHELTER_FALL_TICKS), 0, 1200);
    }

    public static int orbitalShelterLifeTicks() {
        return clampInt(get(ORBITAL_SHELTER_LIFE_TICKS), 1, 72000);
    }

    public static double orbitalShelterHealAmount() {
        return clampDouble(get(ORBITAL_SHELTER_HEAL_AMOUNT), 0.0D, 200.0D);
    }

    public static int orbitalShelterHealIntervalTicks() {
        return clampInt(get(ORBITAL_SHELTER_HEAL_INTERVAL_TICKS), 1, 1200);
    }

    public static double orbitalShelterRadius() {
        return clampDouble(get(ORBITAL_SHELTER_RADIUS), 1.0D, 64.0D);
    }

    public static boolean orbitalShelterProtectAcidRain() {
        return get(ORBITAL_SHELTER_PROTECT_ACID_RAIN);
    }

    public static boolean orbitalShelterProtectSandstorm() {
        return get(ORBITAL_SHELTER_PROTECT_SANDSTORM);
    }

    public static boolean orbitalShelterProtectSolarStorm() {
        return get(ORBITAL_SHELTER_PROTECT_SOLAR_STORM);
    }

    public static boolean orbitalShelterProtectSuffocation() {
        return get(ORBITAL_SHELTER_PROTECT_SUFFOCATION);
    }

    public static int orbitalSupplyCooldownTicks() {
        return clampInt(get(ORBITAL_SUPPLY_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalSupplyDropHeight() {
        return clampDouble(get(ORBITAL_SUPPLY_DROP_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalSupplyFallTicks() {
        return clampInt(get(ORBITAL_SUPPLY_FALL_TICKS), 0, 1200);
    }

    public static int orbitalSupplyLifeTicks() {
        return clampInt(get(ORBITAL_SUPPLY_LIFE_TICKS), 1, 72000);
    }

    public static int orbitalSupplyOxygenTanks() {
        return clampInt(get(ORBITAL_SUPPLY_OXYGEN_TANKS), 0, 64);
    }

    public static int orbitalSupplyMartianStrawberries() {
        return clampInt(get(ORBITAL_SUPPLY_MARTIAN_STRAWBERRIES), 0, 64);
    }

    public static int orbitalSupplyAcidVegetables() {
        return clampInt(get(ORBITAL_SUPPLY_ACID_VEGETABLES), 0, 64);
    }

    public static int orbitalSupplyCloudAlgaeJellies() {
        return clampInt(get(ORBITAL_SUPPLY_CLOUD_ALGAE_JELLIES), 0, 64);
    }

    public static int orbitalSupplyIronIngots() {
        return clampInt(get(ORBITAL_SUPPLY_IRON_INGOTS), 0, 64);
    }

    public static int orbitalSupplyTitaniumIngots() {
        return clampInt(get(ORBITAL_SUPPLY_TITANIUM_INGOTS), 0, 64);
    }

    public static double orbitalSupplyScatterRadius() {
        return clampDouble(get(ORBITAL_SUPPLY_SCATTER_RADIUS), 0.0D, 8.0D);
    }

    public static int orbitalWeatherCooldownTicks() {
        return clampInt(get(ORBITAL_WEATHER_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalWeatherHoverHeight() {
        return clampDouble(get(ORBITAL_WEATHER_HOVER_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalWeatherLifeTicks() {
        return clampInt(get(ORBITAL_WEATHER_LIFE_TICKS), 1, 72000);
    }

    public static int orbitalWeatherClearTicks() {
        return clampInt(get(ORBITAL_WEATHER_CLEAR_TICKS), 0, 1000000);
    }

    public static double orbitalWeatherNotifyRadius() {
        return clampDouble(get(ORBITAL_WEATHER_NOTIFY_RADIUS), 1.0D, 256.0D);
    }

    public static int orbitalScannerCooldownTicks() {
        return clampInt(get(ORBITAL_SCANNER_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalScannerDropHeight() {
        return clampDouble(get(ORBITAL_SCANNER_DROP_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalScannerFallTicks() {
        return clampInt(get(ORBITAL_SCANNER_FALL_TICKS), 0, 1200);
    }

    public static int orbitalScannerLifeTicks() {
        return clampInt(get(ORBITAL_SCANNER_LIFE_TICKS), 1, 72000);
    }

    public static double orbitalScannerHorizontalRadius() {
        return clampDouble(get(ORBITAL_SCANNER_HORIZONTAL_RADIUS), 1.0D, 128.0D);
    }

    public static double orbitalScannerVerticalRange() {
        return clampDouble(get(ORBITAL_SCANNER_VERTICAL_RANGE), 1.0D, 128.0D);
    }

    public static int orbitalScannerGlowTicks() {
        return clampInt(get(ORBITAL_SCANNER_GLOW_TICKS), 1, 1200);
    }

    public static int orbitalScannerPingIntervalTicks() {
        return clampInt(get(ORBITAL_SCANNER_PING_INTERVAL_TICKS), 1, 1200);
    }

    public static double orbitalScannerNotifyRadius() {
        return clampDouble(get(ORBITAL_SCANNER_NOTIFY_RADIUS), 1.0D, 256.0D);
    }

    public static double orbitalScannerOreScanRadius() {
        return clampDouble(get(ORBITAL_SCANNER_ORE_SCAN_RADIUS), 4.0D, 48.0D);
    }

    public static double orbitalScannerOreScanVerticalRange() {
        return clampDouble(get(ORBITAL_SCANNER_ORE_SCAN_VERTICAL_RANGE), 4.0D, 128.0D);
    }

    public static int orbitalScannerOreVeinMinBlocks() {
        return clampInt(get(ORBITAL_SCANNER_ORE_VEIN_MIN_BLOCKS), 2, 64);
    }

    public static int orbitalScannerOreVeinMaxResults() {
        return clampInt(get(ORBITAL_SCANNER_ORE_VEIN_MAX_RESULTS), 1, 8);
    }

    public static double orbitalScannerRuinScanRadius() {
        return clampDouble(get(ORBITAL_SCANNER_RUIN_SCAN_RADIUS), 16.0D, 256.0D);
    }

    public static int orbitalScannerRuinMaxResults() {
        return clampInt(get(ORBITAL_SCANNER_RUIN_MAX_RESULTS), 1, 8);
    }

    public static int orbitalScannerSurveyIntervalTicks() {
        return clampInt(get(ORBITAL_SCANNER_SURVEY_INTERVAL_TICKS), 20, 72000);
    }

    public static double orbitalFlareLightRadius() {
        return clampDouble(get(ORBITAL_FLARE_LIGHT_RADIUS), 0.0D, 48.0D);
    }

    // ---------------------------------------------------------------- 轨道哨戒机枪

    public static int orbitalSentryCooldownTicks() {
        return clampInt(get(ORBITAL_SENTRY_COOLDOWN_TICKS), 0, 72000);
    }

    public static double orbitalSentryDropHeight() {
        return clampDouble(get(ORBITAL_SENTRY_DROP_HEIGHT), 0.0D, 256.0D);
    }

    public static int orbitalSentryFallTicks() {
        return clampInt(get(ORBITAL_SENTRY_FALL_TICKS), 0, 1200);
    }

    public static int orbitalSentryDeployTicks() {
        return clampInt(get(ORBITAL_SENTRY_DEPLOY_TICKS), 0, 1200);
    }

    public static int orbitalSentryLifeTicks() {
        return clampInt(get(ORBITAL_SENTRY_LIFE_TICKS), 1, 72000);
    }

    public static int orbitalSentryAmmo() {
        return clampInt(get(ORBITAL_SENTRY_AMMO), 1, 2000);
    }

    public static int orbitalSentryFireIntervalTicks() {
        return clampInt(get(ORBITAL_SENTRY_FIRE_INTERVAL_TICKS), 1, 200);
    }

    public static int orbitalSentryScanIntervalTicks() {
        return clampInt(get(ORBITAL_SENTRY_SCAN_INTERVAL_TICKS), 1, 200);
    }

    public static double orbitalSentryRange() {
        return clampDouble(get(ORBITAL_SENTRY_RANGE), 4.0D, 64.0D);
    }

    public static double orbitalSentryAttackDamage() {
        return clampDouble(get(ORBITAL_SENTRY_ATTACK_DAMAGE), 0.1D, 100.0D);
    }

    public static double orbitalSentryBossDamageMultiplier() {
        return clampDouble(get(ORBITAL_SENTRY_BOSS_DAMAGE_MULTIPLIER), 0.0D, 1.0D);
    }

    public static double orbitalSentryBossPriorityPenalty() {
        return clampDouble(get(ORBITAL_SENTRY_BOSS_PRIORITY_PENALTY), 0.0D, 64.0D);
    }

    public static int orbitalSentryMaxPerOwner() {
        return clampInt(get(ORBITAL_SENTRY_MAX_PER_OWNER), 1, 8);
    }

    public static int orbitalSentryMaxPerLevel() {
        return clampInt(get(ORBITAL_SENTRY_MAX_PER_LEVEL), 1, 32);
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
