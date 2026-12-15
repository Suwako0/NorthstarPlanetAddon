package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 启明星圣骸 · 阿佛洛狄忒客户端常驻与骨骼追踪粒子特效（适配三阶段形态与轨道四态循环）。
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class AphroditeClientFx {

    private static final double MAX_BONE_DIST_SQR = 225.0D;

    private static final class BoneCache {
        Vec3 crown;
        Vec3 core;
        Vec3 handL;
        Vec3 handR;
        Vec3 skirt;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private AphroditeClientFx() {
    }

    public static void updateBone(AphroditeEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > MAX_BONE_DIST_SQR) {
            return;
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "crown" -> cache.crown = worldPos;
            case "sulfur_core" -> cache.core = worldPos;
            case "hand_left" -> cache.handL = worldPos;
            case "hand_right" -> cache.handR = worldPos;
            case "skirt_3" -> cache.skirt = worldPos;
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            CACHE.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();
        if (now % 40 == 0 && !CACHE.isEmpty()) {
            Iterator<Map.Entry<Integer, BoneCache>> it = CACHE.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue().lastSeenTick > 60) {
                    it.remove();
                }
            }
        }
        for (Entity entity : level.entitiesForRendering()) {
        if (entity instanceof AphroditeEntity queen && queen.isAlive() && !queen.isDormant()) {
                tickAphrodite(level, queen);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickAphrodite(ClientLevel level, AphroditeEntity queen) {
        RandomSource rand = level.random;
        BoneCache bones = CACHE.get(queen.getId());
        Vec3 base = queen.position();
        int phase = queen.getPhase();
        AbstractBossEntity.OrbitalCycleState state = queen.getOrbitalCycleState();

        Vec3 crownPos = bones != null && bones.crown != null ? bones.crown : base.add(0.0D, 5.2D, 0.0D);
        Vec3 corePos = bones != null && bones.core != null ? bones.core : base.add(0.0D, 3.2D, -0.45D);
        Vec3 skirtPos = bones != null && bones.skirt != null ? bones.skirt : base.add(0.0D, 0.55D, 0.0D);
        Vec3 handL = bones != null && bones.handL != null ? bones.handL : base.add(-1.1D, 2.2D, 0.0D);
        Vec3 handR = bones != null && bones.handR != null ? bones.handR : base.add(1.1D, 2.2D, 0.0D);

        int c0 = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN
                : (phase == 2 ? AphroditeEntity.COLOR_SULFUR_CHARTREUSE : AphroditeEntity.COLOR_ACID_LIME);
        int c1 = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_GOLD : AphroditeEntity.COLOR_TARNISHED_GOLD;

        // 施法前摇掌心聚能流光（双掌同时溢出对应阶段星辉/酸晶流）
        if (queen.isWindingUp() || queen.getAction() != AphroditeEntity.ACTION_NONE) {
            for (Vec3 palm : new Vec3[]{handL, handR}) {
                level.addParticle(
                        phase >= 3
                                ? TechParticleOptions.star(AphroditeEntity.COLOR_STAR_WHITE, c0, 0.30F, 0.05F, 12, -0.01F)
                                : TechParticleOptions.glow(c0, c1, 0.28F, 0.05F, 12, -0.01F),
                        palm.x + (rand.nextDouble() - 0.5D) * 0.28D,
                        palm.y + (rand.nextDouble() - 0.5D) * 0.28D,
                        palm.z + (rand.nextDouble() - 0.5D) * 0.28D,
                        (corePos.x - palm.x) * 0.05D, 0.04D, (corePos.z - palm.z) * 0.05D);
            }
        }

        // 轨道状态强化粒子反馈
        if (state == AbstractBossEntity.OrbitalCycleState.RECOVERING && queen.tickCount % 2 == 0) {
            double ang = queen.tickCount * 0.24D + rand.nextDouble() * 0.3D;
            double r = 2.4D + rand.nextDouble() * 1.1D;
            level.addParticle(
                    phase >= 3
                            ? TechParticleOptions.star(AphroditeEntity.COLOR_STAR_WHITE, c0, 0.32F, 0.05F, 20, -0.02F)
                            : TechParticleOptions.glow(c0, c1, 0.30F, 0.05F, 20, -0.02F),
                    base.x + Math.cos(ang) * r, base.y + 0.3D + rand.nextDouble() * 3.4D, base.z + Math.sin(ang) * r,
                    -Math.cos(ang) * 0.07D, 0.06D, -Math.sin(ang) * 0.07D);
        } else if (state == AbstractBossEntity.OrbitalCycleState.VULNERABLE) {
            // 破防硬直：胸核与冠冕持续迸射白金/青白碎裂火花，直观提示输出窗口
            if (queen.tickCount % 2 == 0) {
                for (int i = 0; i < 2; i++) {
                    Vec3 src = (i == 0) ? corePos : crownPos;
                    level.addParticle(TechParticleOptions.spark(AphroditeEntity.COLOR_STAR_WHITE, c1, 0.30F, 0.04F, 14, 0.025F),
                            src.x + (rand.nextDouble() - 0.5D) * 0.9D,
                            src.y + (rand.nextDouble() - 0.5D) * 0.9D,
                            src.z + (rand.nextDouble() - 0.5D) * 0.9D,
                            (rand.nextDouble() - 0.5D) * 0.18D, 0.08D, (rand.nextDouble() - 0.5D) * 0.18D);
                }
            }
        } else if (state == AbstractBossEntity.OrbitalCycleState.NOVA_CAST) {
            // 全向大招 3s 蓄力：大范围能量螺旋向胸核急速坍缩汇聚
            for (int i = 0; i < 3; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 3.2D + rand.nextDouble() * 3.8D;
                double sx = corePos.x + Math.cos(ang) * r;
                double sy = corePos.y + (rand.nextDouble() - 0.5D) * 3.6D;
                double sz = corePos.z + Math.sin(ang) * r;
                level.addParticle(
                        phase >= 3
                                ? TechParticleOptions.star(AphroditeEntity.COLOR_STAR_WHITE, c0, 0.38F, 0.06F, 12, 0.0F)
                                : TechParticleOptions.glow(c0, c1, 0.36F, 0.06F, 12, 0.0F),
                        sx, sy, sz,
                        (corePos.x - sx) * 0.16D, (corePos.y - sy) * 0.16D, (corePos.z - sz) * 0.16D);
            }
        }

        // 三阶段差异化常驻氛围
        if (queen.tickCount % 2 == 0) {
            double ang = queen.tickCount * 0.18D + rand.nextDouble() * 0.6D;
            if (phase >= 3) {
                // P3 启明羽化星环：沿星环与星光柱螺旋升腾的青白耀金星芒
                double r = 1.5D + rand.nextDouble() * 0.9D;
                level.addParticle(TechParticleOptions.star(AphroditeEntity.COLOR_STAR_WHITE,
                                AphroditeEntity.COLOR_PHOSPHOROS_CYAN, 0.28F, 0.05F, 22, -0.012F),
                        crownPos.x + Math.cos(ang) * r, crownPos.y - 0.6D + (rand.nextDouble() - 0.5D) * 1.8D,
                        crownPos.z + Math.sin(ang) * r,
                        -Math.sin(ang) * 0.03D, 0.035D, Math.cos(ang) * 0.03D);
            } else if (phase == 2) {
                // P2 反应釜涨潮：腰部三向排气口高度喷散的高压硫雾与沸腾酸泡
                double r = 1.2D + rand.nextDouble() * 0.5D;
                level.addParticle(TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST, c0, 0.34F, 0.85F, 18, -0.015F),
                        base.x + Math.cos(ang) * r, base.y + 2.35D, base.z + Math.sin(ang) * r,
                        Math.cos(ang) * 0.06D, 0.03D, Math.sin(ang) * 0.06D);
            } else {
                // P1 蚀金星冕：神像裙底滴落的蚀金酸滴与悬浮金芒
                double r = 1.0D + rand.nextDouble() * 0.7D;
                level.addParticle(TechParticleOptions.acidDroplet(c0, c1, 0.24F, 0.04F, 18, 0.04F),
                        skirtPos.x + Math.cos(ang) * r, skirtPos.y + rand.nextDouble() * 0.5D,
                        skirtPos.z + Math.sin(ang) * r,
                        0.0D, -0.025D, 0.0D);
            }
        }
        if (queen.tickCount % 4 == 0) {
            level.addParticle(
                    phase >= 3
                            ? TechParticleOptions.glow(AphroditeEntity.COLOR_PHOSPHOROS_GOLD, c0, 0.24F, 0.05F, 18, -0.015F)
                            : TechParticleOptions.acidBubble(c0, c1, 0.22F, 0.48F, 18, -0.012F),
                    corePos.x + (rand.nextDouble() - 0.5D) * 0.45D,
                    corePos.y + (rand.nextDouble() - 0.5D) * 0.45D,
                    corePos.z + (rand.nextDouble() - 0.5D) * 0.45D,
                    0.0D, 0.035D, 0.0D);
        }
    }
}
