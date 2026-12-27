package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
import com.suwako.northstarplanetaddon.venus.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 金星三 Boss（涅斐勒 / 赫菲斯托斯 / 阿佛洛狄忒）的客户端战斗 BGM 调度器。
 *
 * <ul>
 *   <li>玩家进入已唤醒且存活的 Boss 64 格战斗范围内时，自动压制原版背景音乐并平滑淡入对应循环战斗曲；</li>
 *   <li>采用 64 格触发 / 76 格脱离的迟滞半径，防止在边界来回走位时反复重开曲目；</li>
 *   <li>休眠态（{@link AbstractBossEntity#isDormant()}）绝不提前播放，右键唤醒后立刻响起；</li>
 *   <li>Boss 死亡、脱离范围、切换维度或退出存档时自动淡出/停止，不残留音频实例。</li>
 * </ul>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class VenusBossMusicController {

    /** 与 Boss 血条出现半径一致。 */
    private static final double ENGAGE_RADIUS = 64.0D;
    /** 脱离停止半径（留 12 格防抖缓冲）。 */
    private static final double DISENGAGE_RADIUS = 76.0D;
    private static final double ENGAGE_RADIUS_SQR = ENGAGE_RADIUS * ENGAGE_RADIUS;
    private static final double DISENGAGE_RADIUS_SQR = DISENGAGE_RADIUS * DISENGAGE_RADIUS;

    @Nullable
    private static VenusBossMusicInstance activeMusic;

    private VenusBossMusicController() {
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

        // 战斗期间压制原版情景背景音乐，防止双轨叠加
        minecraft.getMusicManager().stopPlaying();

        if (activeMusic != null) {
            if (activeMusic.getSoundEvent() == desired) {
                if (activeMusic.isFadingOut()) {
                    activeMusic.cancelFadeOut();
                }
                return;
            }
            // 切换到另一位金星 Boss 的主题曲：立即结束旧实例并淡入新曲
            activeMusic.forceStop();
            soundManager.stop(activeMusic);
            activeMusic = null;
        }

        VenusBossMusicInstance instance = new VenusBossMusicInstance(desired);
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
        List<AbstractBossEntity> bosses = player.level().getEntitiesOfClass(
                AbstractBossEntity.class,
                searchBox,
                boss -> boss.isAlive() && !boss.isRemoved() && !boss.isDormant()
        );
        if (bosses.isEmpty()) {
            return null;
        }

        SoundEvent activeSound = activeMusic != null ? activeMusic.getSoundEvent() : null;
        SoundEvent bestSound = null;
        int bestPriority = -1;
        double bestDistSqr = Double.MAX_VALUE;

        for (AbstractBossEntity boss : bosses) {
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

    @Nullable
    private static SoundEvent resolveSound(AbstractBossEntity boss) {
        if (boss instanceof AphroditeEntity) {
            return ModSounds.BOSS_APHRODITE_BGM.get();
        }
        if (boss instanceof HephaestusEntity) {
            return ModSounds.BOSS_HEPHAESTUS_BGM.get();
        }
        if (boss instanceof NepheleEntity) {
            return ModSounds.BOSS_NEPHELE_BGM.get();
        }
        return null;
    }

    private static int resolvePriority(AbstractBossEntity boss) {
        if (boss instanceof AphroditeEntity) {
            return 3;
        }
        if (boss instanceof HephaestusEntity) {
            return 2;
        }
        if (boss instanceof NepheleEntity) {
            return 1;
        }
        return 0;
    }
}
