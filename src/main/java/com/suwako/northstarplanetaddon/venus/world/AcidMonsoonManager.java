package com.suwako.northstarplanetaddon.venus.world;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.network.AcidMonsoonPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/**
 * 金星硫酸季风（WP-6.4）：服务端权威的天气状态机。
 *
 * <h2>为什么不能再用 {@code level.isRainingAt()}</h2>
 * <p>{@code northstar:venus} 与 {@code northstar_planet_addon:venus_clouds} 都是
 * <b>非主世界维度</b>，它们的 {@code serverLevelData} 是 {@code DerivedLevelData}，
 * 其中 {@code isRaining/setRaining} 是空实现或直接代理主世界 —— 在金星调用
 * {@code setWeatherParameters} 等于什么都没做，而 {@code isRainingAt} 永远返回 false。
 * 这意味着旧实现里「酸雨腐蚀累积」这条线在金星上<b>从未生效过</b>（见
 * {@code PlayerEvents.isAcidExposed} 的旧注释）。</p>
 *
 * <h2>现在的模型</h2>
 * <ul>
 *   <li>状态存在 {@link VenusWorldState}（主世界 SavedData），跨重启延续；</li>
 *   <li>自然发生：金星任一维度有玩家时，每 {@value #ROLL_INTERVAL} tick 掷一次骰子
 *       （命中率 1/{@value #ROLL_ODDS}），持续 3~6 分钟，结束后冷却 2 分钟；</li>
 *   <li>同步：开始 / 结束 / 每 20 tick 广播一次 {@link AcidMonsoonPayload}，
 *       客户端「雾效 / 气压计倒计时」都读这份数据；</li>
 *   <li>{@code PhosphorosConfig.MONSOON_INTERVAL_DAYS} 仍然生效：自然掷骰的最短间隔
 *       被钳到「上一次季风结束 + 该配置的天数」，让配置项名副其实。</li>
 * </ul>
 *
 * <p>本类只在服务端调用；客户端读 {@code network.ClientMonsoonCache}。</p>
 */
public final class AcidMonsoonManager {

    public static final ResourceLocation VENUS_SURFACE = ResourceLocation.fromNamespaceAndPath("northstar", "venus");
    public static final ResourceKey<Level> VENUS_SURFACE_KEY = ResourceKey.create(Registries.DIMENSION, VENUS_SURFACE);
    public static final ResourceKey<Level> VENUS_CLOUDS_KEY =
            ResourceKey.create(Registries.DIMENSION, VenusModule.VENUS_CLOUDS);

    /** 季风持续时长（tick）：3~6 分钟。 */
    private static final int MIN_DURATION = 3600;
    private static final int MAX_DURATION = 7200;
    /** 掷骰间隔（tick）。 */
    private static final int ROLL_INTERVAL = 200;
    /** 每次掷骰的命中率倒数。 */
    private static final int ROLL_ODDS = 60;
    /** 一场结束后的强制冷却（tick，2 分钟）。 */
    private static final int COOLDOWN_TICKS = 2400;
    /** 一天 = 24000 tick。 */
    private static final long TICKS_PER_DAY = 24000L;

    private AcidMonsoonManager() {
    }

    // ------------------------------------------------------------------ 查询

    public static boolean isVenusDimension(Level level) {
        ResourceLocation dimension = level.dimension().location();
        return dimension.equals(VENUS_SURFACE) || dimension.equals(VenusModule.VENUS_CLOUDS);
    }

    /** 该维度当前是否处于酸雨季风（服务端权威；客户端请读 {@code ClientMonsoonCache}）。 */
    public static boolean isActive(Level level) {
        if (!isVenusDimension(level) || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        return VenusWorldState.get(serverLevel).monsoonEndGameTime() > serverLevel.getGameTime();
    }

    public static int remainingTicks(ServerLevel level) {
        long end = VenusWorldState.get(level).monsoonEndGameTime();
        return (int) Math.max(0L, end - level.getGameTime());
    }

    /** 距离下一次季风还有几天（气压计用；0 = 正在下，或随时可能下）。 */
    public static int daysToNextMonsoon(ServerLevel level) {
        if (isActive(level)) {
            return 0;
        }
        long next = VenusWorldState.get(level).nextMonsoonRollGameTime();
        long delta = Math.max(0L, next - level.getGameTime());
        return (int) Math.ceil(delta / (double) TICKS_PER_DAY);
    }

    /** 服务端某处是否正在下酸雨（替代永不成立的 {@code level.isRainingAt}）。 */
    public static boolean isAcidRaining(Level level) {
        return PhosphorosConfig.ENABLE_ACID_RAIN.get() && isActive(level);
    }

    /**
     * 立刻结束一场进行中的硫酸季风（轨道气象干预弹等外部干预用）。
     *
     * <p>与自然结束走同一口径：清空 {@code monsoonEnd}、把自然掷骰的最早时间推到
     * 「现在 + 强制冷却 + 配置的间隔天数」，并广播「无季风」状态、通知玩家。</p>
     *
     * @return 是否确实终止了一场进行中的季风；不在金星维度或当前没有季风时返回 {@code false}
     */
    public static boolean stop(ServerLevel level) {
        if (!isVenusDimension(level)) {
            return false;
        }
        MinecraftServer server = level.getServer();
        ServerLevel surface = surfaceLevel(server);
        ServerLevel clouds = cloudsLevel(server);
        ServerLevel reference = surface != null ? surface : clouds;
        if (reference == null) {
            return false;
        }
        VenusWorldState state = VenusWorldState.get(reference);
        long now = reference.getGameTime();
        if (state.monsoonEndGameTime() <= now) {
            return false;
        }
        state.setMonsoonEndGameTime(0L);
        long configured = Math.max(1, PhosphorosConfig.MONSOON_INTERVAL_DAYS.get()) * TICKS_PER_DAY;
        state.setNextMonsoonRollGameTime(now + COOLDOWN_TICKS + configured);
        broadcast(surface, clouds, false, 0);
        announce(surface, clouds, false);
        VenusModule.LOGGER.info("[venus] 硫酸季风被提前终止（外部干预）");
        return true;
    }

    @Nullable
    public static ServerLevel surfaceLevel(MinecraftServer server) {
        return server.getLevel(VENUS_SURFACE_KEY);
    }

    @Nullable
    public static ServerLevel cloudsLevel(MinecraftServer server) {
        return server.getLevel(VENUS_CLOUDS_KEY);
    }

    // ------------------------------------------------------------------ tick / 同步

    /** 注册进游戏总线：{@code NeoForge.EVENT_BUS.addListener(AcidMonsoonManager::onServerTick)}。 */
    public static void onServerTick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    public static void tick(MinecraftServer server) {
        ServerLevel surface = surfaceLevel(server);
        ServerLevel clouds = cloudsLevel(server);
        ServerLevel reference = surface != null ? surface : clouds;
        if (reference == null) {
            return;
        }
        VenusWorldState state = VenusWorldState.get(reference);
        long now = reference.getGameTime();

        if (state.monsoonEndGameTime() > now) {
            // 进行中：每秒对一次表（覆盖中途登录，也让客户端倒计时平滑）
            if (now % 20L == 0L) {
                broadcast(surface, clouds, true, state.monsoonEndGameTime() - now);
            }
            return;
        }
        if (state.monsoonEndGameTime() != 0L) {
            // 刚结束
            //
            // WP-9（9.1.7）：这里原来写的是 `now + COOLDOWN_TICKS`，把
            // `MONSOON_INTERVAL_DAYS` 天数间隔直接覆写成 0 —— 配置项只在「开始」那一支生效过一次，
            // 一场季风结束后配置就再也不起作用。现在结束与开始用同一个口径。
            state.setMonsoonEndGameTime(0L);
            long configured = Math.max(1, PhosphorosConfig.MONSOON_INTERVAL_DAYS.get()) * TICKS_PER_DAY;
            state.setNextMonsoonRollGameTime(now + COOLDOWN_TICKS + configured);
            broadcast(surface, clouds, false, 0);
            announce(surface, clouds, false);
            return;
        }

        boolean anyPlayer = (surface != null && !surface.players().isEmpty())
                || (clouds != null && !clouds.players().isEmpty());
        if (!anyPlayer) {
            return;
        }
        if (now < state.nextMonsoonRollGameTime() || now % ROLL_INTERVAL != 0L) {
            return;
        }
        if (reference.random.nextInt(ROLL_ODDS) != 0) {
            return;
        }
        int span = MAX_DURATION - MIN_DURATION;
        int duration = MIN_DURATION + reference.random.nextInt(span + 1);
        state.setMonsoonEndGameTime(now + duration);
        // 下一次自然掷骰最早在本场结束后 + 冷却 + 配置的天数
        long configured = Math.max(1, PhosphorosConfig.MONSOON_INTERVAL_DAYS.get()) * TICKS_PER_DAY;
        state.setNextMonsoonRollGameTime(now + duration + COOLDOWN_TICKS + configured);
        VenusModule.LOGGER.info("[venus] 硫酸季风开始：{} tick", duration);
        broadcast(surface, clouds, true, duration);
        announce(surface, clouds, true);
    }

    private static void broadcast(@Nullable ServerLevel surface, @Nullable ServerLevel clouds,
                                  boolean active, long remaining) {
        if (surface != null) {
            PacketDistributor.sendToPlayersInDimension(surface,
                    new AcidMonsoonPayload(active, (int) remaining, daysToNextMonsoonInternal(surface, active, remaining)));
        }
        if (clouds != null) {
            PacketDistributor.sendToPlayersInDimension(clouds,
                    new AcidMonsoonPayload(active, (int) remaining, daysToNextMonsoonInternal(clouds, active, remaining)));
        }
    }

    private static int daysToNextMonsoonInternal(ServerLevel level, boolean active, long remaining) {
        if (active) {
            return 0;
        }
        long next = VenusWorldState.get(level).nextMonsoonRollGameTime();
        long delta = Math.max(0L, next - level.getGameTime());
        return (int) Math.ceil(delta / (double) TICKS_PER_DAY);
    }

    private static void announce(@Nullable ServerLevel surface, @Nullable ServerLevel clouds, boolean starting) {
        Component message = Component.translatable(starting
                        ? "message.northstar_planet_addon.monsoon.start"
                        : "message.northstar_planet_addon.monsoon.end")
                .withStyle(starting ? ChatFormatting.GOLD : ChatFormatting.GRAY);
        for (ServerLevel level : new ServerLevel[]{surface, clouds}) {
            if (level == null) {
                continue;
            }
            for (ServerPlayer player : level.players()) {
                player.displayClientMessage(message, true);
            }
        }
    }

    /** 玩家登录 / 跨维度时单独补发一份当前状态。 */
    public static void syncTo(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!isVenusDimension(level)) {
            // WP-9（9.1.7）：离开金星（回主世界 / 去月球）必须显式下发一次「无季风」，
            // 否则客户端缓存会一直挂着最后一次收到的金星天气，HUD 在别的星球继续显示季风倒计时。
            PacketDistributor.sendToPlayer(player, new AcidMonsoonPayload(false, 0, 0));
            return;
        }
        int remaining = remainingTicks(level);
        PacketDistributor.sendToPlayer(player,
                new AcidMonsoonPayload(remaining > 0, remaining, daysToNextMonsoon(level)));
    }
}
