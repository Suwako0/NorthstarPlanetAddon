package com.suwako.northstarplanetaddon.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.mars.entity.AresEntity;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.registry.NMASounds;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 全模组 Boss 战斗循环 BGM 统一客户端调度器（月球 / 火星 / 水星 / 金星）。
 *
 * <ul>
 *   <li>玩家进入存活且非休眠的 Boss 64 格战斗范围内时，自动压制原版背景音乐并平滑淡入对应循环战斗曲；</li>
 *   <li>采用 64 格触发 / 76 格脱离的迟滞半径，防止在边界来回走位时反复重开曲目；</li>
 *   <li>金星 / 水星的休眠态（{@link AbstractBossEntity#isDormant()}）绝不提前播放，唤醒瞬间响起；</li>
 *   <li>Boss 死亡 / 退场（含和平模式移除）、脱离范围、切换维度或退出存档时自动淡出/停止，不残留音频实例；</li>
 *   <li>多只 Boss 同时在场时按优先级与距离择优播放唯一一首，彻底杜绝双轨叠音。</li>
 * </ul>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class BossMusicController {

    /** 与 Boss 血条出现半径一致。 */
    private static final double ENGAGE_RADIUS = 64.0D;
    /** 脱离停止半径（留 12 格防抖缓冲）。 */
    private static final double DISENGAGE_RADIUS = 76.0D;
    private static final double ENGAGE_RADIUS_SQR = ENGAGE_RADIUS * ENGAGE_RADIUS;
    private static final double DISENGAGE_RADIUS_SQR = DISENGAGE_RADIUS * DISENGAGE_RADIUS;

    @Nullable
    private static BossMusicInstance activeMusic;

    private BossMusicController() {
    }

    /** 当前是否正在播放任意 Boss 的战斗 BGM（供群系环境音乐避让使用）。 */
    public static boolean isPlayingBossMusic() {
        return activeMusic != null && !activeMusic.isStopped();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            stopImmediately(minecraft);
            return;
        }

        SoundManager soundManager = minecraft.getSoundManager();
        if (activeMusic != null && (activeMusic.isStopped() || !soundManager.isActive(activeMusic))) {
            activeMusic = null;
        }

        // 玩家死亡时平滑淡出当前战斗曲；重生回战场范围内会重新响起
        SoundEvent desired = player.isAlive() ? findDesiredBossMusic(player) : null;

        if (desired == null) {
            if (activeMusic != null && !activeMusic.isFadingOut()) {
                activeMusic.beginFadeOut();
            }
            return;
        }

        // 战斗期间持续压制原版情景背景音乐，防止双轨叠加
        minecraft.getMusicManager().stopPlaying();

        if (activeMusic != null) {
            if (activeMusic.getSoundEvent() == desired) {
                if (activeMusic.isFadingOut()) {
                    activeMusic.cancelFadeOut();
                }
                return;
            }
            // 切换到另一位 Boss 的主题曲：立即结束旧实例并淡入新曲
            activeMusic.forceStop();
            soundManager.stop(activeMusic);
            activeMusic = null;
        }

        BossMusicInstance instance = new BossMusicInstance(desired);
        activeMusic = instance;
        soundManager.play(instance);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        stopImmediately(Minecraft.getInstance());
    }

    private static void stopImmediately(Minecraft minecraft) {
        if (activeMusic != null) {
            activeMusic.forceStop();
            minecraft.getSoundManager().stop(activeMusic);
            activeMusic = null;
        }
    }

    @Nullable
    private static SoundEvent findDesiredBossMusic(LocalPlayer player) {
        AABB searchBox = player.getBoundingBox().inflate(DISENGAGE_RADIUS);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                BossMusicController::isActiveMusicBoss
        );
        if (candidates.isEmpty()) {
            return null;
        }

        SoundEvent activeSound = activeMusic != null ? activeMusic.getSoundEvent() : null;
        SoundEvent bestSound = null;
        int bestPriority = -1;
        double bestDistSqr = Double.MAX_VALUE;

        for (LivingEntity boss : candidates) {
            SoundEvent sound = resolveSound(boss);
            if (sound == null) {
                continue;
            }
            double distSqr = boss.distanceToSqr(player);
            double limitSqr = (sound == activeSound) ? DISENGAGE_RADIUS_SQR : ENGAGE_RADIUS_SQR;
            if (distSqr > limitSqr) {
                continue;
            }
            int priority = resolvePriority(boss);
            if (priority > bestPriority || (priority == bestPriority && distSqr < bestDistSqr)) {
                bestPriority = priority;
                bestDistSqr = distSqr;
                bestSound = sound;
            }
        }
        return bestSound;
    }

    private static boolean isActiveMusicBoss(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved()) {
            return false;
        }
        if (entity instanceof AbstractBossEntity abstractBoss) {
            if (abstractBoss.isDormant()) {
                return false;
            }
            return entity instanceof AphroditeEntity
                    || entity instanceof HephaestusEntity
                    || entity instanceof NepheleEntity
                    || entity instanceof MercuriusEntity
                    || entity instanceof JanusEntity;
        }
        return entity instanceof AresEntity || entity instanceof MoonDeerEntity;
    }

    @Nullable
    private static SoundEvent resolveSound(LivingEntity boss) {
        if (boss instanceof AphroditeEntity) {
            return com.suwako.northstarplanetaddon.venus.registry.ModSounds.BOSS_APHRODITE_BGM.get();
        }
        if (boss instanceof HephaestusEntity) {
            return com.suwako.northstarplanetaddon.venus.registry.ModSounds.BOSS_HEPHAESTUS_BGM.get();
        }
        if (boss instanceof NepheleEntity) {
            return com.suwako.northstarplanetaddon.venus.registry.ModSounds.BOSS_NEPHELE_BGM.get();
        }
        if (boss instanceof AresEntity) {
            return com.suwako.northstarplanetaddon.mars.registry.ModSounds.BOSS_ARES_BGM.get();
        }
        if (boss instanceof JanusEntity) {
            return MNASounds.JANUS_BGM.get();
        }
        if (boss instanceof MercuriusEntity) {
            return MNASounds.MERCURIUS_BGM.get();
        }
        if (boss instanceof MoonDeerEntity) {
            return NMASounds.MOON_DUEL.get();
        }
        return null;
    }

    private static int resolvePriority(LivingEntity boss) {
        if (boss instanceof AphroditeEntity) {
            return 5;
        }
        if (boss instanceof HephaestusEntity || boss instanceof JanusEntity || boss instanceof AresEntity) {
            return 4;
        }
        if (boss instanceof NepheleEntity || boss instanceof MercuriusEntity || boss instanceof MoonDeerEntity) {
            return 3;
        }
        return 0;
    }
}
