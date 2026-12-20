package com.suwako.northstarplanetaddon.industry.shuttle.integration;

import com.lightning.northstar.accessor.NorthstarLevel;
import com.lightning.northstar.block.tech.rocket_controls.RocketControlsBlock;
import com.lightning.northstar.block.tech.rocket_station.RocketStationActor;
import com.lightning.northstar.content.NorthstarItems;
import com.lightning.northstar.contraption.rocket.LaunchStatus;
import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.lightning.northstar.contraption.rocket.RocketDestination;
import com.lightning.northstar.contraption.rocket.packet.RocketDestinationPacket;
import com.lightning.northstar.planet.data.PlanetProperties;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleChunkLoader;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import net.createmod.catnip.platform.CatnipServices;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.tuple.MutablePair;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Northstar 火箭适配层 —— 业务代码与 Northstar 内部类之间唯一的桥。
 *
 * <p>审计结论（见 {@code docs/northstar_api_audit.md}）：</p>
 * <ul>
 *   <li>识别/读取燃料/计算需求/着陆状态全部有公开 API；</li>
 *   <li><b>无人发射没有公开入口</b>：{@code RocketContraptionEntity#control(...)} 需要一个
 *       距离 ≤ 8 格的 {@code Player}。本适配层复刻原生 1–7 步前置校验，只对三个
 *       {@code private} 成员做最小范围反射：{@code countdown}、{@code launchingPlayer}、
 *       {@code mountPassengers()}。真正的耗油仍由 Northstar 的
 *       {@code COUNTDOWN → ASCENDING} 原生转换触发，因此不存在“免费飞行”。</li>
 * </ul>
 */
public final class NorthstarRocketAdapter {

    /** 停靠检测盒的垂直半高（格）。水平半径走服务端配置。 */
    public static final int DOCK_BOX_HALF_HEIGHT = 64;

    /** 反射句柄，类加载时解析一次；失败只记录一次 WARN，随后发射请求会明确失败而不是静默降级。 */
    @Nullable
    private static final Field FIELD_COUNTDOWN;
    @Nullable
    private static final Field FIELD_LAUNCHING_PLAYER;
    @Nullable
    private static final Field FIELD_TRANSPORT_DELAY;
    @Nullable
    private static final Field FIELD_VELOCITY;
    @Nullable
    private static final Method METHOD_MOUNT_PASSENGERS;

    static {
        Field countdown = null;
        Field launchingPlayer = null;
        Field transportDelay = null;
        Field velocity = null;
        Method mountPassengers = null;
        try {
            countdown = RocketContraptionEntity.class.getDeclaredField("countdown");
            countdown.setAccessible(true);
            launchingPlayer = RocketContraptionEntity.class.getDeclaredField("launchingPlayer");
            launchingPlayer.setAccessible(true);
            transportDelay = RocketContraptionEntity.class.getDeclaredField("transportDelay");
            transportDelay.setAccessible(true);
            velocity = RocketContraptionEntity.class.getDeclaredField("velocity");
            velocity.setAccessible(true);
            mountPassengers = RocketContraptionEntity.class.getDeclaredMethod("mountPassengers");
            mountPassengers.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            IndustryModule.LOGGER.warn(
                    "[industry] 无法解析 RocketContraptionEntity 的倒计时/发射者字段，自动往返将无法发起无人发射。"
                            + "Northstar 版本可能与 0.6.5 不兼容：{}", exception.toString());
        }
        FIELD_COUNTDOWN = countdown;
        FIELD_LAUNCHING_PLAYER = launchingPlayer;
        FIELD_TRANSPORT_DELAY = transportDelay;
        FIELD_VELOCITY = velocity;
        METHOD_MOUNT_PASSENGERS = mountPassengers;
    }

    private NorthstarRocketAdapter() {
    }

    public static boolean launchSupportAvailable() {
        return FIELD_COUNTDOWN != null && FIELD_LAUNCHING_PLAYER != null && METHOD_MOUNT_PASSENGERS != null;
    }

    // ------------------------------------------------------------------ 查找与判定

    /** 跨已加载维度按 UUID 查找火箭。不加载区块、不扫整个世界。 */
    @Nullable
    public static RocketContraptionEntity findByUuid(MinecraftServer server, @Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof RocketContraptionEntity rocket && !rocket.isRemoved()) {
                return rocket;
            }
        }
        return null;
    }

    /**
     * 在端点加注接口附近的固定检测盒里找“已着陆”的火箭。
     * 只查询该盒内实体，不做无限半径搜索。
     */
    public static List<RocketContraptionEntity> findLandedNear(ServerLevel level, BlockPos center, int radius) {
        AABB box = new AABB(
                center.getX() - radius, center.getY() - DOCK_BOX_HALF_HEIGHT, center.getZ() - radius,
                center.getX() + radius + 1, center.getY() + DOCK_BOX_HALF_HEIGHT + 1, center.getZ() + radius + 1
        );
        List<RocketContraptionEntity> result = new ArrayList<>();
        for (RocketContraptionEntity rocket : level.getEntitiesOfClass(RocketContraptionEntity.class, box)) {
            if (isLanded(rocket)) {
                result.add(rocket);
            }
        }
        return result;
    }

    public static boolean isLanded(@Nullable Entity entity) {
        return entity instanceof RocketContraptionEntity rocket && rocket.getStatus() == LaunchStatus.WAITING;
    }

    /** 火箭是否处于端点检测盒内。 */
    public static boolean isWithinDockBox(Vec3 position, GlobalPos endpoint, int radius) {
        BlockPos center = endpoint.pos();
        double dx = position.x - (center.getX() + 0.5D);
        double dz = position.z - (center.getZ() + 0.5D);
        double dy = position.y - (center.getY() + 0.5D);
        return Math.abs(dx) <= radius + 1.0D
                && Math.abs(dz) <= radius + 1.0D
                && Math.abs(dy) <= DOCK_BOX_HALF_HEIGHT;
    }

    public static boolean isWithinDockBox(Entity entity, GlobalPos endpoint, int radius) {
        return entity.level().dimension().equals(endpoint.dimension())
                && isWithinDockBox(entity.position(), endpoint, radius);
    }

    /** 维度能否作为 Northstar 航段端点（存在 + 能解析出星球与维度数据）。 */
    @Nullable
    public static ServerLevel resolveEndpointLevel(MinecraftServer server, @Nullable GlobalPos endpoint) {
        if (endpoint == null) {
            return null;
        }
        ServerLevel level = server.getLevel(endpoint.dimension());
        if (level == null) {
            return null;
        }
        if (((NorthstarLevel) level).northstar$planet() == null) {
            return null;
        }
        return level;
    }

    public static boolean hasAutoLander(RocketContraption contraption) {
        return contraption.hasAutoLander;
    }

    /**
     * 火箭是否带 Rocket Controls。
     *
     * <p><b>不要用 {@code contraption.hasControls}</b>：Northstar 0.6.5 只在组装时的
     * {@code capture()} 里把它置 true，<b>既不写入 NBT 也不读取</b>
     * （{@code writeNBT}/{@code readNBT} 里没有 HasControls）。所以火箭一旦跨维度或世界重载，
     * 这个字段就永久变回 false —— 用它判断会导致“手动能发射、自动永远被拒绝”。
     * 这里改为直接扫 contraption 的方块。</p>
     */
    public static boolean hasControls(RocketContraption contraption) {
        for (var info : contraption.getBlocks().values()) {
            if (info.state().getBlock() instanceof RocketControlsBlock) {
                return true;
            }
        }
        return false;
    }

    /**
     * 强制/释放端点区块（{@code radiusChunks} 半径内的正方形区域）。
     *
     * <p>自动往返要在无人值守时也能跑，就必须保证端点区块处于加载状态：
     * 火箭只有在区块加载时才会下降着陆，本模组也只有在区块加载时才能检测到站。
     * 这是可配置项（{@code refueling.loadEndpointChunks}），关掉后行为回到“区块不加载就暂停”。</p>
     *
     * <p>票据走 NeoForge 的 {@code TicketController}（见
     * {@link com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleChunkLoader}），
     * owner = 航线控制器坐标，因此多条航线各自拥有独立的强加载集合，互不覆盖。</p>
     *
     * @param ownerPos 票据 owner（航线控制器坐标）；为 {@code null} 时不做任何事
     */
    public static void applyEndpointChunkLoading(MinecraftServer server, @Nullable GlobalPos endpoint,
                                                 int radiusChunks, @Nullable BlockPos ownerPos, boolean forced) {
        if (ownerPos == null) {
            return;
        }
        ShuttleChunkLoader.setEndpointForced(server, endpoint, radiusChunks, ownerPos, forced);
    }

    /**
     * 只强制加载某个坐标所在的<b>单个</b>区块（装卸平台 / 控制器用）。
     *
     * <p>与端点不同，平台是一台机器：它只要自己那一格能 tick 就能工作，
     * 不需要把 3×3 区块都占住。</p>
     */
    public static void applyPlatformChunkLoading(MinecraftServer server, @Nullable GlobalPos pos,
                                                 @Nullable BlockPos ownerPos, boolean forced) {
        if (ownerPos == null) {
            return;
        }
        ShuttleChunkLoader.setChunkForced(server, pos, ownerPos, forced);
    }

    /** 收集某个水平范围内已组装的火箭（只查一个盒子，不做全维度扫描）。 */
    public static List<RocketContraptionEntity> collectNear(ServerLevel level, BlockPos center, double radius) {
        AABB box = new AABB(center).inflate(radius);
        List<RocketContraptionEntity> result = new ArrayList<>();
        for (RocketContraptionEntity rocket : level.getEntitiesOfClass(RocketContraptionEntity.class, box)) {
            if (!rocket.isRemoved()) {
                result.add(rocket);
            }
        }
        return result;
    }

    /**
     * 结构/组件层面的“这艘火箭能不能跑这条航线”。
     *
     * <p>不含燃料（燃料随轨道距离变化，由发射前预检单独判定）。端点还没配齐时
     * （{@code from}/{@code to} 为 null）只检查与航段无关的部分：控制台、自动着陆器、星球维度。</p>
     *
     * @return {@link ShuttleError#NONE} 表示可用
     */
    public static ShuttleError evaluateUsability(RocketContraptionEntity rocket,
                                                 @Nullable ServerLevel from, @Nullable ServerLevel to) {
        if (!(rocket.level() instanceof ServerLevel currentLevel)) {
            return ShuttleError.UNEXPECTED_ROCKET_STATE;
        }
        if (((NorthstarLevel) currentLevel).northstar$planet() == null) {
            return ShuttleError.DESTINATION_INVALID;
        }

        RocketContraption contraption = rocket.getContraption();
        if (!hasControls(contraption)) {
            return ShuttleError.LAUNCH_REJECTED;
        }
        if (!contraption.hasAutoLander) {
            return ShuttleError.AUTO_LANDER_MISSING;
        }
        if (from == null || to == null) {
            return ShuttleError.NONE;
        }
        if (((NorthstarLevel) from).northstar$planet() == null
                || ((NorthstarLevel) to).northstar$planet() == null) {
            return ShuttleError.DESTINATION_INVALID;
        }

        var planetFrom = ((NorthstarLevel) from).northstar$planet();
        var planetTo = ((NorthstarLevel) to).northstar$planet();

        if (!contraption.hasInterplanetaryNavigator
                && PlanetProperties.isInterplanetary(planetFrom, planetTo)) {
            return ShuttleError.NAVIGATION_NOT_READY;
        }

        int requiredThrusters = contraption.calculateRequiredThrusters(
                Math.max(((NorthstarLevel) from).northstar$gravity(), ((NorthstarLevel) to).northstar$gravity()));
        if (contraption.thrusterCount < requiredThrusters) {
            return ShuttleError.THRUSTERS_INSUFFICIENT;
        }

        float requiredShielding = contraption.calculateRequiredHeatShielding(
                ((NorthstarLevel) from).northstar$dimension(), ((NorthstarLevel) to).northstar$dimension());
        if (contraption.heatShielding < requiredShielding) {
            return ShuttleError.HEAT_SHIELDING_INSUFFICIENT;
        }

        return ShuttleError.NONE;
    }

    // ------------------------------------------------------------------ 发射

    /**
     * 发射结果。{@code error == NONE} 表示已成功启动 Northstar 原生倒计时。
     */
    public record LaunchOutcome(boolean success, ShuttleError error, String detail) {

        public static LaunchOutcome ok() {
            return new LaunchOutcome(true, ShuttleError.NONE, "");
        }

        public static LaunchOutcome fail(ShuttleError error, String detail) {
            return new LaunchOutcome(false, error, detail);
        }
    }

    /**
     * 通过 Northstar 原生状态机发起无人发射。
     *
     * <p>步骤与 {@code RocketContraptionEntity#control} 的 WAITING + 空格分支严格对应：
     * 目的地校验 → 维度存在 → 同坐标拒绝 → 原生发射条件 → 记录 origin → 设置倒计时 → COUNTDOWN。
     * 唯一被省略的是“玩家距离”与“按键按下沿”，因为那是操作入口的限制，不是飞行逻辑。</p>
     *
     * <p>必须传入已经写入 {@code contraption.destination} 的目标，见调用方。</p>
     */
    public static LaunchOutcome requestNativeLaunch(RocketContraptionEntity rocket, GlobalPos target) {
        if (!launchSupportAvailable()) {
            return LaunchOutcome.fail(ShuttleError.LAUNCH_REJECTED,
                    "Northstar launch internals not accessible (reflection unavailable)");
        }
        if (!(rocket.level() instanceof ServerLevel originLevel)) {
            return LaunchOutcome.fail(ShuttleError.LAUNCH_REJECTED, "rocket is not in a server level");
        }
        if (!isLanded(rocket)) {
            return LaunchOutcome.fail(ShuttleError.ROCKET_NOT_LANDED,
                    "rocket status is " + rocket.getStatus());
        }

        RocketContraption contraption = rocket.getContraption();
        if (!hasControls(contraption)) {
            return LaunchOutcome.fail(ShuttleError.LAUNCH_REJECTED, "rocket has no controls block");
        }

        ResourceKey<Level> dimKey = target.dimension();
        ServerLevel destinationLevel = originLevel.getServer().getLevel(dimKey);
        if (destinationLevel == null) {
            return LaunchOutcome.fail(ShuttleError.DESTINATION_INVALID, "destination level missing: " + dimKey.location());
        }

        RocketDestination destination = new RocketDestination(dimKey.location(), target.pos(), null);
        contraption.destination = destination;

        // 原生同坐标拒绝：同维度且锚点 XZ 与当前 XZ 一致时不允许起飞。
        if (dimKey.equals(originLevel.dimension())
                && target.pos().atY(0).equals(new BlockPos(rocket.getBlockX(), 0, rocket.getBlockZ()))) {
            return LaunchOutcome.fail(ShuttleError.DESTINATION_INVALID, "destination equals current position");
        }

        if (!contraption.isClearForLaunch(originLevel, destinationLevel)) {
            return LaunchOutcome.fail(ShuttleError.LAUNCH_REJECTED,
                    "isClearForLaunch returned false: " + describeClearForLaunch(contraption, originLevel, destinationLevel));
        }

        contraption.origin = new RocketDestination(originLevel.dimension().location(), rocket.blockPosition(), null);

        try {
            // 与原生一致：把包围盒内的实体塞进座位（无人时自然什么都不做）。
            METHOD_MOUNT_PASSENGERS.invoke(rocket);
            FIELD_LAUNCHING_PLAYER.set(rocket, null);
            FIELD_COUNTDOWN.setInt(rocket, RocketContraptionEntity.LAUNCH_COUNTDOWN_TICKS + 1);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            IndustryModule.LOGGER.error("[industry] 设置 Northstar 发射倒计时失败：{}", exception.toString());
            return LaunchOutcome.fail(ShuttleError.LAUNCH_REJECTED, exception.toString());
        }

        rocket.setStatus(LaunchStatus.COUNTDOWN);

        // 把目的地同步给追踪该火箭的客户端，让火箭站界面与航点标记保持一致。
        try {
            CatnipServices.NETWORK.sendToClientsTrackingEntity(rocket, new RocketDestinationPacket(rocket.getId(), destination));
        } catch (RuntimeException exception) {
            IndustryModule.LOGGER.warn("[industry] 同步火箭目的地到客户端失败（不影响服务端飞行）：{}", exception.toString());
        }

        IndustryModule.LOGGER.info("[industry] 已向 Northstar 发起无人发射：火箭 {} → {} @ {}（倒计时 {} tick）",
                rocket.getUUID(), dimKey.location(), target.pos(), RocketContraptionEntity.LAUNCH_COUNTDOWN_TICKS + 1);
        return LaunchOutcome.ok();
    }

    /** 发射前把火箭目的地写进去（客户端界面/航点标记也能提前看到）。 */
    public static void primeDestination(RocketContraptionEntity rocket, GlobalPos target) {
        rocket.getContraption().destination = new RocketDestination(target.dimension().location(), target.pos(), null);
    }

    /**
     * 把火箭重置回安全的地面静止态（{@link LaunchStatus#WAITING}、清零倒计时/传送延迟/速度）。
     * 用于快照恢复，避免从飞行中拍下的快照还原出一艘在地面倒计时或直接升空的火箭。
     */
    public static void resetFlightState(RocketContraptionEntity rocket) {
        rocket.setStatus(LaunchStatus.WAITING);
        try {
            if (FIELD_COUNTDOWN != null) {
                FIELD_COUNTDOWN.setInt(rocket, -1);
            }
            if (FIELD_LAUNCHING_PLAYER != null) {
                FIELD_LAUNCHING_PLAYER.set(rocket, null);
            }
            if (FIELD_TRANSPORT_DELAY != null) {
                FIELD_TRANSPORT_DELAY.setInt(rocket, 0);
            }
            if (FIELD_VELOCITY != null) {
                FIELD_VELOCITY.setFloat(rocket, 0.0F);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            IndustryModule.LOGGER.warn("[industry] 重置火箭飞行字段失败（已设为 WAITING）：{}", exception.toString());
        }
    }

    /**
     * 清掉火箭站容器里的“返程票 / return ticket”。
     *
     * <p>Northstar 在每次着陆时会给火箭站的槽位塞一张返程票（槽位满了就丢到地上）。
     * 自动往返用不到它（目的地由本模组直接写进 {@code contraption.destination}），
     * 所以起飞前与落地后各清一次，避免它占着火箭站的槽位、掉一地或在界面里造成误导。</p>
     *
     * @return 清掉的张数
     */
    public static int clearReturnTickets(RocketContraption contraption) {
        MutablePair<StructureTemplate.StructureBlockInfo, MovementContext> actor =
                contraption.getActorAt(BlockPos.ZERO);
        if (actor == null) {
            return 0;
        }
        SimpleContainer container = RocketStationActor.get(actor.right).container;
        int removed = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (NorthstarItems.RETURN_TICKET.isIn(container.getItem(slot))) {
                container.setItem(slot, ItemStack.EMPTY);
                removed++;
            }
        }
        return removed;
    }

    /**
     * 把 {@code isClearForLaunch()} 的四项条件展开成一行诊断，写进错误日志。
     * 用户端看到的是 {@code LAUNCH_REJECTED}，日志里能看到到底是哪一项不满足。
     */
    public static String describeClearForLaunch(RocketContraption contraption, ServerLevel from, ServerLevel to) {
        var planetFrom = ((NorthstarLevel) from).northstar$planet();
        var planetTo = ((NorthstarLevel) to).northstar$planet();
        var dimensionFrom = ((NorthstarLevel) from).northstar$dimension();
        var dimensionTo = ((NorthstarLevel) to).northstar$dimension();

        StringBuilder builder = new StringBuilder();
        builder.append("planet=").append(planetFrom != null && planetTo != null);

        if (planetFrom != null && planetTo != null) {
            float required = contraption.calculateRequiredFuel(planetFrom, dimensionFrom, planetTo, dimensionTo).total();
            float available = contraption.calculateAvailableFuel();
            builder.append(", fuel=").append(String.format(java.util.Locale.ROOT, "%.1f/%.1f", available, required));
            builder.append(available >= required || contraption.infiniteFuel ? " ok" : " SHORT");
        }

        int requiredThrusters = contraption.calculateRequiredThrusters(
                Math.max(((NorthstarLevel) from).northstar$gravity(), ((NorthstarLevel) to).northstar$gravity()));
        builder.append(", thrusters=").append(contraption.thrusterCount).append('/').append(requiredThrusters);
        builder.append(contraption.thrusterCount >= requiredThrusters ? " ok" : " SHORT");

        float requiredShielding = contraption.calculateRequiredHeatShielding(dimensionFrom, dimensionTo);
        builder.append(", shielding=").append(String.format(java.util.Locale.ROOT, "%.1f/%.1f",
                contraption.heatShielding, requiredShielding));
        builder.append(contraption.heatShielding >= requiredShielding ? " ok" : " SHORT");

        boolean interplanetary = planetFrom != null && planetTo != null
                && PlanetProperties.isInterplanetary(planetFrom, planetTo);
        builder.append(", navigator=").append(contraption.hasInterplanetaryNavigator).append('/').append(interplanetary);
        builder.append(!interplanetary || contraption.hasInterplanetaryNavigator ? " ok" : " SHORT");

        return builder.toString();
    }

    /** 传输速率上限（mB/t），来自服务端配置。 */
    public static int transferRate() {
        return IndustryConfig.transferRateMbPerTick();
    }
}
