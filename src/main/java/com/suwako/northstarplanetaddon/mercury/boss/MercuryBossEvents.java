package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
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
 *   <li>每 5 秒检查一次（{@code SCAN_INTERVAL}），风暴结束就重置「本场已刷」标记；</li>
 *   <li>任意玩家 96 格内已有鱼王 → 本场不再刷；</li>
 *   <li>1/3 概率在随机玩家水平 24～40 格、Y +20～40 的空中生成 —— 这就是「风暴空域」遭遇。</li>
 * </ol>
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

    private static int scanCooldown;
    private static boolean kingSpawnedThisStorm;

    private MercuryBossEvents() {
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel mercury = server.getLevel(SolarStormManager.MERCURY);
        if (mercury == null) {
            return;
        }
        if (!SolarStormManager.state(server).isActive()) {
            kingSpawnedThisStorm = false;
            return;
        }
        if (kingSpawnedThisStorm) {
            return;
        }
        if (--scanCooldown > 0) {
            return;
        }
        scanCooldown = SCAN_INTERVAL;
        trySpawnKing(mercury);
    }

    private static void trySpawnKing(ServerLevel mercury) {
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
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double distance = MIN_SPAWN_DISTANCE + random.nextDouble() * (MAX_SPAWN_DISTANCE - MIN_SPAWN_DISTANCE);
        double x = host.getX() + Math.cos(angle) * distance;
        double z = host.getZ() + Math.sin(angle) * distance;
        int offset = MIN_HEIGHT_OFFSET + random.nextInt(MAX_HEIGHT_OFFSET - MIN_HEIGHT_OFFSET + 1);
        int y = Mth.clamp(host.blockPosition().getY() + offset,
                mercury.getMinBuildHeight() + 8, mercury.getMaxBuildHeight() - 8);
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!mercury.isEmptyBlock(pos) || !mercury.isEmptyBlock(pos.above())) {
            return;
        }

        BlazingSunfishKingEntity king = MNAEntityTypes.BLAZING_SUNFISH_KING.get().create(mercury);
        if (king == null) {
            return;
        }
        king.moveTo(x, y, z, random.nextFloat() * 360.0F, 0.0F);
        mercury.addFreshEntity(king);
        kingSpawnedThisStorm = true;
        LOGGER.info("灼阳鱼王在太阳风暴中现身: {} {} {}", (int) x, y, (int) z);
        for (ServerPlayer player : players) {
            player.displayClientMessage(Component.translatable(
                    "message.northstar_planet_addon.sunfish_king.appeared"), true);
        }
    }
}
