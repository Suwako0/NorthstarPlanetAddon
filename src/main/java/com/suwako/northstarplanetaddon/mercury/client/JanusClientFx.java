package com.suwako.northstarplanetaddon.mercury.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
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
 * 雅努斯客户端常驻与骨骼追踪特效（冰与火交织风格：昼形态烈焰、夜形态雪花）。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.mercury.client.renderer.JanusRenderer} 每帧回填
 * 胸口日轮核（{@code chest}）、头顶光环（{@code halo}）、长枪枪尖（{@code spear_tip}）、
 * 浮空石座（{@code base_ring}）、肩甲（{@code pauldron_*}）与金链末端（{@code chain16}）的实时世界坐标；
 * 本类在客户端每 tick 按昼/夜形态、破防状态与技能动作，发射火焰与雪花交织粒子。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class JanusClientFx {

    private static final class BoneCache {
        Vec3 chest;
        Vec3 head;
        Vec3 halo;
        Vec3 spearTip;
        Vec3 baseRing;
        Vec3 pauldronL;
        Vec3 pauldronR;
        Vec3 chainTip;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private JanusClientFx() {
    }

    public static void updateBone(JanusEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > 144.0D) {
            return; // 过滤 GUI / 刷怪蛋预览等非世界渲染
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "chest" -> cache.chest = worldPos;
            case "head" -> cache.head = worldPos;
            case "halo" -> cache.halo = worldPos;
            case "spear_tip" -> cache.spearTip = worldPos;
            case "base_ring" -> cache.baseRing = worldPos;
            case "pauldron_left" -> cache.pauldronL = worldPos;
            case "pauldron_right" -> cache.pauldronR = worldPos;
            case "chain16" -> cache.chainTip = worldPos;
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
            if (entity instanceof JanusEntity janus && janus.isAlive()) {
                tickJanus(level, janus);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickJanus(ClientLevel level, JanusEntity janus) {
        RandomSource rand = level.random;
        // 视野剥夺隐形期间仅保留极稀薄的寒雾微迹，避免破坏隐身机制
        if (janus.isInvisible()) {
            if (janus.tickCount % 10 == 0) {
                level.addParticle(
                        TechParticleOptions.glowTranslucent(
                                JanusEntity.COLOR_FROST_INDIGO, JanusEntity.COLOR_FROST_CYAN,
                                0.18F, 0.36F, 14, -0.005F),
                        janus.getX() + (rand.nextDouble() - 0.5D) * 0.8D,
                        janus.getY() + 0.6D + rand.nextDouble() * 1.4D,
                        janus.getZ() + (rand.nextDouble() - 0.5D) * 0.8D,
                        0.0D, 0.01D, 0.0D);
            }
            return;
        }

        BoneCache bones = CACHE.get(janus.getId());
        Vec3 base = janus.position();
        Vec3 chestPos = bones != null && bones.chest != null ? bones.chest : base.add(0.0D, 2.8D, 0.0D);
        Vec3 headPos = bones != null && bones.head != null ? bones.head : base.add(0.0D, 3.45D, 0.0D);
        Vec3 haloPos = bones != null && bones.halo != null ? bones.halo : base.add(0.0D, 3.95D, 0.0D);
        Vec3 spearTip = bones != null && bones.spearTip != null ? bones.spearTip : base.add(1.05D, 4.1D, 0.0D);
        Vec3 baseRing = bones != null && bones.baseRing != null ? bones.baseRing : base.add(0.0D, 0.35D, 0.0D);
        Vec3 chainTip = bones != null && bones.chainTip != null ? bones.chainTip : base.add(-1.05D, 0.45D, 0.0D);

        boolean day = janus.isDayFormSynced();
        boolean exposed = janus.isExposedSynced();
        int action = janus.getAction();

        // 1. 形态切换演出：强烈冰火双螺旋环绕全身旋转交汇
        if (action == JanusEntity.ACTION_FORM_SWITCH) {
            emitFormSwitchVortex(level, rand, janus, chestPos, haloPos);
            return;
        }

        // 2. 破防期（温度错配 / 昼夜交替窗口）：冰火热冲击短路电弧 + 冷热蒸汽 + 冰火飞溅
        if (exposed) {
            emitExposedThermalShock(level, rand, janus, chestPos, headPos, day);
        }

        // 3. 招式动作专属骨骼粒子
        switch (action) {
            case JanusEntity.ACTION_CORONA -> emitCoronaActionFx(level, rand, janus, chestPos, spearTip, baseRing);
            case JanusEntity.ACTION_METEOR -> emitMeteorActionFx(level, rand, janus, spearTip, haloPos);
            case JanusEntity.ACTION_FREEZE -> emitFreezeActionFx(level, rand, janus, chestPos, spearTip, baseRing);
            case JanusEntity.ACTION_ICE_SPIKE -> emitIceSpikeActionFx(level, rand, janus, spearTip, chestPos);
            case JanusEntity.ACTION_BLINK -> emitBlinkSwirlFx(level, rand, chestPos, day);
            default -> {
            }
        }

        // 4. 常驻形态氛围：昼形态以跃动火焰为主、点缀微弱霜雪余韵；夜形态以飘飞雪花为主、点缀微弱余烬星点
        if (day) {
            emitDayAmbient(level, rand, janus, chestPos, haloPos, spearTip, baseRing, chainTip, bones);
        } else {
            emitNightAmbient(level, rand, janus, chestPos, haloPos, spearTip, baseRing, chainTip, bones);
        }
    }

    private static void emitFormSwitchVortex(ClientLevel level, RandomSource rand, JanusEntity janus,
                                             Vec3 chestPos, Vec3 haloPos) {
        double baseAng = janus.tickCount * 0.48D;
        for (int i = 0; i < 3; i++) {
            double ang = baseAng + i * (Math.PI * 2.0D / 3.0D);
            double r = 1.35D + rand.nextDouble() * 0.45D;
            double dy = (rand.nextDouble() - 0.5D) * 1.8D;
            // 烈焰链
            double fx = chestPos.x + Math.cos(ang) * r;
            double fz = chestPos.z + Math.sin(ang) * r;
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                            0.30F, 0.05F, 12, -0.015F),
                    fx, chestPos.y + dy, fz,
                    -Math.sin(ang) * 0.10D, 0.06D, Math.cos(ang) * 0.10D);
            // 霜雪链（反相位 180°）
            double sx = chestPos.x + Math.cos(ang + Math.PI) * r;
            double sz = chestPos.z + Math.sin(ang + Math.PI) * r;
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.28F, 0.05F, 14, 0.004F),
                    sx, chestPos.y - dy * 0.8D, sz,
                    Math.sin(ang) * 0.10D, 0.03D, -Math.cos(ang) * 0.10D);
        }
        if (janus.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(JanusEntity.COLOR_SOLAR_GOLD, JanusEntity.COLOR_FROST_CYAN,
                            0.45F, 1.35F, 9),
                    haloPos.x, haloPos.y, haloPos.z, 0.0D, 0.02D, 0.0D);
        }
    }

    private static void emitExposedThermalShock(ClientLevel level, RandomSource rand, JanusEntity janus,
                                                Vec3 chestPos, Vec3 headPos, boolean day) {
        // 高对比度冰火对冲电弧（提示玩家当前为破防输出窗口）
        if (janus.tickCount % 3 == 0) {
            Vec3 origin = rand.nextBoolean() ? chestPos : headPos;
            int c0 = rand.nextBoolean() ? JanusEntity.COLOR_FROST_CYAN : JanusEntity.COLOR_SOLAR_GOLD;
            level.addParticle(
                    TechParticleOptions.arc(0xFFFFFF, c0, 0.58F + rand.nextFloat() * 0.25F, 6),
                    origin.x + (rand.nextDouble() - 0.5D) * 1.1D,
                    origin.y + (rand.nextDouble() - 0.5D) * 0.9D,
                    origin.z + (rand.nextDouble() - 0.5D) * 1.1D,
                    0.0D, 0.03D, 0.0D);
        }
        // 热冲击冷热蒸汽
        if (janus.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.glowTranslucent(0xE8F8FF, 0xFFD9A6, 0.24F, 0.52F, 16, -0.025F),
                    chestPos.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.7D,
                    chestPos.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    (rand.nextDouble() - 0.5D) * 0.05D, 0.06D, (rand.nextDouble() - 0.5D) * 0.05D);
        }
        // 反向元素侵入碎屑（昼面破防渗出冰晶，夜面破防渗出火焰）
        if (janus.tickCount % 4 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            TechParticleOptions counterOpt = day
                    ? TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                    0.24F, 0.04F, 14, 0.015F)
                    : TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                    0.24F, 0.04F, 12, -0.02F);
            level.addParticle(counterOpt,
                    chestPos.x + Math.cos(ang) * 0.55D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.5D,
                    chestPos.z + Math.sin(ang) * 0.55D,
                    Math.cos(ang) * 0.09D, 0.06D, Math.sin(ang) * 0.09D);
        }
    }

    private static void emitCoronaActionFx(ClientLevel level, RandomSource rand, JanusEntity janus,
                                           Vec3 chestPos, Vec3 spearTip, Vec3 baseRing) {
        // 日冕爆发：枪尖喷涌烈焰，浮空底座向外横扫火环
        for (int i = 0; i < 3; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                            0.30F, 0.05F, 13, -0.015F),
                    baseRing.x + Math.cos(ang) * 1.25D,
                    baseRing.y + 0.15D,
                    baseRing.z + Math.sin(ang) * 1.25D,
                    Math.cos(ang) * 0.14D, 0.04D, Math.sin(ang) * 0.14D);
        }
        level.addParticle(
                TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_GOLD,
                        0.32F, 0.05F, 11, -0.02F),
                spearTip.x + (rand.nextDouble() - 0.5D) * 0.25D,
                spearTip.y + (rand.nextDouble() - 0.5D) * 0.25D,
                spearTip.z + (rand.nextDouble() - 0.5D) * 0.25D,
                (rand.nextDouble() - 0.5D) * 0.04D, 0.09D, (rand.nextDouble() - 0.5D) * 0.04D);
        if (janus.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(JanusEntity.COLOR_SOLAR_GOLD, JanusEntity.COLOR_SOLAR_FLAME,
                            0.35F, 1.15F, 8),
                    chestPos.x, chestPos.y, chestPos.z, 0.0D, 0.0D, 0.0D);
        }
    }

    private static void emitMeteorActionFx(ClientLevel level, RandomSource rand, JanusEntity janus,
                                           Vec3 spearTip, Vec3 haloPos) {
        // 陨石召唤：长枪枪尖向天空直冲烈焰束与赤金火星
        for (int i = 0; i < 2; i++) {
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_CRIMSON,
                            0.34F, 0.06F, 14, -0.025F),
                    spearTip.x + (rand.nextDouble() - 0.5D) * 0.28D,
                    spearTip.y,
                    spearTip.z + (rand.nextDouble() - 0.5D) * 0.28D,
                    (rand.nextDouble() - 0.5D) * 0.04D, 0.22D + rand.nextDouble() * 0.10D,
                    (rand.nextDouble() - 0.5D) * 0.04D);
        }
        if (janus.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.spark(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                            0.22F, 0.03F, 12, -0.01F),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 1.0D,
                    haloPos.y,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 1.0D,
                    0.0D, 0.18D, 0.0D);
        }
    }

    private static void emitFreezeActionFx(ClientLevel level, RandomSource rand, JanusEntity janus,
                                           Vec3 chestPos, Vec3 spearTip, Vec3 baseRing) {
        // 冻结领域：漫天旋飘六角雪花从底座与胸口向外扩散成暴风雪环
        for (int i = 0; i < 3; i++) {
            double ang = janus.tickCount * 0.28D + i * (Math.PI * 2.0D / 3.0D) + rand.nextDouble() * 0.5D;
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.30F, 0.06F, 18, 0.008F),
                    baseRing.x + Math.cos(ang) * 1.35D,
                    baseRing.y + 0.25D + rand.nextDouble() * 0.6D,
                    baseRing.z + Math.sin(ang) * 1.35D,
                    Math.cos(ang) * 0.14D, 0.025D, Math.sin(ang) * 0.14D);
        }
        level.addParticle(
                TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_BLUE,
                        0.26F, 0.04F, 15, 0.005F),
                spearTip.x + (rand.nextDouble() - 0.5D) * 0.3D,
                spearTip.y + (rand.nextDouble() - 0.5D) * 0.3D,
                spearTip.z + (rand.nextDouble() - 0.5D) * 0.3D,
                (rand.nextDouble() - 0.5D) * 0.06D, 0.03D, (rand.nextDouble() - 0.5D) * 0.06D);
        if (janus.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(JanusEntity.COLOR_FROST_CYAN, JanusEntity.COLOR_FROST_WHITE,
                            0.35F, 1.20F, 9),
                    chestPos.x, chestPos.y, chestPos.z, 0.0D, 0.0D, 0.0D);
        }
    }

    private static void emitIceSpikeActionFx(ClientLevel level, RandomSource rand, JanusEntity janus,
                                             Vec3 spearTip, Vec3 chestPos) {
        // 冰刺突袭：枪尖凝聚锐利冰晶火花与雪花脉冲
        for (int i = 0; i < 3; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.75D + rand.nextDouble() * 0.55D;
            double sx = spearTip.x + Math.cos(ang) * r;
            double sy = spearTip.y + (rand.nextDouble() - 0.5D) * 0.6D;
            double sz = spearTip.z + Math.sin(ang) * r;
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.24F, 0.04F, 10, 0.0F),
                    sx, sy, sz,
                    (spearTip.x - sx) * 0.16D, (spearTip.y - sy) * 0.16D, (spearTip.z - sz) * 0.16D);
        }
        if (janus.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.spark(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.22F, 0.03F, 9, 0.0F),
                    chestPos.x + (rand.nextDouble() - 0.5D) * 0.8D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    chestPos.z + (rand.nextDouble() - 0.5D) * 0.8D,
                    0.0D, 0.05D, 0.0D);
        }
    }

    private static void emitBlinkSwirlFx(ClientLevel level, RandomSource rand, Vec3 chestPos, boolean day) {
        for (int i = 0; i < 2; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            TechParticleOptions primary = day
                    ? TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                    0.26F, 0.04F, 10, -0.01F)
                    : TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                    0.26F, 0.04F, 12, 0.004F);
            level.addParticle(primary,
                    chestPos.x + Math.cos(ang) * 0.9D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 1.0D,
                    chestPos.z + Math.sin(ang) * 0.9D,
                    -Math.sin(ang) * 0.09D, 0.03D, Math.cos(ang) * 0.09D);
        }
    }

    /** 昼形态常驻：跃动日冕火舌为主 + 少量冰晶雪花微光呼应双面冰火交织。 */
    private static void emitDayAmbient(ClientLevel level, RandomSource rand, JanusEntity janus,
                                       Vec3 chestPos, Vec3 haloPos, Vec3 spearTip, Vec3 baseRing,
                                       Vec3 chainTip, BoneCache bones) {
        // 胸口日轮与头顶光环升腾火焰火舌
        if (janus.tickCount % 2 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.42D + rand.nextDouble() * 0.55D;
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                            0.20F + rand.nextFloat() * 0.09F, 0.03F, 14 + rand.nextInt(6), -0.014F),
                    chestPos.x + Math.cos(ang) * r,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.55D,
                    chestPos.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.018D, 0.045D + rand.nextDouble() * 0.025D,
                    (rand.nextDouble() - 0.5D) * 0.018D);
        }

        // 长枪枪尖燃烧火苗
        if (janus.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_GOLD,
                            0.22F, 0.03F, 12, -0.012F),
                    spearTip.x + (rand.nextDouble() - 0.5D) * 0.16D,
                    spearTip.y + (rand.nextDouble() - 0.5D) * 0.14D,
                    spearTip.z + (rand.nextDouble() - 0.5D) * 0.16D,
                    (rand.nextDouble() - 0.5D) * 0.015D, 0.042D, (rand.nextDouble() - 0.5D) * 0.015D);
        }

        // 浮空石座外沿与肩甲火星
        if (janus.tickCount % 4 == 0) {
            double ang = janus.tickCount * 0.16D;
            level.addParticle(
                    TechParticleOptions.spark(JanusEntity.COLOR_SOLAR_GOLD, JanusEntity.COLOR_SOLAR_CRIMSON,
                            0.14F, 0.02F, 14, -0.008F),
                    baseRing.x + Math.cos(ang) * 1.15D,
                    baseRing.y + 0.15D,
                    baseRing.z + Math.sin(ang) * 1.15D,
                    0.0D, 0.038D, 0.0D);
        }

        // 头顶日轮光环炽光点缀
        if (janus.tickCount % 5 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_GOLD, JanusEntity.COLOR_SOLAR_FLAME,
                            0.16F, 0.02F, 13, -0.010F),
                    haloPos.x + Math.cos(ang) * 0.55D,
                    haloPos.y + 0.05D,
                    haloPos.z + Math.sin(ang) * 0.55D,
                    0.0D, 0.032D, 0.0D);
        }

        // 冰火交织细节：左手金链与背部偶尔逸散出一两枚微冷冰晶雪花，暗示隐藏的夜面
        if (janus.tickCount % 12 == 0) {
            Vec3 frostAnchor = (bones != null && bones.pauldronL != null && rand.nextBoolean())
                    ? bones.pauldronL : chainTip;
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.15F, 0.02F, 18, 0.005F),
                    frostAnchor.x + (rand.nextDouble() - 0.5D) * 0.35D,
                    frostAnchor.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    frostAnchor.z + (rand.nextDouble() - 0.5D) * 0.35D,
                    (rand.nextDouble() - 0.5D) * 0.02D, -0.012D, (rand.nextDouble() - 0.5D) * 0.02D);
        }
    }

    /** 夜形态常驻：晶莹飘落雪花为主 + 少量炽金余烬微光呼应双面冰火交织。 */
    private static void emitNightAmbient(ClientLevel level, RandomSource rand, JanusEntity janus,
                                         Vec3 chestPos, Vec3 haloPos, Vec3 spearTip, Vec3 baseRing,
                                         Vec3 chainTip, BoneCache bones) {
        // 环绕胸口与头顶光环缓飘自旋的六角雪花
        if (janus.tickCount % 2 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.55D + rand.nextDouble() * 0.85D;
            Vec3 anchor = rand.nextBoolean() ? haloPos : chestPos;
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_CYAN,
                            0.18F + rand.nextFloat() * 0.10F, 0.04F, 22 + rand.nextInt(10), 0.007F),
                    anchor.x + Math.cos(ang) * r,
                    anchor.y + (rand.nextDouble() - 0.3D) * 0.65D,
                    anchor.z + Math.sin(ang) * r,
                    -Math.sin(ang) * 0.022D, -0.016D - rand.nextDouble() * 0.012D, Math.cos(ang) * 0.022D);
        }

        // 长枪枪尖凝霜雪晶
        if (janus.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.snowflake(JanusEntity.COLOR_FROST_WHITE, JanusEntity.COLOR_FROST_BLUE,
                            0.19F, 0.03F, 18, 0.006F),
                    spearTip.x + (rand.nextDouble() - 0.5D) * 0.22D,
                    spearTip.y + (rand.nextDouble() - 0.5D) * 0.18D,
                    spearTip.z + (rand.nextDouble() - 0.5D) * 0.22D,
                    (rand.nextDouble() - 0.5D) * 0.02D, -0.015D, (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 浮空石座下方弥漫冰青寒雾 + 雪花环流
        if (janus.tickCount % 4 == 0) {
            double ang = -janus.tickCount * 0.14D;
            level.addParticle(
                    TechParticleOptions.glowTranslucent(JanusEntity.COLOR_FROST_CYAN, JanusEntity.COLOR_FROST_INDIGO,
                            0.22F, 0.44F, 20, 0.002F),
                    baseRing.x + Math.cos(ang) * 1.15D,
                    baseRing.y + 0.08D,
                    baseRing.z + Math.sin(ang) * 1.15D,
                    -Math.sin(ang) * 0.025D, -0.005D, Math.cos(ang) * 0.025D);
        }

        // 冰火交织细节：右肩与金链末端偶尔跃出一缕炽金余焰，暗示隐藏的昼面
        if (janus.tickCount % 12 == 0) {
            Vec3 fireAnchor = (bones != null && bones.pauldronR != null && rand.nextBoolean())
                    ? bones.pauldronR : chainTip;
            level.addParticle(
                    TechParticleOptions.flame(JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                            0.15F, 0.02F, 14, -0.012F),
                    fireAnchor.x + (rand.nextDouble() - 0.5D) * 0.30D,
                    fireAnchor.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    fireAnchor.z + (rand.nextDouble() - 0.5D) * 0.30D,
                    (rand.nextDouble() - 0.5D) * 0.015D, 0.032D, (rand.nextDouble() - 0.5D) * 0.015D);
        }
    }
}
