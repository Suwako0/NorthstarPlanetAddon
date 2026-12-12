package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.client.TechVfxManager;
import com.suwako.northstarplanetaddon.mars.entity.AresEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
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
 * 阿瑞斯客户端常驻与骨骼追踪科技风特效。
 *
 * <p>由 {@link AresRenderer} 每帧回填骨骼实时世界坐标（{@code core} / {@code vent} /
 * {@code arm_r_lower} / {@code leg_l_lower} / {@code leg_r_lower} / {@code wing_*_tip}），
 * 本类在客户端每 tick 根据同步状态（温度、护盾、悬停、前摇、脆化、阶段三倒计时）在精确骨骼位置发射粒子与光环。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class AresClientFx {

    private static final class BoneCache {
        Vec3 core;
        Vec3 vent;
        Vec3 armR;
        Vec3 armL;
        Vec3 legL;
        Vec3 legR;
        Vec3 wingL;
        Vec3 wingR;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private AresClientFx() {
    }

    public static void updateBone(AresEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > 144.0D) {
            return; // 过滤 GUI/物品栏内的非世界渲染
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "core" -> cache.core = worldPos;
            case "vent" -> cache.vent = worldPos;
            case "arm_r_lower" -> cache.armR = worldPos;
            case "arm_l_lower" -> cache.armL = worldPos;
            case "leg_l_lower" -> cache.legL = worldPos;
            case "leg_r_lower" -> cache.legR = worldPos;
            case "wing_l_tip" -> cache.wingL = worldPos;
            case "wing_r_tip" -> cache.wingR = worldPos;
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

        // 清理已消失实体的缓存
        if (now % 40 == 0 && !CACHE.isEmpty()) {
            Iterator<Map.Entry<Integer, BoneCache>> it = CACHE.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue().lastSeenTick > 60) {
                    it.remove();
                }
            }
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof AresEntity ares && ares.isAlive()) {
                tickAres(level, ares);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickAres(ClientLevel level, AresEntity ares) {
        RandomSource rand = level.random;
        BoneCache bones = CACHE.get(ares.getId());
        Vec3 base = ares.position();
        Vec3 corePos = bones != null && bones.core != null ? bones.core : base.add(0.0D, 3.5D, 0.0D);
        Vec3 ventPos = bones != null && bones.vent != null ? bones.vent : base.add(0.0D, 4.2D, 0.0D);
        Vec3 armRPos = bones != null && bones.armR != null ? bones.armR : base.add(0.0D, 2.8D, 0.0D);

        int temp = ares.getSyncedTemperature();
        int phase = ares.getPhase();
        boolean hovering = ares.isHovering();
        boolean brittle = temp < AresEntity.BRITTLE_TEMPERATURE;
        boolean vulnerable = ares.isVulnerable();
        boolean overheat = temp > AresEntity.OVERHEAT_TEMPERATURE;
        byte action = ares.getAction();

        // 1. 岩浆拳前摇：高能等离子向机械右拳汇聚充能
        if (action == AresEntity.ACTION_MELEE_WINDUP) {
            for (int i = 0; i < 4; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 0.85D + rand.nextDouble() * 0.75D;
                double dy = (rand.nextDouble() - 0.5D) * 0.9D;
                double sx = armRPos.x + Math.cos(ang) * r;
                double sy = armRPos.y + dy;
                double sz = armRPos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.spark(0xFFF2C0, 0xFF6A1A, 0.20F, 0.03F, 9, 0.0F),
                        sx, sy, sz,
                        (armRPos.x - sx) * 0.14D, (armRPos.y - sy) * 0.14D, (armRPos.z - sz) * 0.14D);
            }
            if (ares.tickCount % 4 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(0xFF8826, 0xFFF2C0, 0.65F, 0.18F, 7),
                        armRPos.x, armRPos.y, armRPos.z, 0.0D, 0.0D, 0.0D);
            }
        }

        // 2. 阶段二悬停：矢量离子推进射流（脚部 + 翼尖）
        if (hovering) {
            Vec3 leftFoot = bones != null && bones.legL != null ? bones.legL : base.add(-0.7D, 0.6D, 0.0D);
            Vec3 rightFoot = bones != null && bones.legR != null ? bones.legR : base.add(0.7D, 0.6D, 0.0D);
            emitThrusterPlume(level, rand, leftFoot, 0x38E8FF, 0xFF7A1A);
            emitThrusterPlume(level, rand, rightFoot, 0x38E8FF, 0xFF7A1A);

            if (bones != null && bones.wingL != null && ares.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.glow(0xFFB03A, 0xFF3B1F, 0.24F, 0.04F, 10, 0.0F),
                        bones.wingL.x, bones.wingL.y, bones.wingL.z,
                        (rand.nextDouble() - 0.5D) * 0.04D, -0.14D, (rand.nextDouble() - 0.5D) * 0.04D);
            }
            if (bones != null && bones.wingR != null && ares.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.glow(0xFFB03A, 0xFF3B1F, 0.24F, 0.04F, 10, 0.0F),
                        bones.wingR.x, bones.wingR.y, bones.wingR.z,
                        (rand.nextDouble() - 0.5D) * 0.04D, -0.14D, (rand.nextDouble() - 0.5D) * 0.04D);
            }
            // 每 14 tick 在机体下方打出一圈青蓝稳态扫描环
            if (ares.tickCount % 14 == 0) {
                TechVfxManager.add(TechVfxManager.Kind.SHOCKWAVE_RING,
                        base.x, base.y + 0.1D, base.z,
                        0.6F, 2.8F, 0.22F, 12, 0x38E8FF, 0xB8F8FF);
            }
        }

        // 3. 脆化 / 脆弱期：液氧冷雾喷泄 + 蓝色高压短路电弧
        if (brittle || vulnerable) {
            if (ares.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.glowTranslucent(0x88F4FF, 0xD8FFFF, 0.26F, 0.55F, 18, -0.02F),
                        corePos.x + (rand.nextDouble() - 0.5D) * 0.8D,
                        corePos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                        corePos.z + (rand.nextDouble() - 0.5D) * 0.8D,
                        (rand.nextDouble() - 0.5D) * 0.06D, 0.05D, (rand.nextDouble() - 0.5D) * 0.06D);
            }
            if (ares.tickCount % (vulnerable ? 3 : 6) == 0) {
                Vec3 arcOrigin = rand.nextBoolean() ? corePos : armRPos;
                level.addParticle(
                        TechParticleOptions.arc(0xE8FFFF, 0x38E8FF, 0.55F + rand.nextFloat() * 0.35F, 6),
                        arcOrigin.x + (rand.nextDouble() - 0.5D) * 1.4D,
                        arcOrigin.y + (rand.nextDouble() - 0.5D) * 1.2D,
                        arcOrigin.z + (rand.nextDouble() - 0.5D) * 1.4D,
                        0.0D, 0.02D, 0.0D);
            }
        } else if (overheat) {
            // 4. 过热狂暴（>1500℃）：散热口高温等离子火花 + 护盾周围零星电弧
            if (ares.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.spark(0xFFF2C0, 0xFF5A14, 0.22F, 0.04F, 14, 0.02F),
                        ventPos.x + (rand.nextDouble() - 0.5D) * 0.9D,
                        ventPos.y,
                        ventPos.z + (rand.nextDouble() - 0.5D) * 0.9D,
                        (rand.nextDouble() - 0.5D) * 0.08D, 0.14D + rand.nextDouble() * 0.08D,
                        (rand.nextDouble() - 0.5D) * 0.08D);
            }
            if (ares.hasShield() && ares.tickCount % 8 == 0) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 1.9D;
                level.addParticle(
                        TechParticleOptions.arc(0xFFF2C0, 0xFF9426, 0.50F, 5),
                        base.x + Math.cos(ang) * r,
                        base.y + 1.4D + rand.nextDouble() * 3.0D,
                        base.z + Math.sin(ang) * r,
                        0.0D, 0.03D, 0.0D);
            }
        } else if (ares.tickCount % 5 == 0) {
            // 常态（500~1500℃）：稳态热核微光
            level.addParticle(
                    TechParticleOptions.glow(0xFFB03A, 0xFF5A14, 0.16F, 0.03F, 14, -0.01F),
                    corePos.x + (rand.nextDouble() - 0.5D) * 0.45D,
                    corePos.y + (rand.nextDouble() - 0.5D) * 0.45D,
                    corePos.z + (rand.nextDouble() - 0.5D) * 0.45D,
                    0.0D, 0.03D, 0.0D);
        }

        // 5. 阶段三过载与自爆倒计时：星核能量坍缩涡流 + 地面警戒脉动环
        if (phase >= 3) {
            int countdown = ares.getCountdown();
            boolean critical = countdown > 0 && countdown <= 10;
            int siphonCount = critical ? 5 : 2;
            for (int i = 0; i < siphonCount; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = (critical ? 4.5D : 3.2D) + rand.nextDouble() * 1.5D;
                double sy = corePos.y + (rand.nextDouble() - 0.5D) * 2.4D;
                double sx = corePos.x + Math.cos(ang) * r;
                double sz = corePos.z + Math.sin(ang) * r;
                int c0 = critical ? 0xFFF2C0 : 0xFF7A1A;
                int c1 = critical ? 0xFF1E1E : 0x38E8FF;
                level.addParticle(
                        TechParticleOptions.spark(c0, c1, 0.22F, 0.04F, 12, 0.0F),
                        sx, sy, sz,
                        (corePos.x - sx) * 0.11D, (corePos.y - sy) * 0.11D, (corePos.z - sz) * 0.11D);
            }
            if (critical && ares.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.arc(0xFFFFFF, 0xFF3B1F, 0.85F, 5),
                        corePos.x + (rand.nextDouble() - 0.5D) * 2.2D,
                        corePos.y + (rand.nextDouble() - 0.5D) * 2.0D,
                        corePos.z + (rand.nextDouble() - 0.5D) * 2.2D,
                        0.0D, 0.04D, 0.0D);
            }
            int pulsePeriod = critical ? 10 : 28;
            if (ares.tickCount % pulsePeriod == 0) {
                float endR = critical ? Mth.lerp(1.0F - countdown / 10.0F, 9.0F, 18.0F) : 7.5F;
                TechVfxManager.add(TechVfxManager.Kind.SHOCKWAVE_RING,
                        base.x, base.y + 0.05D, base.z,
                        1.2F, endR, critical ? 0.9F : 0.45F, pulsePeriod + 4,
                        critical ? 0xFF1E1E : 0xFF6A1A,
                        critical ? 0xFFF2C0 : 0xFF9426);
            }
        }
    }

    private static void emitThrusterPlume(ClientLevel level, RandomSource rand, Vec3 nozzle,
                                          int coreColor, int outerColor) {
        level.addParticle(
                TechParticleOptions.glow(coreColor, outerColor, 0.28F, 0.05F, 9, 0.0F),
                nozzle.x + (rand.nextDouble() - 0.5D) * 0.22D,
                nozzle.y - 0.25D,
                nozzle.z + (rand.nextDouble() - 0.5D) * 0.22D,
                (rand.nextDouble() - 0.5D) * 0.03D, -0.34D - rand.nextDouble() * 0.12D,
                (rand.nextDouble() - 0.5D) * 0.03D);
        if (rand.nextBoolean()) {
            level.addParticle(
                    TechParticleOptions.spark(0xFFFFFF, coreColor, 0.14F, 0.02F, 7, 0.0F),
                    nozzle.x + (rand.nextDouble() - 0.5D) * 0.30D,
                    nozzle.y - 0.30D,
                    nozzle.z + (rand.nextDouble() - 0.5D) * 0.30D,
                    (rand.nextDouble() - 0.5D) * 0.06D, -0.42D,
                    (rand.nextDouble() - 0.5D) * 0.06D);
        }
    }
}
