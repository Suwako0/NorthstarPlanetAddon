package com.suwako.northstarplanetaddon.venus.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEclipse;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeDuel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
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
        final Vec3[] tips = new Vec3[4];
        final Vec3[] previous = new Vec3[4];
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private static final List<AphroditeEntity> FIELDS = new ArrayList<>();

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
            case "pinion_left_1" -> cache.tips[0] = worldPos;
            case "pinion_right_1" -> cache.tips[1] = worldPos;
            case "pinion_left_2" -> cache.tips[2] = worldPos;
            case "pinion_right_2" -> cache.tips[3] = worldPos;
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
            FIELDS.clear();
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
        FIELDS.clear();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof AphroditeEntity queen && queen.isAlive() && !queen.isDormant()) {
                switch (queen.getAction()) {
                    case AphroditeEntity.ACTION_ECLIPSE, AphroditeEntity.ACTION_PLUMES,
                            AphroditeEntity.ACTION_COMETS -> FIELDS.add(queen);
                }
                tickAphrodite(level, queen);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
        FIELDS.clear();
    }

    // World-space telegraph survives camera turns and late tracking. No per-tick packets.
    @SubscribeEvent
    public static void renderFields(RenderLevelStageEvent event) {
        if (FIELDS.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var buffers = mc.renderBuffers().bufferSource();
        var stack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        for (AphroditeEntity queen : FIELDS) {
            if (!queen.isAlive() || queen.level() != mc.level) continue;
            Vec3 center = queen.arenaCenter();
            float age = mc.level.getGameTime() - queen.actionStart() + partial;
            stack.pushPose();
            stack.translate(center.x - camera.x, center.y - camera.y + 0.12, center.z - camera.z);
            Matrix4f m = stack.last().pose();
            if (queen.getAction() == AphroditeEntity.ACTION_PLUMES) {
                drawPlumes(m, vc, age, (float) (queen.getY() - center.y + 4), queen.yBodyRot);
            } else if (queen.getAction() == AphroditeEntity.ACTION_COMETS) {
                drawComet(m, vc, age);
            } else if (queen.getAction() == AphroditeEntity.ACTION_ECLIPSE) {
                drawEclipse(m, vc, age);
            }
            stack.popPose();
        }
        buffers.endBatch(RenderType.lightning());
    }

    private static void drawEclipse(Matrix4f m, VertexConsumer vc, float age) {
        if (age < AphroditeEclipse.INNER_TICK) {
            boolean outer = age < AphroditeEclipse.OUTER_TICK;
            float progress = outer ? age / AphroditeEclipse.OUTER_TICK
                    : (age - AphroditeEclipse.OUTER_TICK) / (AphroditeEclipse.INNER_TICK - AphroditeEclipse.OUTER_TICK);
            drawWarning(m, vc, outer, Mth.clamp(progress, 0, 1));
        }
        drawImpact(m, vc, true, age - AphroditeEclipse.OUTER_TICK);
        drawImpact(m, vc, false, age - AphroditeEclipse.INNER_TICK);
    }

    private static void drawPlumes(Matrix4f pose, VertexConsumer vc, float age, float height, float yaw) {
        pose = new Matrix4f(pose).rotateY(-yaw * Mth.DEG_TO_RAD);
        for (int wave = 0; wave < 2; wave++) {
            float time = age - 16 - wave * 12;
            if (time < 0 || time > 11) continue;
            // 黄金角均匀铺满圆盘。羽片从左右翼尖展开，羽轴和两侧羽枝随飞行方向旋转。
            for (int i = 0; i < 72; i++) {
                float angle = i * 2.399963F + wave * 1.6F;
                float radius = AphroditeDuel.RAIN_RADIUS * Mth.sqrt((i + .5F) / 72);
                float dx = radius * Mth.cos(angle), dz = radius * Mth.sin(angle);
                float start = Math.copySign(3.2F, dx);
                float t = Mth.clamp((time - i % 5 * .32F) / (10 - i % 5 * .32F), 0, 1);
                if (t <= 0) continue;
                float x = Mth.lerp(t, start, dx), z = t * dz, y = height * (1 - t * t);
                float alpha = Math.min(1, 11 - time);
                Matrix4f m = new Matrix4f(pose).translate(x, y, z)
                        .rotateY((float) Math.atan2(dx - start, dz))
                        .rotateX(-(float) Math.atan2(Math.hypot(dx - start, dz), height * 2 * t))
                        .rotateY(i + time * .13F);
                TechVfxRenderer.drawDiamondPrism3D(m, vc, 0, .58F, 0, .046F, .75F, 0xFFE580, 0xFFFFFF, alpha);
                for (int side = -1; side <= 1; side += 2) {
                    Matrix4f vane = new Matrix4f(m).rotateZ(side * -.28F);
                    for (int j = 0; j < 3; j++) {
                        TechVfxRenderer.drawDiamondPrism3D(vane, vc, side * -.034F * j, .34F + j * .24F, 0,
                                .088F, .3F, 0x45E9FF, 0xEBFFFF, alpha * .86F);
                    }
                }
            }
        }
    }

    private static void drawComet(Matrix4f pose, VertexConsumer vc, float age) {
        float since = age - AphroditeDuel.COMET_START;
        if (since < 0 || since >= AphroditeDuel.COMET_INTERVAL * AphroditeDuel.COMET_COUNT) return;
        float t = (since % AphroditeDuel.COMET_INTERVAL) / AphroditeDuel.COMET_FLIGHT;
        if (t >= 1) return;
        float y = 19 * (1 - t * t);
        TechVfxRenderer.drawRing(pose, vc, .06F, 0, AphroditeDuel.COMET_RADIUS, 48, 0xB0FF32, .11F + .19F * t);
        for (int i = 0; i < 9; i++) {
            float a = i * 2.4F + age * .29F;
            float r = 1 - i / 10F;
            TechVfxRenderer.drawDiamondPrism3D(pose, vc, .66F * Mth.cos(a), y + .42F * i, .66F * Mth.sin(a),
                    r * .62F, r * 1.8F, 0x8CFA19, 0xFAFFA0, r * .8F);
        }
        Matrix4f core = new Matrix4f(pose).translate(0, y, 0).rotateY(age * .28F).rotateZ(age * .32F);
        TechVfxRenderer.drawDiamondPrism3D(core, vc, 0, 0, 0, 1, 1.35F, 0x640BBB, 0xD8FF4A, 1);
        TechVfxRenderer.drawStar3D(core, vc, 0, 0, 0, 1.46F, .7F, 0xCCFF33, .94F);
    }

    private static void drawWarning(Matrix4f m, VertexConsumer vc, boolean outer, float progress) {
        float split = AphroditeEclipse.SPLIT;
        float edge = AphroditeEclipse.RADIUS;
        float inner = outer ? split : 0;
        float radius = outer ? edge : split;
        int cyan = AphroditeEntity.COLOR_PHOSPHOROS_CYAN;
        int gold = AphroditeEntity.COLOR_PHOSPHOROS_GOLD;
        int danger = 0xFF613D;
        // Only the damaging region has a solid fill. The moving dashes meet the boundary at impact.
        TechVfxRenderer.drawRing(m, vc, 0, inner, radius, 96, danger, 0.18F + progress * 0.24F);
        TechVfxRenderer.drawRing(m, vc, 0.03F, split - 0.13F, split + 0.13F, 96, gold, 0.98F);
        TechVfxRenderer.drawRing(m, vc, 0.03F, edge - 0.15F, edge, 96, outer ? danger : cyan, 0.86F);
        TechVfxRenderer.drawSegmentedRing(m, vc, 0.05F, split + (outer ? -0.7F : 0.35F),
                split + (outer ? -0.35F : 0.7F), 36, 0.78F, progress, cyan, 0.9F);
        float sweep = Mth.lerp(progress, outer ? edge : 0.4F, split);
        TechVfxRenderer.drawSegmentedRing(m, vc, 0.06F, sweep - 0.33F, sweep, 48, 0.8F,
                -progress, gold, 0.96F);
        for (int i = 0; i < 16; ++i) {
            float a = i * Mth.TWO_PI / 16;
            TechVfxRenderer.drawDiamondPrism3D(m, vc, Mth.cos(a) * split, 0.75F,
                    Mth.sin(a) * split, 0.16F, 0.45F + 0.52F * progress, gold, 0xFFFFFF, 0.82F);
        }
    }

    private static void drawImpact(Matrix4f m, VertexConsumer vc, boolean outer, float age) {
        if (age < 0 || age >= 10) return;
        float fade = 1 - age / 10;
        float inner = outer ? AphroditeEclipse.SPLIT : 0;
        float radius = outer ? AphroditeEclipse.RADIUS : AphroditeEclipse.SPLIT;
        TechVfxRenderer.drawRing(m, vc, 0.09F, inner, radius, 96, 0xFFEDAE, fade * 0.55F);
        for (int i = 0; i < 24; i++) {
            float angle = i * Mth.TWO_PI / 24;
            float r = Mth.lerp(i % 2 == 0 ? 0.84F : 0.38F, inner, radius);
            float h = (i % 3 == 0 ? 6 : 3) * fade;
            TechVfxRenderer.drawDiamondPrism3D(m, vc, Mth.cos(angle) * r, h, Mth.sin(angle) * r,
                    0.42F * fade, h, AphroditeEntity.COLOR_PHOSPHOROS_CYAN, 0xFFFFFF, fade);
        }
    }

    private static void tickAphrodite(ClientLevel level, AphroditeEntity queen) {
        RandomSource rand = level.random;
        BoneCache bones = CACHE.get(queen.getId());
        if (bones != null && level.getGameTime() - bones.lastSeenTick > 2) bones = null;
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

        // Sample once per game tick. Skip gaps from teleportation and off-screen tracking.
        if (bones != null) {
            for (int i = 0; i < bones.tips.length; ++i) {
                Vec3 now = bones.tips[i], last = bones.previous[i];
                bones.previous[i] = now;
                if (last == null || now == null || queen.getAction() == AphroditeEntity.ACTION_NONE) continue;
                double distance = now.distanceToSqr(last);
                if (distance < 0.015 || distance > 9) continue;
                int steps = distance > 0.36 ? 2 : 1;
                for (int j = 0; j < steps; ++j) {
                    Vec3 point = last.lerp(now, (j + 1.0) / steps);
                    level.addParticle(TechParticleOptions.star(c0, c1, 0.18F, 0.018F, 8, 0),
                            point.x, point.y, point.z, 0, 0.008, 0);
                }
            }
        }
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
