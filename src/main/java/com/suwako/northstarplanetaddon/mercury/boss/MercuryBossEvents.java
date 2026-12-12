package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormData;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 水星 Boss 的世界侧事件。
 *
 * <h2>灼阳鱼王的刷新（设计案 5.4）</h2>
 * <p>只在<b>水星 + 太阳风暴生效</b>期间刷新，露天区域 Y +20～40，每次风暴最多 1 只。
 * 用小怪刷新器（SpawnPlacement）做不了这件事 —— 它不受天气控制；所以这里挂服务端 tick：</p>
 * <ol>
 *   <li>每 5 秒检查一次（{@code SCAN_INTERVAL}），风暴结束就清掉「本场已刷」标记；</li>
 *   <li>任意玩家 96 格内已有鱼王 → 本场不再刷；</li>
 *   <li>1/3 概率在随机玩家水平 24～40 格、Y +20～40 的空中生成 —— 这就是「风暴空域」遭遇。</li>
 * </ol>
 *
 * <h2>WP-4.2 的两处修正</h2>
 * <ul>
 *   <li><b>「本场已刷」标记搬进 {@link SolarStormData}</b>：原来它是本类的静态字段，
 *       服务器重启后静态字段清零而风暴状态是持久化的 —— 于是「每场风暴最多一只」变成了
 *       「每次重启最多一只」。现在两边同生命周期。</li>
 *   <li><b>生成前校验露天与完整碰撞箱</b>：原来只检查 {@code pos} 与 {@code pos.above()} 两格是空气，
 *       而鱼王的碰撞箱有 2 格多高、1.8 格宽 —— 一半身子卡进方块里的鱼王会被自己的碰撞推挤卡死，
 *       看上去像「刷出来就不动」。</li>
 * </ul>
 */
public final class MercuryBossEvents {

    private static final Logger LOGGER = LoggerFactory.getLogger("northstar_planet_addon.mercury.boss");

    /** 检查间隔：5 秒。 */
    private static final int SCAN_INTERVAL = 100;
    /** 与玩家水平距离范围。 */
    private static final double MIN_SPAWN_DISTANCE = 24.0D;
    private static final double MAX_SPAWN_DISTANCE = 40.0D;
    /** 露天高度偏移范围。 */
    private static final int MIN_HEIGHT_OFFSET = 20;
    private static final int MAX_HEIGHT_OFFSET = 40;
    /** 找到安全落点前最多重掷几次（每次重掷都换高度与水平偏移）。 */
    private static final int MAX_SPAWN_ATTEMPTS = 6;

    private static int scanCooldown;

    private MercuryBossEvents() {
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel mercury = server.getLevel(SolarStormManager.MERCURY);
        if (mercury == null) {
            return;
        }
        SolarStormData data = SolarStormManager.state(server);
        if (!data.isActive()) {
            // 风暴结束：清掉「本场已刷」，下一场重新计。停风暴时 SolarStormData#stop 已经清过，
            // 这里兜住「风暴自然到期」那条路径。
            data.setKingSpawned(false);
            return;
        }
        if (data.isKingSpawned()) {
            return;
        }
        if (--scanCooldown > 0) {
            return;
        }
        scanCooldown = SCAN_INTERVAL;
        trySpawnKing(mercury, data);
    }

    private static void trySpawnKing(ServerLevel mercury, SolarStormData data) {
        List<ServerPlayer> players = mercury.players();
        if (players.isEmpty()) {
            return;
        }
        for (ServerPlayer player : players) {
            if (!mercury.getEntitiesOfClass(BlazingSunfishKingEntity.class,
                    player.getBoundingBox().inflate(96.0D)).isEmpty()) {
                return;
            }
        }
        RandomSource random = mercury.getRandom();
        if (random.nextInt(3) != 0) {
            return;
        }

        ServerPlayer host = players.get(random.nextInt(players.size()));
        for (int attempt = 0; attempt < MAX_SPAWN_ATTEMPTS; attempt++) {
            if (spawnAtRandomAerialSpot(mercury, host, random)) {
                data.setKingSpawned(true);
                for (ServerPlayer player : players) {
                    player.displayClientMessage(Component.translatable(
                            "message.northstar_planet_addon.sunfish_king.appeared"), true);
                }
                return;
            }
        }
        LOGGER.debug("灼阳鱼王本次未找到露天且身体完全放得下的空域，下个检查周期重试。");
    }

    /**
     * 在宿主玩家周围的空域里找一个「露天 + 整只放得下」的位置并生成鱼王。
     *
     * @return 是否成功生成
     */
    private static boolean spawnAtRandomAerialSpot(ServerLevel mercury, ServerPlayer host, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double distance = MIN_SPAWN_DISTANCE + random.nextDouble() * (MAX_SPAWN_DISTANCE - MIN_SPAWN_DISTANCE);
        double x = host.getX() + Math.cos(angle) * distance;
        double z = host.getZ() + Math.sin(angle) * distance;
        int offset = MIN_HEIGHT_OFFSET + random.nextInt(MAX_HEIGHT_OFFSET - MIN_HEIGHT_OFFSET + 1);
        int y = Mth.clamp(host.blockPosition().getY() + offset,
                mercury.getMinBuildHeight() + 8, mercury.getMaxBuildHeight() - 8);
        BlockPos pos = BlockPos.containing(x, y, z);
        return spawnKing(mercury, pos, x, y, z, random);
    }

    /** 真正落地生成；校验露天与完整碰撞箱。 */
    private static boolean spawnKing(ServerLevel mercury, BlockPos pos, double x, double y, double z,
                                     RandomSource random) {
        if (!mercury.isEmptyBlock(pos) || !mercury.isEmptyBlock(pos.above())) {
            return false;
        }
        // 露天：它靠「风暴庇护」回血，落在洞穴里就永远吃不到风暴，机制直接失效。
        if (!mercury.canSeeSky(pos) || !mercury.canSeeSky(pos.above())) {
            return false;
        }

        BlazingSunfishKingEntity king = MNAEntityTypes.BLAZING_SUNFISH_KING.get().create(mercury);
        if (king == null) {
            return false;
        }
        king.moveTo(x, y, z, random.nextFloat() * 360.0F, 0.0F);
        // 完整碰撞箱校验：鱼王比 1×1 的两格空气大得多，卡进地形会被自己的碰撞推挤住。
        if (!mercury.noCollision(king)) {
            return false;
        }
        mercury.addFreshEntity(king);
        LOGGER.info("灼阳鱼王在太阳风暴中现身: {} {} {}", (int) x, y, (int) z);
        return true;
    }
}
