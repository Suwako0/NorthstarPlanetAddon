package com.suwako.northstarplanetaddon.venus.fx;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 技能特效分发层（Boss 技能共用）。
 *
 * <h2>为什么需要它</h2>
 * <p>原版 {@code ServerLevel#sendParticles(option, x, y, z, count, dx, dy, dz, speed)} 内部固定
 * {@code force = false}：</p>
 * <ul>
 *   <li><b>服务端</b>只把粒子包发给 32 格内的玩家（{@code ServerLevel.java:1282}，
 *       {@code closerToCenterThan(pos, force ? 512.0 : 32.0)}）；</li>
 *   <li><b>客户端</b> {@code LevelRenderer.addParticleInternal} 在
 *       {@code camera.distanceToSqr(...) > 1024}（= 32 格）或视频设置粒子为 MINIMAL 时
 *       <b>直接丢弃</b>（{@code LevelRenderer.java:2668-2675}）。</li>
 * </ul>
 * <p>Boss 战普遍发生在 25–40 格，两端都在门限上 —— 这就是“技能特效根本看不见”的根因，
 * 和粒子好不好看无关。本类走 {@code force} 通道（512 格分发 + 客户端跳过限制），
 * 并把一次性爆发摊到多 tick，<b>不改变粒子类型、不改变任何判定</b>。</p>
 *
 * <h2>使用约定</h2>
 * <ul>
 *   <li>只在服务端调用（Boss 的 AI / 伤害结算里）；</li>
 *   <li>有每 tick 全局预算 {@link #MAX_PARTICLES_PER_TICK}，超出的直接丢弃而不是卡主线程；</li>
 *   <li>{@code force} 通道会发给 512 格内所有玩家（含不在战斗的人），
 *       所以只用于技能，不要用于每 tick 的环境氛围粒子。</li>
 * </ul>
 */
public final class SkillFx {

    /** 每个服务端 tick 的全体技能粒子预算。超过就丢弃，避免 force 通道被滥用拖垮网络。 */
    public static final int MAX_PARTICLES_PER_TICK = 900;
    /** 多 tick 排程队列上限（异常情况下不无限增长）。 */
    private static final int MAX_QUEUED_TASKS = 4096;
    /** force 通道的分发半径，与 {@code ServerLevel.sendParticles(player, ..., true, ...)} 一致。 */
    private static final double BROADCAST_RANGE = 512.0D;

    private record Task(ServerLevel level, long dueTick, Runnable action) {
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static long serverTick;
    private static int emittedThisTick;
    private static int droppedThisTick;

    // ================================================================== 单次分发

    /**
     * 走 force 通道把一次粒子爆发发给半径内所有玩家：服务端 512 格分发，
     * 客户端 {@code force = true} 因而跳过 32 格距离与 MINIMAL 过滤。
     */
    public static void broadcast(ServerLevel level, ParticleOptions option, double x, double y, double z,
                                 int count, double dx, double dy, double dz, double speed) {
        if (level == null || option == null || count <= 0) {
            return;
        }
        if (emittedThisTick >= MAX_PARTICLES_PER_TICK) {
            droppedThisTick += count;
            return;
        }
        emittedThisTick += count;
        if (level.players().isEmpty()) {
            return;
        }
        Vec3 pos = new Vec3(x, y, z);
        for (ServerPlayer player : level.players()) {
            if (player.level() != level) {
                continue;
            }
            if (!player.blockPosition().closerToCenterThan(pos, BROADCAST_RANGE)) {
                continue;
            }
            // 第 3 个参数 force = true
            level.sendParticles(player, option, true, x, y, z, count, dx, dy, dz, speed);
        }
    }

    /** 水平圆环：{@code points} 个点均布在半径 {@code radius} 的圆上。 */
    public static void ring(ServerLevel level, ParticleOptions option, double x, double y, double z,
                            double radius, int points, double speed) {
        if (points <= 0) {
            return;
        }
        for (int i = 0; i < points; i++) {
            double angle = i * (Math.PI * 2.0D) / points;
            broadcast(level, option,
                    x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius,
                    1, 0.0D, 0.01D, 0.0D, speed);
        }
    }

    /**
     * 扇形（arc）：以 {@code (dirX, dirZ)} 方向为中心，张角 {@code arcDegrees}，半径 {@code radius}。
     * 用于“前方”招式（酸浪、喷吐、横扫）——圆环会把背面的信息也画出来。
     */
    public static void arc(ServerLevel level, ParticleOptions option, double x, double y, double z,
                           double radius, double dirX, double dirZ, double arcDegrees,
                           int points, double speed) {
        if (points <= 0) {
            return;
        }
        double base = Math.atan2(dirZ, dirX);
        double span = Math.toRadians(Math.max(1.0D, Math.min(360.0D, arcDegrees)));
        for (int i = 0; i < points; i++) {
            double t = points == 1 ? 0.5D : i / (double) (points - 1);
            double angle = base - span / 2.0D + span * t;
            broadcast(level, option,
                    x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius,
                    1, 0.0D, 0.02D, 0.0D, speed);
        }
    }

    // ================================================================== 多 tick 持续发射

    /**
     * 持续爆发：在 {@code durationTicks} 内把 {@code totalCount} 个粒子分批撒完，
     * 扩散半径随进度从 25% 增长到 100%（看起来像“炸开并扩散”，而不是一闪）。
     */
    public static void burst(ServerLevel level, ParticleOptions option, double x, double y, double z,
                             double maxSpreadXZ, double spreadY, int totalCount, int durationTicks) {
        int ticks = Math.max(1, durationTicks);
        int perTick = Math.max(1, (int) Math.ceil(totalCount / (double) ticks));
        for (int step = 0; step < ticks; step++) {
            final int t = step;
            schedule(level, t, () -> {
                double progress = (t + 1) / (double) ticks;
                double spread = maxSpreadXZ * (0.25D + 0.75D * progress);
                broadcast(level, option, x, y + spreadY * 0.15D * t, z,
                        perTick, spread, spreadY * progress, spread, 0.0D);
            });
        }
    }

    /**
     * 推进式扇形（波浪）：每个 tick 以 Boss 为圆心、沿朝向把扇形半径从 0 推到 {@code maxRadius}，
     * 视觉上是一条“向玩家冲过去”的波，而不是原地炸一下。
     */
    public static void waveArc(ServerLevel level, ParticleOptions option, double x, double y, double z,
                               double maxRadius, double dirX, double dirZ, double arcDegrees,
                               int durationTicks, int pointsPerStep) {
        int ticks = Math.max(1, durationTicks);
        for (int step = 0; step < ticks; step++) {
            final int t = step;
            schedule(level, t, () -> {
                double progress = (t + 1) / (double) ticks;
                arc(level, option, x, y, z, maxRadius * progress, dirX, dirZ, arcDegrees, pointsPerStep, 0.0D);
            });
        }
    }

    /**
     * 把一次动作排到 {@code delayTicks} 之后执行（服务端 tick）。
     * 只在服务端调用；队列有上限，超限直接丢弃。
     */
    public static void schedule(ServerLevel level, int delayTicks, Runnable action) {
        if (level == null || action == null || TASKS.size() >= MAX_QUEUED_TASKS) {
            return;
        }
        TASKS.add(new Task(level, serverTick + Math.max(0, delayTicks), action));
    }

    // ================================================================== 事件入口

    /** 注册进游戏总线：{@code NeoForge.EVENT_BUS.addListener(SkillFx::onServerTick)}。 */
    public static void onServerTick(ServerTickEvent.Post event) {
        serverTick++;
        emittedThisTick = 0;
        droppedThisTick = 0;
        if (TASKS.isEmpty()) {
            return;
        }
        Iterator<Task> iterator = TASKS.iterator();
        while (iterator.hasNext()) {
            Task task = iterator.next();
            if (task.dueTick() > serverTick) {
                continue;
            }
            iterator.remove();
            try {
                task.action().run();
            } catch (RuntimeException exception) {
                com.suwako.northstarplanetaddon.venus.VenusModule.LOGGER.warn(
                        "[venus:fx] 排程动作执行失败（已跳过）: {}", exception.toString());
            }
        }
    }

    /** 服务器停止时清空队列，避免跨存档残留。 */
    public static void onServerStopped(ServerStoppedEvent event) {
        TASKS.clear();
        emittedThisTick = 0;
        droppedThisTick = 0;
    }

    // ================================================================== 诊断

    /** 本 tick 已发出的粒子数（调试用）。 */
    public static int emittedThisTick() {
        return emittedThisTick;
    }

    /** 本 tick 因预算被丢弃的粒子数（调试用）。 */
    public static int droppedThisTick() {
        return droppedThisTick;
    }

    /** 队列中等待执行的排程数（调试用）。 */
    public static int pendingTasks() {
        return TASKS.size();
    }

    private SkillFx() {
    }
}
