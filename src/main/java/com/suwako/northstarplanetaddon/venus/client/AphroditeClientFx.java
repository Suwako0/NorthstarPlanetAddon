package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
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
 * 阿佛洛狄忒 · 硫之女王客户端常驻与骨骼追踪紫绿酸液特效。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.venus.client.renderer.AphroditeRenderer} 每帧回填
 * 皇冠（{@code crown}）、硫晶核（{@code sulfur_core}）、双酸囊（{@code sac_left} / {@code sac_right}）、
 * 双手（{@code hand_left} / {@code hand_right}）、酸液裙摆（{@code skirt_3}）与发梢（{@code hair_*_tip}）
 * 的实时世界坐标；本类在客户端每 tick 按阶段（P1 酸潮 / P2 结茧 / P3 巨大化女王）、招式前摇、
 * 开窗/过载与狂暴危急状态精确发射紫绿酸液液滴、沸腾酸泡、腐蚀毒雾与生物电弧。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class AphroditeClientFx {

    /** P3 巨大化女王高约 12 格，取 20 格半径过滤 GUI/刷怪蛋预览的非世界渲染。 */
    private static final double MAX_BONE_DIST_SQR = 400.0D;

    private static final class BoneCache {
        Vec3 crown;
        Vec3 core;
        Vec3 sacL;
        Vec3 sacR;
        Vec3 handL;
        Vec3 handR;
        Vec3 skirt;
        Vec3 hairL;
        Vec3 hairR;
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
            case "sac_left" -> cache.sacL = worldPos;
            case "sac_right" -> cache.sacR = worldPos;
            case "hand_left" -> cache.handL = worldPos;
            case "hand_right" -> cache.handR = worldPos;
            case "skirt_3" -> cache.skirt = worldPos;
            case "hair_left_tip" -> cache.hairL = worldPos;
            case "hair_right_tip" -> cache.hairR = worldPos;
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
            if (entity instanceof AphroditeEntity queen && queen.isAlive()) {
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
        float scale = phase >= 3 ? 2.0F : 1.0F;

        Vec3 crownPos = bones != null && bones.crown != null ? bones.crown : base.add(0.0D, 5.6D * scale, 0.0D);
        Vec3 corePos = bones != null && bones.core != null ? bones.core : base.add(0.0D, 3.2D * scale, -0.55D * scale);
        Vec3 sacL = bones != null && bones.sacL != null ? bones.sacL : base.add(0.9D * scale, 2.3D * scale, 0.65D * scale);
        Vec3 sacR = bones != null && bones.sacR != null ? bones.sacR : base.add(-0.9D * scale, 2.3D * scale, 0.65D * scale);
        Vec3 handL = bones != null && bones.handL != null ? bones.handL : base.add(1.1D * scale, 2.0D * scale, -0.2D * scale);
        Vec3 handR = bones != null && bones.handR != null ? bones.handR : base.add(-1.1D * scale, 2.0D * scale, -0.2D * scale);
        Vec3 skirtPos = bones != null && bones.skirt != null ? bones.skirt : base.add(0.0D, 0.35D * scale, 0.0D);
        Vec3 hairL = bones != null && bones.hairL != null ? bones.hairL : base.add(0.5D * scale, 4.1D * scale, 0.45D * scale);
        Vec3 hairR = bones != null && bones.hairR != null ? bones.hairR : base.add(-0.5D * scale, 4.1D * scale, 0.45D * scale);

        int action = queen.getAction();
        boolean cocooned = queen.isCocooned();
        boolean windingUp = queen.isWindingUp();
        boolean vulnerable = queen.isWindowOpen() || queen.isOverloaded();
        boolean sacsExposed = phase >= 3 || vulnerable;
        boolean enrageCritical = phase >= 3 && queen.isEnrageCriticalSynced();

        // 1. P2 结茧状态：茧壳周身沸腾紫绿酸泡发酵 + 上升酸位雾气
        if (cocooned) {
            emitCocoonFermentFx(level, rand, queen, base);
            return;
        }

        // 2. 开窗 / 弱点过载：硫晶核与双酸囊喷泄白绿酸雾与紫电火花（醒目指引输出窗口）
        if (vulnerable) {
            emitVulnerableAcidFx(level, rand, queen, corePos, sacL, sacR, crownPos, scale);
        }

        // 3. 招式与前摇专属骨骼紫绿酸液特效
        switch (action) {
            case AphroditeEntity.ACTION_WAVE ->
                    emitAcidWaveActionFx(level, rand, queen, handL, handR, skirtPos, windingUp, scale);
            case AphroditeEntity.ACTION_NEEDLE ->
                    emitAcidNeedleActionFx(level, rand, queen, handL, handR, corePos, windingUp, scale);
            case AphroditeEntity.ACTION_RING ->
                    emitFireRingActionFx(level, rand, queen, handL, handR, skirtPos, windingUp, scale);
            case AphroditeEntity.ACTION_SHOCK ->
                    emitShockwaveActionFx(level, rand, queen, corePos, crownPos, handL, handR, windingUp, scale);
            case AphroditeEntity.ACTION_SUMMON ->
                    emitSummonActionFx(level, rand, queen, handL, handR, crownPos, scale);
            case AphroditeEntity.ACTION_COCOON_BREAK, AphroditeEntity.ACTION_PHASE ->
                    emitAwakeningActionFx(level, rand, queen, corePos, crownPos, scale);
            case AphroditeEntity.ACTION_PLATE ->
                    emitPlateBreakFx(level, rand, corePos, sacL, sacR, scale);
            default -> {
            }
        }

        // 4. P3 狂暴最后 30 秒：周身紫绿剧毒漩涡剧烈坍缩
        if (enrageCritical) {
            emitEnrageVortexFx(level, rand, queen, corePos, crownPos);
        }

        // 5. 常驻硫之女王紫绿酸液氛围（裙摆垂滴酸珠 + 酸囊/硫核沸泡 + 皇冠与发梢紫绿微光）
        emitQueenAmbientFx(level, rand, queen, phase, scale, sacsExposed,
                crownPos, corePos, sacL, sacR, handL, handR, skirtPos, hairL, hairR);
    }

    private static void emitCocoonFermentFx(ClientLevel level, RandomSource rand, AphroditeEntity queen, Vec3 base) {
        float ratio = queen.getCocoonHealthRatio();
        int rimCol = ratio > 0.5F ? AphroditeEntity.COLOR_ACID_LIME
                : (ratio > 0.25F ? AphroditeEntity.COLOR_SULFUR_CHARTREUSE : 0xFF4AB8);

        // 绕茧螺旋上升的发光紫绿酸泡
        for (int i = 0; i < 2; i++) {
            double ang = queen.tickCount * 0.14D + i * Math.PI + rand.nextDouble() * 0.5D;
            double r = 1.85D + rand.nextDouble() * 0.75D;
            double y = base.y + 0.5D + rand.nextDouble() * 3.8D;
            level.addParticle(
                    TechParticleOptions.acidBubble(rimCol, AphroditeEntity.COLOR_VENOM_VIOLET,
                            0.24F + rand.nextFloat() * 0.14F, 0.58F, 22 + rand.nextInt(10), -0.015F),
                    base.x + Math.cos(ang) * r, y, base.z + Math.sin(ang) * r,
                    -Math.sin(ang) * 0.04D, 0.045D, Math.cos(ang) * 0.04D);
        }
        // 茧壁垂落的黏稠酸液滴
        if (queen.tickCount % 3 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 1.75D + rand.nextDouble() * 0.35D;
            level.addParticle(
                    TechParticleOptions.acidDroplet(rimCol, AphroditeEntity.COLOR_ABYSS_PURPLE,
                            0.22F, 0.05F, 18, 0.042F),
                    base.x + Math.cos(ang) * r, base.y + 1.5D + rand.nextDouble() * 2.8D, base.z + Math.sin(ang) * r,
                    Math.cos(ang) * 0.015D, -0.02D, Math.sin(ang) * 0.015D);
        }
        // 茧外底部翻涌的上升酸位毒雾
        float acidLvl = queen.getSyncedAcidLevel();
        if (queen.tickCount % 2 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 2.5D + rand.nextDouble() * 7.5D;
            level.addParticle(
                    TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST, AphroditeEntity.COLOR_ABYSS_PURPLE,
                            0.55F, 1.35F, 22, -0.008F),
                    base.x + Math.cos(ang) * r, base.y + acidLvl + 0.12D, base.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.03D, 0.02D, (rand.nextDouble() - 0.5D) * 0.03D);
        }
    }

    private static void emitAcidWaveActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                             Vec3 handL, Vec3 handR, Vec3 skirtPos, boolean windingUp, float scale) {
        if (windingUp) {
            // 蓄潮：双手向掌心聚拢紫绿酸滴与腐蚀雾团
            for (int h = 0; h < 2; h++) {
                Vec3 hand = (h == 0) ? handL : handR;
                for (int i = 0; i < 2; i++) {
                    double ang = rand.nextDouble() * Math.PI * 2.0D;
                    double r = (0.85D + rand.nextDouble() * 0.75D) * scale;
                    double sx = hand.x + Math.cos(ang) * r;
                    double sy = hand.y + (rand.nextDouble() - 0.5D) * 0.7D * scale;
                    double sz = hand.z + Math.sin(ang) * r;
                    level.addParticle(
                            TechParticleOptions.acidDroplet(AphroditeEntity.COLOR_ACID_LIME,
                                    AphroditeEntity.COLOR_VENOM_VIOLET, 0.28F * scale, 0.06F, 11, 0.0F),
                            sx, sy, sz,
                            (hand.x - sx) * 0.14D, (hand.y - sy) * 0.14D, (hand.z - sz) * 0.14D);
                }
            }
            if (queen.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(AphroditeEntity.COLOR_VENOM_VIOLET, AphroditeEntity.COLOR_ACID_LIME,
                                1.10F * scale, 0.25F * scale, 8),
                        handL.x, handL.y, handL.z, 0.0D, 0.0D, 0.0D);
                level.addParticle(
                        TechParticleOptions.ring(AphroditeEntity.COLOR_ACID_LIME, AphroditeEntity.COLOR_VENOM_VIOLET,
                                1.10F * scale, 0.25F * scale, 8),
                        handR.x, handR.y, handR.z, 0.0D, 0.0D, 0.0D);
            }
        } else {
            // 放浪余波：裙摆与双手甩出飞溅酸珠与毒雾
            for (int i = 0; i < 2; i++) {
                Vec3 origin = (i == 0) ? handL : handR;
                level.addParticle(
                        TechParticleOptions.acidDroplet(AphroditeEntity.COLOR_ACID_LIME,
                                AphroditeEntity.COLOR_VENOM_VIOLET, 0.30F * scale, 0.06F, 14, 0.035F),
                        origin.x, origin.y, origin.z,
                        (rand.nextDouble() - 0.5D) * 0.16D, 0.06D, (rand.nextDouble() - 0.5D) * 0.16D);
            }
            if (queen.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST, AphroditeEntity.COLOR_ABYSS_PURPLE,
                                0.55F * scale, 1.25F * scale, 16, -0.010F),
                        skirtPos.x + (rand.nextDouble() - 0.5D) * 1.4D * scale,
                        skirtPos.y + 0.2D,
                        skirtPos.z + (rand.nextDouble() - 0.5D) * 1.4D * scale,
                        (rand.nextDouble() - 0.5D) * 0.08D, 0.03D, (rand.nextDouble() - 0.5D) * 0.08D);
            }
        }
    }

    private static void emitAcidNeedleActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                               Vec3 handL, Vec3 handR, Vec3 corePos, boolean windingUp, float scale) {
        Vec3 active = (queen.tickCount % 2 == 0) ? handL : handR;
        for (int i = 0; i < (windingUp ? 3 : 2); i++) {
            level.addParticle(
                    TechParticleOptions.spark(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_ACID_LIME, 0.24F * scale, 0.04F, 10, 0.0F),
                    active.x + (rand.nextDouble() - 0.5D) * 0.55D * scale,
                    active.y + (rand.nextDouble() - 0.5D) * 0.55D * scale,
                    active.z + (rand.nextDouble() - 0.5D) * 0.55D * scale,
                    (rand.nextDouble() - 0.5D) * 0.12D, (rand.nextDouble() - 0.5D) * 0.10D,
                    (rand.nextDouble() - 0.5D) * 0.12D);
        }
        if (queen.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(AphroditeEntity.COLOR_ROYAL_AMETHYST, AphroditeEntity.COLOR_ACID_LIME,
                            windingUp ? 0.90F * scale : 0.35F * scale,
                            windingUp ? 0.20F * scale : 1.05F * scale, 8),
                    active.x, active.y, active.z, 0.0D, 0.0D, 0.0D);
            level.addParticle(
                    TechParticleOptions.glow(AphroditeEntity.COLOR_ACID_LIME, AphroditeEntity.COLOR_VENOM_VIOLET,
                            0.26F * scale, 0.05F, 9, 0.0F),
                    corePos.x, corePos.y, corePos.z, 0.0D, 0.02D, 0.0D);
        }
    }

    private static void emitFireRingActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                             Vec3 handL, Vec3 handR, Vec3 skirtPos, boolean windingUp, float scale) {
        // 硫火酸环蓄力与释放：双手与裙摆涌出硫黄绿火焰与紫罗兰毒泡
        for (int i = 0; i < (windingUp ? 3 : 2); i++) {
            double ang = queen.tickCount * 0.28D + i * (Math.PI * 2.0D / 3.0D);
            double r = (1.5D + rand.nextDouble() * 0.8D) * scale;
            level.addParticle(
                    TechParticleOptions.flame(AphroditeEntity.COLOR_SULFUR_CHARTREUSE,
                            AphroditeEntity.COLOR_VENOM_VIOLET, 0.38F * scale, 0.06F, 14, -0.022F),
                    skirtPos.x + Math.cos(ang) * r,
                    skirtPos.y + 0.3D + rand.nextDouble() * 0.8D * scale,
                    skirtPos.z + Math.sin(ang) * r,
                    -Math.sin(ang) * 0.10D, 0.07D, Math.cos(ang) * 0.10D);
        }
        if (queen.tickCount % 2 == 0) {
            Vec3 hand = (queen.tickCount % 4 == 0) ? handL : handR;
            level.addParticle(
                    TechParticleOptions.flame(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_ACID_LIME, 0.34F * scale, 0.06F, 12, -0.020F),
                    hand.x + (rand.nextDouble() - 0.5D) * 0.45D * scale,
                    hand.y,
                    hand.z + (rand.nextDouble() - 0.5D) * 0.45D * scale,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.08D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
    }

    private static void emitShockwaveActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                              Vec3 corePos, Vec3 crownPos, Vec3 handL, Vec3 handR,
                                              boolean windingUp, float scale) {
        if (windingUp) {
            // 高压冲击波蓄能：大半径紫绿酸滴与毒泡向硫晶核疯狂坍缩
            for (int i = 0; i < 5; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = (2.4D + rand.nextDouble() * 2.2D) * scale;
                double dy = (rand.nextDouble() - 0.5D) * 2.6D * scale;
                double sx = corePos.x + Math.cos(ang) * r;
                double sy = corePos.y + dy;
                double sz = corePos.z + Math.sin(ang) * r;
                int c0 = (i % 2 == 0) ? AphroditeEntity.COLOR_ACID_LIME : AphroditeEntity.COLOR_ROYAL_AMETHYST;
                int c1 = (i % 2 == 0) ? AphroditeEntity.COLOR_VENOM_VIOLET : AphroditeEntity.COLOR_ACID_EMERALD;
                level.addParticle(
                        TechParticleOptions.acidDroplet(c0, c1, 0.34F * scale, 0.06F, 13, 0.0F),
                        sx, sy, sz,
                        (corePos.x - sx) * 0.12D, (corePos.y - sy) * 0.12D, (corePos.z - sz) * 0.12D);
            }
            if (queen.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.arc(AphroditeEntity.COLOR_SULFUR_WHITE,
                                AphroditeEntity.COLOR_VENOM_VIOLET, 1.05F * scale, 6),
                        crownPos.x + (rand.nextDouble() - 0.5D) * 1.8D * scale,
                        crownPos.y + (rand.nextDouble() - 0.5D) * 0.9D * scale,
                        crownPos.z + (rand.nextDouble() - 0.5D) * 1.8D * scale,
                        0.0D, 0.02D, 0.0D);
                level.addParticle(
                        TechParticleOptions.ring(AphroditeEntity.COLOR_VENOM_VIOLET, AphroditeEntity.COLOR_ACID_LIME,
                                1.90F * scale, 0.35F * scale, 10),
                        corePos.x, corePos.y, corePos.z, 0.0D, 0.0D, 0.0D);
            }
        } else {
            // 冲击波释放余波：双手与硫核向外蒸腾大片紫绿毒雾与酸泡
            for (int i = 0; i < 2; i++) {
                Vec3 h = (i == 0) ? handL : handR;
                level.addParticle(
                        TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST,
                                AphroditeEntity.COLOR_ABYSS_PURPLE, 0.72F * scale, 1.65F * scale, 18, -0.014F),
                        h.x, h.y, h.z,
                        (rand.nextDouble() - 0.5D) * 0.14D, 0.06D, (rand.nextDouble() - 0.5D) * 0.14D);
            }
            if (queen.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.acidBubble(AphroditeEntity.COLOR_ACID_LIME,
                                AphroditeEntity.COLOR_ROYAL_AMETHYST, 0.34F * scale, 0.80F * scale, 18, -0.018F),
                        corePos.x + (rand.nextDouble() - 0.5D) * 1.4D * scale,
                        corePos.y,
                        corePos.z + (rand.nextDouble() - 0.5D) * 1.4D * scale,
                        (rand.nextDouble() - 0.5D) * 0.10D, 0.09D, (rand.nextDouble() - 0.5D) * 0.10D);
            }
        }
    }

    private static void emitSummonActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                           Vec3 handL, Vec3 handR, Vec3 crownPos, float scale) {
        // 唤水母：高举双手与皇冠不断涌出漂浮紫绿水母状酸泡
        if (queen.tickCount % 2 == 0) {
            Vec3 hand = (queen.tickCount % 4 == 0) ? handL : handR;
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_ROYAL_AMETHYST,
                            AphroditeEntity.COLOR_ACID_LIME, 0.30F * scale, 0.76F * scale, 22, -0.016F),
                    hand.x + (rand.nextDouble() - 0.5D) * 0.5D * scale,
                    hand.y + 0.2D,
                    hand.z + (rand.nextDouble() - 0.5D) * 0.5D * scale,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.11D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
        if (queen.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(AphroditeEntity.COLOR_ACID_EMERALD, AphroditeEntity.COLOR_ROYAL_AMETHYST,
                            0.45F * scale, 1.85F * scale, 12),
                    crownPos.x, crownPos.y + 0.2D, crownPos.z, 0.0D, 0.04D, 0.0D);
        }
    }

    private static void emitAwakeningActionFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                              Vec3 corePos, Vec3 crownPos, float scale) {
        for (int i = 0; i < 3; i++) {
            double ang = queen.tickCount * 0.32D + i * (Math.PI * 2.0D / 3.0D);
            double r = (1.8D + rand.nextDouble() * 1.2D) * scale;
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_ACID_LIME,
                            AphroditeEntity.COLOR_VENOM_VIOLET, 0.34F * scale, 0.85F * scale, 20, -0.018F),
                    corePos.x + Math.cos(ang) * r,
                    corePos.y + (rand.nextDouble() - 0.5D) * 1.6D * scale,
                    corePos.z + Math.sin(ang) * r,
                    -Math.sin(ang) * 0.12D, 0.08D, Math.cos(ang) * 0.12D);
        }
        if (queen.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.arc(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_ROYAL_AMETHYST, 0.95F * scale, 6),
                    crownPos.x + (rand.nextDouble() - 0.5D) * 1.6D * scale,
                    crownPos.y,
                    crownPos.z + (rand.nextDouble() - 0.5D) * 1.6D * scale,
                    0.0D, 0.03D, 0.0D);
        }
    }

    private static void emitPlateBreakFx(ClientLevel level, RandomSource rand,
                                         Vec3 corePos, Vec3 sacL, Vec3 sacR, float scale) {
        Vec3 anchor = rand.nextInt(3) == 0 ? corePos : (rand.nextBoolean() ? sacL : sacR);
        level.addParticle(
                TechParticleOptions.acidDroplet(AphroditeEntity.COLOR_SULFUR_CHARTREUSE,
                        AphroditeEntity.COLOR_VENOM_VIOLET, 0.28F * scale, 0.05F, 16, 0.045F),
                anchor.x + (rand.nextDouble() - 0.5D) * 0.8D * scale,
                anchor.y + 0.1D,
                anchor.z + (rand.nextDouble() - 0.5D) * 0.8D * scale,
                (rand.nextDouble() - 0.5D) * 0.16D, 0.10D, (rand.nextDouble() - 0.5D) * 0.16D);
        level.addParticle(
                TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST, AphroditeEntity.COLOR_ABYSS_PURPLE,
                        0.46F * scale, 1.15F * scale, 18, -0.015F),
                anchor.x, anchor.y, anchor.z,
                (rand.nextDouble() - 0.5D) * 0.08D, 0.08D, (rand.nextDouble() - 0.5D) * 0.08D);
    }

    private static void emitVulnerableAcidFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                             Vec3 corePos, Vec3 sacL, Vec3 sacR, Vec3 crownPos, float scale) {
        // 开窗 / 过载：硫晶核与双酸囊高频冒出白绿沸腾酸泡 + 闪耀紫电
        if (queen.tickCount % 2 == 0) {
            Vec3 origin = switch ((queen.tickCount / 2) % 3) {
                case 0 -> corePos;
                case 1 -> sacL;
                default -> sacR;
            };
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_ACID_LIME, 0.28F * scale, 0.68F * scale, 18, -0.018F),
                    origin.x + (rand.nextDouble() - 0.5D) * 0.5D * scale,
                    origin.y + (rand.nextDouble() - 0.5D) * 0.4D * scale,
                    origin.z + (rand.nextDouble() - 0.5D) * 0.5D * scale,
                    (rand.nextDouble() - 0.5D) * 0.05D, 0.09D, (rand.nextDouble() - 0.5D) * 0.05D);
        }
        if (queen.tickCount % 3 == 0) {
            Vec3 arcPos = rand.nextBoolean() ? corePos : crownPos;
            level.addParticle(
                    TechParticleOptions.arc(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_ACID_LIME, 0.72F * scale, 6),
                    arcPos.x + (rand.nextDouble() - 0.5D) * 1.1D * scale,
                    arcPos.y + (rand.nextDouble() - 0.5D) * 0.8D * scale,
                    arcPos.z + (rand.nextDouble() - 0.5D) * 1.1D * scale,
                    0.0D, 0.02D, 0.0D);
        }
    }

    private static void emitEnrageVortexFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                           Vec3 corePos, Vec3 crownPos) {
        for (int i = 0; i < 3; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 4.5D + rand.nextDouble() * 3.0D;
            double sx = corePos.x + Math.cos(ang) * r;
            double sy = corePos.y + (rand.nextDouble() - 0.5D) * 4.5D;
            double sz = corePos.z + Math.sin(ang) * r;
            level.addParticle(
                    TechParticleOptions.acidDroplet(AphroditeEntity.COLOR_ROYAL_AMETHYST,
                            AphroditeEntity.COLOR_ACID_LIME, 0.44F, 0.08F, 14, 0.0F),
                    sx, sy, sz,
                    (corePos.x - sx) * 0.11D, (corePos.y - sy) * 0.11D, (corePos.z - sz) * 0.11D);
        }
        if (queen.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.arc(AphroditeEntity.COLOR_SULFUR_WHITE,
                            AphroditeEntity.COLOR_VENOM_VIOLET, 1.45F, 6),
                    crownPos.x + (rand.nextDouble() - 0.5D) * 3.2D,
                    crownPos.y + (rand.nextDouble() - 0.5D) * 1.6D,
                    crownPos.z + (rand.nextDouble() - 0.5D) * 3.2D,
                    0.0D, 0.04D, 0.0D);
        }
    }

    private static void emitQueenAmbientFx(ClientLevel level, RandomSource rand, AphroditeEntity queen,
                                           int phase, float scale, boolean sacsExposed,
                                           Vec3 crownPos, Vec3 corePos, Vec3 sacL, Vec3 sacR,
                                           Vec3 handL, Vec3 handR, Vec3 skirtPos, Vec3 hairL, Vec3 hairR) {
        // 1. 酸液裙摆常驻垂落酸珠 + 贴地蒸腾紫绿毒雾（悬浮时尤为飘逸）
        int skirtPeriod = phase >= 3 ? 2 : 3;
        if (queen.tickCount % skirtPeriod == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = (1.1D + rand.nextDouble() * 0.75D) * scale;
            double sx = skirtPos.x + Math.cos(ang) * r;
            double sy = skirtPos.y + (rand.nextDouble() * 0.6D) * scale;
            double sz = skirtPos.z + Math.sin(ang) * r;
            int c0 = rand.nextBoolean() ? AphroditeEntity.COLOR_ACID_LIME : AphroditeEntity.COLOR_VENOM_VIOLET;
            int c1 = (c0 == AphroditeEntity.COLOR_ACID_LIME)
                    ? AphroditeEntity.COLOR_ACID_EMERALD : AphroditeEntity.COLOR_ABYSS_PURPLE;
            level.addParticle(
                    TechParticleOptions.acidDroplet(c0, c1, (0.20F + rand.nextFloat() * 0.10F) * scale,
                            0.04F, 18 + rand.nextInt(8), 0.042F),
                    sx, sy, sz,
                    Math.cos(ang) * 0.02D, -0.02D, Math.sin(ang) * 0.02D);
            if (rand.nextInt(3) == 0) {
                level.addParticle(
                        TechParticleOptions.steam(AphroditeEntity.COLOR_TOXIC_MIST, AphroditeEntity.COLOR_ABYSS_PURPLE,
                                0.36F * scale, 0.95F * scale, 22, -0.008F),
                        sx, sy - 0.15D, sz,
                        (rand.nextDouble() - 0.5D) * 0.02D, 0.015D, (rand.nextDouble() - 0.5D) * 0.02D);
            }
        }

        // 2. 双手指尖缓慢滴落的剧毒荧光酸滴
        if (queen.tickCount % 6 == 0) {
            Vec3 hand = ((queen.tickCount / 6) % 2 == 0) ? handL : handR;
            level.addParticle(
                    TechParticleOptions.acidDroplet(AphroditeEntity.COLOR_ACID_LIME,
                            AphroditeEntity.COLOR_VENOM_VIOLET, 0.19F * scale, 0.04F, 18, 0.048F),
                    hand.x + (rand.nextDouble() - 0.5D) * 0.25D * scale,
                    hand.y - 0.12D * scale,
                    hand.z + (rand.nextDouble() - 0.5D) * 0.25D * scale,
                    0.0D, -0.015D, 0.0D);
        }

        // 3. 胸口常驻硫晶核：轻缓升腾荧光酸绿与硫白沸泡（清晰引导常驻弱点位置）
        if (queen.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_SULFUR_CHARTREUSE,
                            AphroditeEntity.COLOR_ACID_LIME, 0.18F * scale, 0.44F * scale, 20, -0.012F),
                    corePos.x + (rand.nextDouble() - 0.5D) * 0.35D * scale,
                    corePos.y + (rand.nextDouble() - 0.5D) * 0.35D * scale,
                    corePos.z + (rand.nextDouble() - 0.5D) * 0.35D * scale,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.032D, (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 4. 皇冠与双发梢：飘散皇室紫罗兰光尘与荧光绿酸泡
        int crownPeriod = phase >= 3 ? 3 : 5;
        if (queen.tickCount % crownPeriod == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = (0.55D + rand.nextDouble() * 0.65D) * scale;
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_ROYAL_AMETHYST,
                            AphroditeEntity.COLOR_ACID_LIME, 0.16F * scale, 0.40F * scale, 22, -0.014F),
                    crownPos.x + Math.cos(ang) * r,
                    crownPos.y + (rand.nextDouble() - 0.3D) * 0.45D * scale,
                    crownPos.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.035D, (rand.nextDouble() - 0.5D) * 0.02D);
            Vec3 hair = rand.nextBoolean() ? hairL : hairR;
            level.addParticle(
                    TechParticleOptions.glow(AphroditeEntity.COLOR_VENOM_VIOLET,
                            AphroditeEntity.COLOR_ACID_LIME, 0.16F * scale, 0.03F, 16, -0.005F),
                    hair.x + (rand.nextDouble() - 0.5D) * 0.25D * scale,
                    hair.y,
                    hair.z + (rand.nextDouble() - 0.5D) * 0.25D * scale,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.015D, (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 5. P3 女王巨大化 / 开窗期：背部双酸囊暴露，持续沸腾紫绿酸泡与偶发高压毒弧
        if (sacsExposed && queen.tickCount % 3 == 0) {
            Vec3 sac = ((queen.tickCount / 3) % 2 == 0) ? sacL : sacR;
            level.addParticle(
                    TechParticleOptions.acidBubble(AphroditeEntity.COLOR_ACID_LIME,
                            AphroditeEntity.COLOR_VENOM_VIOLET, 0.24F * scale, 0.60F * scale, 22, -0.016F),
                    sac.x + (rand.nextDouble() - 0.5D) * 0.45D * scale,
                    sac.y + 0.15D * scale,
                    sac.z + (rand.nextDouble() - 0.5D) * 0.45D * scale,
                    (rand.nextDouble() - 0.5D) * 0.03D, 0.055D, (rand.nextDouble() - 0.5D) * 0.03D);
            if (phase >= 3 && rand.nextInt(4) == 0) {
                level.addParticle(
                        TechParticleOptions.arc(AphroditeEntity.COLOR_SULFUR_CHARTREUSE,
                                AphroditeEntity.COLOR_VENOM_VIOLET, 0.65F * scale, 5),
                        sac.x + (rand.nextDouble() - 0.5D) * 0.7D * scale,
                        sac.y + (rand.nextDouble() - 0.5D) * 0.5D * scale,
                        sac.z + (rand.nextDouble() - 0.5D) * 0.7D * scale,
                        0.0D, 0.02D, 0.0D);
            }
        }
    }
}
