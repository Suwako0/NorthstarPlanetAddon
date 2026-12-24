package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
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
 * 赫菲斯托斯巨像客户端常驻与骨骼追踪特效（火焰 · 锻造机械 · 高压蒸汽风格）。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.venus.client.renderer.HephaestusRenderer} 每帧回填
 * 背部炉心（{@code furnace}）、胸口排气缝（{@code chest}）、双肩散热口（{@code shoulder_*}）、
 * 左右熔岩巨拳（{@code fist_*}）、双足液压活塞（{@code foot_*}）与头部烟囱（{@code head}）的实时世界坐标；
 * 本类在客户端每 tick 按阶段、行走、前摇蓄力、招式与开窗/过载状态精确发射火焰、旋转黄铜齿轮与工业蒸汽粒子。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class HephaestusClientFx {

    /** 巨像高近 10 格、宽近 11 格，取 20 格半径过滤 GUI/刷怪蛋预览的非世界渲染。 */
    private static final double MAX_BONE_DIST_SQR = 400.0D;

    private static final class BoneCache {
        Vec3 furnace;
        Vec3 chest;
        Vec3 head;
        Vec3 shoulderL;
        Vec3 shoulderR;
        Vec3 fistL;
        Vec3 fistR;
        Vec3 footL;
        Vec3 footR;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private HephaestusClientFx() {
    }

    public static void updateBone(HephaestusEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > MAX_BONE_DIST_SQR) {
            return;
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "furnace" -> cache.furnace = worldPos;
            case "chest" -> cache.chest = worldPos;
            case "head" -> cache.head = worldPos;
            case "shoulder_left" -> cache.shoulderL = worldPos;
            case "shoulder_right" -> cache.shoulderR = worldPos;
            case "fist_left" -> cache.fistL = worldPos;
            case "fist_right" -> cache.fistR = worldPos;
            case "foot_left" -> cache.footL = worldPos;
            case "foot_right" -> cache.footR = worldPos;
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
        if (entity instanceof HephaestusEntity boss && boss.isAlive() && !boss.isDormant()) {
                tickHephaestus(level, boss);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickHephaestus(ClientLevel level, HephaestusEntity boss) {
        RandomSource rand = level.random;
        BoneCache bones = CACHE.get(boss.getId());
        Vec3 base = boss.position();
        Vec3 furnacePos = bones != null && bones.furnace != null ? bones.furnace : base.add(0.0D, 8.0D, 0.0D);
        Vec3 chestPos = bones != null && bones.chest != null ? bones.chest : base.add(0.0D, 7.4D, 0.0D);
        Vec3 headPos = bones != null && bones.head != null ? bones.head : base.add(0.0D, 9.0D, 0.0D);
        Vec3 shoulderL = bones != null && bones.shoulderL != null ? bones.shoulderL : base.add(2.75D, 8.25D, 0.0D);
        Vec3 shoulderR = bones != null && bones.shoulderR != null ? bones.shoulderR : base.add(-2.75D, 8.25D, 0.0D);
        Vec3 fistL = bones != null && bones.fistL != null ? bones.fistL : base.add(4.0D, 2.5D, 0.0D);
        Vec3 fistR = bones != null && bones.fistR != null ? bones.fistR : base.add(-4.0D, 2.5D, 0.0D);
        Vec3 footL = bones != null && bones.footL != null ? bones.footL : base.add(2.0D, 0.2D, 0.0D);
        Vec3 footR = bones != null && bones.footR != null ? bones.footR : base.add(-2.0D, 0.2D, 0.0D);

        int phase = boss.getPhase();
        int action = boss.getAction();
        boolean windingUp = boss.isWindingUp();
        boolean p3Open = boss.isP3OverloadBurst() || phase >= 3;
        boolean vulnerable = boss.isWindowOpen() || boss.isOverloaded();

        // 1. 窗口期 / 弱点过载：高压回冲青白蒸汽 + 短路电弧 + 卡顿飞溅齿轮（直观提示输出窗口）
        if (vulnerable) {
            emitVulnerableVentFx(level, rand, boss, furnacePos, chestPos, shoulderL, shoulderR);
        }

        // 2. 招式与前摇专属骨骼特效
        switch (action) {
            case HephaestusEntity.ACTION_PUNCH -> emitFistActionFx(level, rand, boss, fistR, shoulderL, windingUp);
            case HephaestusEntity.ACTION_BACKHAND -> emitFistActionFx(level, rand, boss, fistL, shoulderR, windingUp);
            case HephaestusEntity.ACTION_SLAG -> emitSlagActionFx(level, rand, boss, fistR, fistL, windingUp);
            case HephaestusEntity.ACTION_STOMP -> emitStompActionFx(level, rand, boss, footL, footR, chestPos, windingUp);
            case HephaestusEntity.ACTION_STEAM -> emitSteamActionFx(level, rand, boss, shoulderL, shoulderR, furnacePos, chestPos);
            case HephaestusEntity.ACTION_BURST -> emitBurstActionFx(level, rand, boss, furnacePos, chestPos, shoulderL, shoulderR, windingUp);
            case HephaestusEntity.ACTION_PLATE_BREAK -> emitPlateBreakFx(level, rand, chestPos, shoulderL, shoulderR);
            case HephaestusEntity.ACTION_MAGMA_VOLLEY -> emitMagmaVolleyFx(level, rand, boss, shoulderL, shoulderR, fistL, fistR, windingUp);
            case HephaestusEntity.ACTION_STEAM_CANNON -> emitSteamCannonFx(level, rand, boss, chestPos, furnacePos, shoulderL, shoulderR, windingUp);
            case HephaestusEntity.ACTION_GEAR_BARRAGE -> emitGearBarrageFx(level, rand, boss, chestPos, fistL, fistR, windingUp);
            default -> {
            }
        }

        // 3. 重装行走：双足交替喷出液压排气蒸汽 + 铁砧火花
        if (boss.isMovingSynced() && boss.tickCount % 8 == 0) {
            Vec3 activeFoot = ((boss.tickCount / 8) % 2 == 0) ? footL : footR;
            emitFootstepSteam(level, rand, activeFoot);
        }

        // 4. 常驻锻炉巨像氛围（按阶段逐级升温：P1 锻火齿轮 → P2 蒸汽沸腾 → P3 炉心狂燃）
        emitForgeAmbient(level, rand, boss, phase, p3Open, furnacePos, chestPos, headPos,
                shoulderL, shoulderR, fistL, fistR);
    }

    private static void emitFistActionFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                         Vec3 activeFist, Vec3 counterShoulder, boolean windingUp) {
        if (windingUp) {
            // 聚能：烈焰火舌与锻造火星向出拳巨臂汇聚
            for (int i = 0; i < 4; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 1.4D + rand.nextDouble() * 1.1D;
                double dy = (rand.nextDouble() - 0.5D) * 1.2D;
                double sx = activeFist.x + Math.cos(ang) * r;
                double sy = activeFist.y + dy;
                double sz = activeFist.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MAGMA_ORANGE, 0.34F, 0.06F, 10, 0.0F),
                        sx, sy, sz,
                        (activeFist.x - sx) * 0.14D, (activeFist.y - sy) * 0.14D, (activeFist.z - sz) * 0.14D);
            }
            if (boss.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(HephaestusEntity.COLOR_MOLTEN_GOLD,
                                HephaestusEntity.COLOR_FURNACE_WHITE, 1.15F, 0.28F, 8),
                        activeFist.x, activeFist.y, activeFist.z, 0.0D, 0.0D, 0.0D);
            }
            // 对侧肩部液压阀喷出加压白蒸汽，营造机械发力感
            if (boss.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                                HephaestusEntity.COLOR_STEAM_MIST, 0.42F, 1.05F, 16, -0.022F),
                        counterShoulder.x + (rand.nextDouble() - 0.5D) * 0.4D,
                        counterShoulder.y + 0.2D,
                        counterShoulder.z + (rand.nextDouble() - 0.5D) * 0.4D,
                        (rand.nextDouble() - 0.5D) * 0.08D, 0.12D, (rand.nextDouble() - 0.5D) * 0.08D);
            }
        } else {
            // 挥击/收招余焰与散热蒸汽
            for (int i = 0; i < 2; i++) {
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_MOLTEN_GOLD,
                                HephaestusEntity.COLOR_FORGE_CRIMSON, 0.36F, 0.06F, 12, -0.015F),
                        activeFist.x + (rand.nextDouble() - 0.5D) * 1.1D,
                        activeFist.y + (rand.nextDouble() - 0.5D) * 0.9D,
                        activeFist.z + (rand.nextDouble() - 0.5D) * 1.1D,
                        (rand.nextDouble() - 0.5D) * 0.06D, 0.05D, (rand.nextDouble() - 0.5D) * 0.06D);
            }
            if (boss.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                                HephaestusEntity.COLOR_STEAM_MIST, 0.45F, 1.10F, 16, -0.02F),
                        activeFist.x + (rand.nextDouble() - 0.5D) * 0.9D,
                        activeFist.y + 0.3D,
                        activeFist.z + (rand.nextDouble() - 0.5D) * 0.9D,
                        (rand.nextDouble() - 0.5D) * 0.05D, 0.07D, (rand.nextDouble() - 0.5D) * 0.05D);
            }
        }
    }

    private static void emitSlagActionFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                         Vec3 fistR, Vec3 fistL, boolean windingUp) {
        Vec3 active = windingUp ? fistR : (rand.nextBoolean() ? fistR : fistL);
        for (int i = 0; i < (windingUp ? 3 : 2); i++) {
            level.addParticle(
                    TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_MAGMA_ORANGE, 0.34F, 0.06F, 12, 0.015F),
                    active.x + (rand.nextDouble() - 0.5D) * 1.0D,
                    active.y + (rand.nextDouble() - 0.5D) * 0.8D,
                    active.z + (rand.nextDouble() - 0.5D) * 1.0D,
                    (rand.nextDouble() - 0.5D) * 0.09D, 0.08D, (rand.nextDouble() - 0.5D) * 0.09D);
        }
        if (boss.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_FORGE_CRIMSON, 0.24F, 0.04F, 12, 0.04F),
                    active.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    active.y,
                    active.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    (rand.nextDouble() - 0.5D) * 0.14D, 0.12D, (rand.nextDouble() - 0.5D) * 0.14D);
        }
    }

    private static void emitStompActionFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 footL, Vec3 footR, Vec3 chestPos, boolean windingUp) {
        // 腿部活塞蓄压喷射白蒸汽 + 旋转黄铜齿轮火花
        Vec3 foot = (boss.tickCount % 2 == 0) ? footL : footR;
        for (int i = 0; i < (windingUp ? 2 : 1); i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_STEAM_MIST, 0.50F, 1.25F, 18, -0.012F),
                    foot.x + Math.cos(ang) * 0.65D,
                    foot.y + 0.35D,
                    foot.z + Math.sin(ang) * 0.65D,
                    Math.cos(ang) * 0.10D, 0.04D, Math.sin(ang) * 0.10D);
        }
        if (windingUp && boss.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_BRASS_BRONZE,
                            HephaestusEntity.COLOR_MAGMA_ORANGE, 0.28F, 0.05F, 14, 0.01F),
                    chestPos.x + (rand.nextDouble() - 0.5D) * 1.4D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.8D,
                    chestPos.z + (rand.nextDouble() - 0.5D) * 1.4D,
                    (rand.nextDouble() - 0.5D) * 0.06D, -0.06D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
    }

    private static void emitSteamActionFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 shoulderL, Vec3 shoulderR, Vec3 furnacePos, Vec3 chestPos) {
        // 蒸汽喷发：双肩散热口 + 胸缝 + 背炉同步高压猛喷工业白蒸汽与泄压脉冲环
        for (int i = 0; i < 2; i++) {
            emitSteamJet(level, rand, shoulderL, 0.55F, 1.45F, 0.16D);
            emitSteamJet(level, rand, shoulderR, 0.55F, 1.45F, 0.16D);
        }
        emitSteamJet(level, rand, furnacePos, 0.60F, 1.55F, 0.14D);
        if (boss.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_MOLTEN_GOLD, 0.45F, 1.65F, 10),
                    shoulderL.x, shoulderL.y, shoulderL.z, 0.0D, 0.04D, 0.0D);
            level.addParticle(
                    TechParticleOptions.ring(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_MOLTEN_GOLD, 0.45F, 1.65F, 10),
                    shoulderR.x, shoulderR.y, shoulderR.z, 0.0D, 0.04D, 0.0D);
        }
        if (boss.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_BRASS_BRONZE,
                            HephaestusEntity.COLOR_STEAM_WHITE, 0.26F, 0.05F, 16, -0.008F),
                    chestPos.x + (rand.nextDouble() - 0.5D) * 1.2D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.7D,
                    chestPos.z + (rand.nextDouble() - 0.5D) * 1.2D,
                    (rand.nextDouble() - 0.5D) * 0.05D, 0.06D, (rand.nextDouble() - 0.5D) * 0.05D);
        }
    }

    private static void emitBurstActionFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 furnacePos, Vec3 chestPos, Vec3 shoulderL, Vec3 shoulderR,
                                          boolean windingUp) {
        if (windingUp) {
            // 炉心过载蓄能：大半径炽焰、黄铜齿轮与蒸汽向背炉狂涌坍缩
            for (int i = 0; i < 5; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 3.0D + rand.nextDouble() * 2.5D;
                double dy = (rand.nextDouble() - 0.5D) * 3.0D;
                double sx = furnacePos.x + Math.cos(ang) * r;
                double sy = furnacePos.y + dy;
                double sz = furnacePos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_FORGE_CRIMSON, 0.42F, 0.07F, 13, 0.0F),
                        sx, sy, sz,
                        (furnacePos.x - sx) * 0.12D, (furnacePos.y - sy) * 0.12D, (furnacePos.z - sz) * 0.12D);
            }
            if (boss.tickCount % 2 == 0) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 2.6D + rand.nextDouble() * 1.4D;
                double gx = furnacePos.x + Math.cos(ang) * r;
                double gy = furnacePos.y + (rand.nextDouble() - 0.5D) * 1.8D;
                double gz = furnacePos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.gear(HephaestusEntity.COLOR_MOLTEN_GOLD,
                                HephaestusEntity.COLOR_FORGE_CRIMSON, 0.32F, 0.06F, 14, 0.0F),
                        gx, gy, gz,
                        (furnacePos.x - gx) * 0.11D, (furnacePos.y - gy) * 0.11D, (furnacePos.z - gz) * 0.11D);
            }
            if (boss.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.arc(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MAGMA_ORANGE, 0.95F, 6),
                        furnacePos.x + (rand.nextDouble() - 0.5D) * 2.0D,
                        furnacePos.y + (rand.nextDouble() - 0.5D) * 1.8D,
                        furnacePos.z + (rand.nextDouble() - 0.5D) * 2.0D,
                        0.0D, 0.04D, 0.0D);
            }
            emitSteamJet(level, rand, shoulderL, 0.50F, 1.35F, 0.16D);
            emitSteamJet(level, rand, shoulderR, 0.50F, 1.35F, 0.16D);
        } else {
            // 过载爆发余波：炉心与胸口向外喷涌烈焰与滚烫蒸汽
            for (int i = 0; i < 3; i++) {
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_FORGE_CRIMSON, 0.44F, 0.08F, 15, -0.025F),
                        furnacePos.x + (rand.nextDouble() - 0.5D) * 1.6D,
                        furnacePos.y + (rand.nextDouble() - 0.5D) * 1.2D,
                        furnacePos.z + (rand.nextDouble() - 0.5D) * 1.6D,
                        (rand.nextDouble() - 0.5D) * 0.12D, 0.14D, (rand.nextDouble() - 0.5D) * 0.12D);
            }
            emitSteamJet(level, rand, chestPos, 0.52F, 1.30F, 0.12D);
        }
    }

    private static void emitPlateBreakFx(ClientLevel level, RandomSource rand,
                                         Vec3 chestPos, Vec3 shoulderL, Vec3 shoulderR) {
        Vec3 anchor = rand.nextInt(3) == 0 ? chestPos : (rand.nextBoolean() ? shoulderL : shoulderR);
        level.addParticle(
                TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                        HephaestusEntity.COLOR_MAGMA_ORANGE, 0.26F, 0.04F, 14, 0.045F),
                anchor.x + (rand.nextDouble() - 0.5D) * 1.2D,
                anchor.y + (rand.nextDouble() - 0.5D) * 0.8D,
                anchor.z + (rand.nextDouble() - 0.5D) * 1.2D,
                (rand.nextDouble() - 0.5D) * 0.18D, 0.12D, (rand.nextDouble() - 0.5D) * 0.18D);
        level.addParticle(
                TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                        HephaestusEntity.COLOR_STEAM_MIST, 0.45F, 1.15F, 18, -0.02F),
                anchor.x, anchor.y, anchor.z,
                (rand.nextDouble() - 0.5D) * 0.08D, 0.10D, (rand.nextDouble() - 0.5D) * 0.08D);
    }

    private static void emitMagmaVolleyFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 shoulderL, Vec3 shoulderR, Vec3 fistL, Vec3 fistR,
                                          boolean windingUp) {
        // 锻炉熔弹齐射：双肩炮口持续吐出白热锻火与高压炮烟，蓄力期收缩聚能环
        for (Vec3 shoulder : new Vec3[]{shoulderL, shoulderR}) {
            for (int i = 0; i < (windingUp ? 3 : 2); i++) {
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MAGMA_ORANGE, 0.36F, 0.07F, 13, -0.022F),
                        shoulder.x + (rand.nextDouble() - 0.5D) * 0.8D,
                        shoulder.y + 0.3D + (rand.nextDouble() - 0.5D) * 0.5D,
                        shoulder.z + (rand.nextDouble() - 0.5D) * 0.8D,
                        (rand.nextDouble() - 0.5D) * 0.07D, 0.12D, (rand.nextDouble() - 0.5D) * 0.07D);
            }
            if (boss.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(HephaestusEntity.COLOR_MAGMA_ORANGE,
                                HephaestusEntity.COLOR_FURNACE_WHITE, windingUp ? 1.10F : 0.45F,
                                windingUp ? 0.25F : 1.45F, 8),
                        shoulder.x, shoulder.y + 0.25D, shoulder.z, 0.0D, 0.04D, 0.0D);
            }
            emitSteamJet(level, rand, shoulder, 0.44F, 1.18F, 0.14D);
        }
        if (boss.tickCount % 2 == 0) {
            Vec3 fist = (boss.tickCount % 4 == 0) ? fistL : fistR;
            level.addParticle(
                    TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_MOLTEN_GOLD, 0.24F, 0.04F, 12, 0.035F),
                    fist.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    fist.y,
                    fist.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    (rand.nextDouble() - 0.5D) * 0.14D, 0.10D, (rand.nextDouble() - 0.5D) * 0.14D);
        }
    }

    private static void emitSteamCannonFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 chestPos, Vec3 furnacePos, Vec3 shoulderL, Vec3 shoulderR,
                                          boolean windingUp) {
        // 高压蒸汽炮束：胸口炉膛强力内吸白热能量与电弧，双肩与背炉高压泄气
        if (windingUp) {
            for (int i = 0; i < 4; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 1.6D + rand.nextDouble() * 1.4D;
                double sy = chestPos.y + (rand.nextDouble() - 0.5D) * 1.4D;
                double sx = chestPos.x + Math.cos(ang) * r;
                double sz = chestPos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MAGMA_ORANGE, 0.34F, 0.06F, 10, 0.0F),
                        sx, sy, sz,
                        (chestPos.x - sx) * 0.16D, (chestPos.y - sy) * 0.16D, (chestPos.z - sz) * 0.16D);
            }
            if (boss.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.arc(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MOLTEN_GOLD, 0.85F, 5),
                        chestPos.x + (rand.nextDouble() - 0.5D) * 1.2D,
                        chestPos.y + (rand.nextDouble() - 0.5D) * 1.0D,
                        chestPos.z + (rand.nextDouble() - 0.5D) * 1.2D,
                        0.0D, 0.02D, 0.0D);
            }
            if (boss.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(HephaestusEntity.COLOR_STEAM_WHITE,
                                HephaestusEntity.COLOR_FURNACE_WHITE, 1.55F, 0.30F, 8),
                        chestPos.x, chestPos.y, chestPos.z, 0.0D, 0.0D, 0.0D);
            }
        } else {
            emitSteamJet(level, rand, chestPos, 0.65F, 1.65F, 0.12D);
        }
        emitSteamJet(level, rand, shoulderL, 0.48F, 1.28F, 0.15D);
        emitSteamJet(level, rand, shoulderR, 0.48F, 1.28F, 0.15D);
        if (boss.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_BRASS_BRONZE,
                            HephaestusEntity.COLOR_FURNACE_WHITE, 0.28F, 0.05F, 14, -0.01F),
                    furnacePos.x + (rand.nextDouble() - 0.5D) * 1.0D,
                    furnacePos.y + (rand.nextDouble() - 0.5D) * 0.8D,
                    furnacePos.z + (rand.nextDouble() - 0.5D) * 1.0D,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.08D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
    }

    private static void emitGearBarrageFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                          Vec3 chestPos, Vec3 fistL, Vec3 fistR, boolean windingUp) {
        // 熔炉齿轮弹幕：双拳与胸口高频爆出高速旋转的黄铜机械齿轮与锻造火星
        Vec3 anchor = (boss.tickCount % 3 == 0) ? chestPos : ((boss.tickCount % 2 == 0) ? fistL : fistR);
        for (int i = 0; i < (windingUp ? 3 : 2); i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_BRASS_BRONZE,
                            HephaestusEntity.COLOR_MAGMA_ORANGE, 0.32F, 0.06F, 14, 0.015F),
                    anchor.x + Math.cos(ang) * 0.85D,
                    anchor.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    anchor.z + Math.sin(ang) * 0.85D,
                    Math.cos(ang) * 0.12D, 0.05D, Math.sin(ang) * 0.12D);
        }
        if (boss.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_MOLTEN_GOLD, 0.26F, 0.04F, 11, 0.035F),
                    anchor.x + (rand.nextDouble() - 0.5D) * 1.0D,
                    anchor.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    anchor.z + (rand.nextDouble() - 0.5D) * 1.0D,
                    (rand.nextDouble() - 0.5D) * 0.18D, 0.10D, (rand.nextDouble() - 0.5D) * 0.18D);
        }
    }

    private static void emitVulnerableVentFx(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                             Vec3 furnacePos, Vec3 chestPos, Vec3 shoulderL, Vec3 shoulderR) {
        if (boss.tickCount % 2 == 0) {
            Vec3 vent = (boss.tickCount % 4 == 0) ? shoulderL : shoulderR;
            level.addParticle(
                    TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_PRESSURE_CYAN, 0.48F, 1.28F, 18, -0.024F),
                    vent.x + (rand.nextDouble() - 0.5D) * 0.5D,
                    vent.y + (rand.nextDouble() - 0.5D) * 0.4D,
                    vent.z + (rand.nextDouble() - 0.5D) * 0.5D,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.11D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
        if (boss.tickCount % 3 == 0) {
            Vec3 origin = rand.nextBoolean() ? furnacePos : chestPos;
            level.addParticle(
                    TechParticleOptions.arc(0xFFFFFF, HephaestusEntity.COLOR_PRESSURE_CYAN,
                            0.72F + rand.nextFloat() * 0.30F, 6),
                    origin.x + (rand.nextDouble() - 0.5D) * 1.6D,
                    origin.y + (rand.nextDouble() - 0.5D) * 1.2D,
                    origin.z + (rand.nextDouble() - 0.5D) * 1.6D,
                    0.0D, 0.03D, 0.0D);
        }
        if (boss.tickCount % 5 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_MOLTEN_GOLD,
                            HephaestusEntity.COLOR_PRESSURE_CYAN, 0.26F, 0.05F, 16, 0.03F),
                    furnacePos.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    furnacePos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    furnacePos.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    Math.cos(ang) * 0.11D, 0.10D, Math.sin(ang) * 0.11D);
        }
    }

    private static void emitFootstepSteam(ClientLevel level, RandomSource rand, Vec3 foot) {
        // 沉重机械脚步：脚踝活塞贴地喷出一圈工业白蒸汽 + 碎火花
        for (int i = 0; i < 6; i++) {
            double ang = i * (Math.PI / 3.0D) + rand.nextDouble() * 0.35D;
            level.addParticle(
                    TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_STEAM_MIST, 0.42F, 1.10F, 18, -0.008F),
                    foot.x + Math.cos(ang) * 0.85D,
                    foot.y + 0.18D,
                    foot.z + Math.sin(ang) * 0.85D,
                    Math.cos(ang) * 0.09D, 0.025D, Math.sin(ang) * 0.09D);
        }
        for (int i = 0; i < 3; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_MAGMA_ORANGE, 0.18F, 0.03F, 10, 0.035F),
                    foot.x + Math.cos(ang) * 0.7D,
                    foot.y + 0.12D,
                    foot.z + Math.sin(ang) * 0.7D,
                    Math.cos(ang) * 0.12D, 0.08D, Math.sin(ang) * 0.12D);
        }
    }

    private static void emitForgeAmbient(ClientLevel level, RandomSource rand, HephaestusEntity boss,
                                         int phase, boolean p3Open, Vec3 furnacePos, Vec3 chestPos, Vec3 headPos,
                                         Vec3 shoulderL, Vec3 shoulderR, Vec3 fistL, Vec3 fistR) {
        // 1. 双肩散热口常驻呼吸蒸汽与锻火火星（P2 蒸汽密度提高，P3 夹杂炽焰）
        int ventPeriod = phase >= 2 ? 3 : 6;
        if (boss.tickCount % ventPeriod == 0) {
            Vec3 vent = ((boss.tickCount / ventPeriod) % 2 == 0) ? shoulderL : shoulderR;
            emitSteamJet(level, rand, vent, phase >= 2 ? 0.44F : 0.34F, phase >= 2 ? 1.12F : 0.86F,
                    phase >= 2 ? 0.10D : 0.065D);
            if (phase >= 3 || rand.nextBoolean()) {
                level.addParticle(
                        TechParticleOptions.flame(HephaestusEntity.COLOR_FURNACE_WHITE,
                                HephaestusEntity.COLOR_MAGMA_ORANGE, 0.24F, 0.04F, 14, -0.018F),
                        vent.x + (rand.nextDouble() - 0.5D) * 0.45D,
                        vent.y + (rand.nextDouble() - 0.5D) * 0.35D,
                        vent.z + (rand.nextDouble() - 0.5D) * 0.45D,
                        (rand.nextDouble() - 0.5D) * 0.03D, 0.06D, (rand.nextDouble() - 0.5D) * 0.03D);
            }
        }

        // 2. 背部炉心：P1/P2 缓慢逸出锻火余烬与黄铜齿轮，P3 / 过载开盖后熊熊烈焰喷薄
        int furnacePeriod = p3Open ? 2 : 5;
        if (boss.tickCount % furnacePeriod == 0) {
            int flameCount = p3Open ? 2 : 1;
            for (int i = 0; i < flameCount; i++) {
                level.addParticle(
                        TechParticleOptions.flame(
                                p3Open ? HephaestusEntity.COLOR_FURNACE_WHITE : HephaestusEntity.COLOR_MOLTEN_GOLD,
                                p3Open ? HephaestusEntity.COLOR_FORGE_CRIMSON : HephaestusEntity.COLOR_MAGMA_ORANGE,
                                p3Open ? 0.36F : 0.24F, 0.05F, 16 + rand.nextInt(6), -0.020F),
                        furnacePos.x + (rand.nextDouble() - 0.5D) * 1.15D,
                        furnacePos.y + (rand.nextDouble() - 0.5D) * 0.90D,
                        furnacePos.z + (rand.nextDouble() - 0.5D) * 0.95D,
                        (rand.nextDouble() - 0.5D) * 0.03D, p3Open ? 0.10D : 0.05D,
                        (rand.nextDouble() - 0.5D) * 0.03D);
            }
        }

        // 3. 机械锻炉自旋齿轮微粒（背部炉心与胸口排气缝）
        int gearPeriod = p3Open ? 5 : 9;
        if (boss.tickCount % gearPeriod == 0) {
            Vec3 anchor = rand.nextBoolean() ? furnacePos : chestPos;
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.65D + rand.nextDouble() * 0.65D;
            level.addParticle(
                    TechParticleOptions.gear(HephaestusEntity.COLOR_BRASS_BRONZE,
                            p3Open ? HephaestusEntity.COLOR_FORGE_CRIMSON : HephaestusEntity.COLOR_MOLTEN_GOLD,
                            0.20F + rand.nextFloat() * 0.09F, 0.04F, 20 + rand.nextInt(8), -0.005F),
                    anchor.x + Math.cos(ang) * r,
                    anchor.y + (rand.nextDouble() - 0.5D) * 0.7D,
                    anchor.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.030D, (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 4. 双拳熔岩缝隙垂落余烬火星
        if (boss.tickCount % 4 == 0) {
            Vec3 fist = ((boss.tickCount / 4) % 2 == 0) ? fistL : fistR;
            level.addParticle(
                    TechParticleOptions.spark(HephaestusEntity.COLOR_FURNACE_WHITE,
                            HephaestusEntity.COLOR_MAGMA_ORANGE, 0.19F, 0.03F, 14, 0.035F),
                    fist.x + (rand.nextDouble() - 0.5D) * 1.05D,
                    fist.y + (rand.nextDouble() - 0.5D) * 0.75D,
                    fist.z + (rand.nextDouble() - 0.5D) * 1.05D,
                    (rand.nextDouble() - 0.5D) * 0.03D, -0.02D, (rand.nextDouble() - 0.5D) * 0.03D);
        }

        // 5. 头部排气口间歇冒出高空炉烟蒸汽
        if (boss.tickCount % (p3Open ? 6 : 12) == 0) {
            level.addParticle(
                    TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                            HephaestusEntity.COLOR_STEAM_MIST, 0.36F, 0.92F, 22, -0.018F),
                    headPos.x + (rand.nextDouble() - 0.5D) * 0.5D,
                    headPos.y + 0.35D,
                    headPos.z + (rand.nextDouble() - 0.5D) * 0.5D,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.07D, (rand.nextDouble() - 0.5D) * 0.02D);
        }
    }

    private static void emitSteamJet(ClientLevel level, RandomSource rand, Vec3 origin,
                                     float startScale, float endScale, double upSpeed) {
        level.addParticle(
                TechParticleOptions.steam(HephaestusEntity.COLOR_STEAM_WHITE,
                        HephaestusEntity.COLOR_STEAM_MIST, startScale, endScale, 18 + rand.nextInt(6), -0.020F),
                origin.x + (rand.nextDouble() - 0.5D) * 0.42D,
                origin.y + (rand.nextDouble() - 0.5D) * 0.32D,
                origin.z + (rand.nextDouble() - 0.5D) * 0.42D,
                (rand.nextDouble() - 0.5D) * 0.055D, upSpeed + rand.nextDouble() * 0.045D,
                (rand.nextDouble() - 0.5D) * 0.055D);
    }
}
