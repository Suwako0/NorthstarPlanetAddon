package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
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
 * 涅斐勒 · 云鲸客户端常驻与骨骼追踪奇幻云朵特效。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.venus.client.renderer.NepheleRenderer} 每帧回填
 * 冠冕光环（{@code halo}）、鲸口（{@code jaw}）、双胸鳍翼尖（{@code fin_left_tip} / {@code fin_right_tip}）、
 * 尾鳍丝带（{@code streamer_*}）、背部双气囊（{@code sac_*}）、尾端散热口（{@code vent}）与尾扇（{@code fan}）
 * 的实时世界坐标；本类在客户端每 tick 按阶段、招式前摇、俯冲滑翔与开窗/过载状态精确发射奇幻云朵、
 * 闪烁星辉、冰晶微粒与雷云微弧。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class NepheleClientFx {

    /** 云鲸体长近 10 格，取 20 格半径过滤 GUI/刷怪蛋预览等非世界渲染。 */
    private static final double MAX_BONE_DIST_SQR = 400.0D;

    private static final class BoneCache {
        Vec3 jaw;
        Vec3 halo;
        Vec3 finL;
        Vec3 finR;
        Vec3 streamerL;
        Vec3 streamerR;
        Vec3 sacL;
        Vec3 sacR;
        Vec3 vent;
        Vec3 fan;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private NepheleClientFx() {
    }

    public static void updateBone(NepheleEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > MAX_BONE_DIST_SQR) {
            return;
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "jaw" -> cache.jaw = worldPos;
            case "halo" -> cache.halo = worldPos;
            case "fin_left_tip" -> cache.finL = worldPos;
            case "fin_right_tip" -> cache.finR = worldPos;
            case "streamer_left" -> cache.streamerL = worldPos;
            case "streamer_right" -> cache.streamerR = worldPos;
            case "sac_left" -> cache.sacL = worldPos;
            case "sac_right" -> cache.sacR = worldPos;
            case "vent" -> cache.vent = worldPos;
            case "fan" -> cache.fan = worldPos;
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
        if (entity instanceof NepheleEntity whale && whale.isAlive() && !whale.isDormant()) {
                tickNephele(level, whale);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickNephele(ClientLevel level, NepheleEntity whale) {
        RandomSource rand = level.random;
        BoneCache bones = CACHE.get(whale.getId());
        Vec3 base = whale.position();

        Vec3 jawPos = bones != null && bones.jaw != null ? bones.jaw : base.add(0.0D, 2.8D, -4.4D);
        Vec3 haloPos = bones != null && bones.halo != null ? bones.halo : base.add(0.0D, 5.2D, -3.2D);
        Vec3 finL = bones != null && bones.finL != null ? bones.finL : base.add(2.8D, 2.2D, -2.4D);
        Vec3 finR = bones != null && bones.finR != null ? bones.finR : base.add(-2.8D, 2.2D, -2.4D);
        Vec3 streamerL = bones != null && bones.streamerL != null ? bones.streamerL : base.add(0.7D, 1.4D, 3.6D);
        Vec3 streamerR = bones != null && bones.streamerR != null ? bones.streamerR : base.add(-0.7D, 1.4D, 3.6D);
        Vec3 sacL = bones != null && bones.sacL != null ? bones.sacL : base.add(0.7D, 3.8D, 1.2D);
        Vec3 sacR = bones != null && bones.sacR != null ? bones.sacR : base.add(-0.7D, 3.8D, 1.2D);
        Vec3 ventPos = bones != null && bones.vent != null ? bones.vent : base.add(0.0D, 1.9D, 4.2D);
        Vec3 fanPos = bones != null && bones.fan != null ? bones.fan : base.add(0.0D, 2.0D, 4.8D);

        int phase = whale.getPhase();
        int action = whale.getAction();
        boolean windingUp = whale.isWindingUp();
        boolean diving = whale.isDivingSynced();
        boolean vulnerable = whale.isWindowOpen() || whale.isOverloaded();
        boolean sacsExposed = phase >= 3 || vulnerable;

        // 1. 开窗 / 弱点过载：尾部散热口与背部气囊逸散闪耀虹彩星雾
        if (vulnerable) {
            emitVulnerableMistFx(level, rand, whale, ventPos, sacL, sacR, haloPos);
        }

        // 2. 招式与前摇专属骨骼奇幻云特效
        if (diving) {
            emitDiveSwoopFx(level, rand, whale, jawPos, haloPos, finL, finR, ventPos);
        } else {
            switch (action) {
                case NepheleEntity.ACTION_BOMB -> emitCloudBombActionFx(level, rand, whale, jawPos, haloPos, sacL, sacR, windingUp);
                case NepheleEntity.ACTION_DIVE -> emitDiveWindupFx(level, rand, whale, jawPos, haloPos, finL, finR, windingUp);
                case NepheleEntity.ACTION_SWEEP -> emitTailSweepActionFx(level, rand, whale, fanPos, ventPos, windingUp);
                case NepheleEntity.ACTION_SUMMON -> emitSummonSongFx(level, rand, whale, jawPos, haloPos, finL, finR);
                case NepheleEntity.ACTION_PHASE, NepheleEntity.ACTION_NOVA, NepheleEntity.ACTION_AWAKEN -> emitPhaseTransitionFx(level, rand, whale, haloPos, sacL, sacR, phase);
                case NepheleEntity.ACTION_PLATE -> emitPlateShatterFx(level, rand, sacL, sacR);
                default -> {
                }
            }
        }

        // 3. 常驻天空云鲸梦幻氛围（翼尖云涡 + 尾翼云丝 + 冠冕星辉 + P2 雷云微弧 + P3 气囊云雾）
        emitWhaleAmbientFx(level, rand, whale, phase, sacsExposed,
                haloPos, finL, finR, streamerL, streamerR, sacL, sacR, ventPos);
    }

    private static void emitCloudBombActionFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                              Vec3 jawPos, Vec3 haloPos, Vec3 sacL, Vec3 sacR, boolean windingUp) {
        int accent = whale.getPhase() >= 2 ? NepheleEntity.COLOR_AURORA_LAVENDER : NepheleEntity.COLOR_AZURE_HALO;
        if (windingUp) {
            // 吸云聚能：蓬松云团与星辉向鲸口汇聚
            for (int i = 0; i < 3; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 1.6D + rand.nextDouble() * 1.3D;
                double dy = (rand.nextDouble() - 0.5D) * 1.1D;
                double sx = jawPos.x + Math.cos(ang) * r;
                double sy = jawPos.y + dy;
                double sz = jawPos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, accent, 0.42F, 0.14F, 12, 0.0F),
                        sx, sy, sz,
                        (jawPos.x - sx) * 0.13D, (jawPos.y - sy) * 0.13D, (jawPos.z - sz) * 0.13D);
            }
            if (whale.tickCount % 2 == 0) {
                double ang = rand.nextDouble() * Math.PI * 2.0D;
                double r = 1.4D + rand.nextDouble() * 1.0D;
                double sx = jawPos.x + Math.cos(ang) * r;
                double sy = jawPos.y + (rand.nextDouble() - 0.5D) * 0.8D;
                double sz = jawPos.z + Math.sin(ang) * r;
                level.addParticle(
                        TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, accent, 0.24F, 0.04F, 11, 0.0F),
                        sx, sy, sz,
                        (jawPos.x - sx) * 0.14D, (jawPos.y - sy) * 0.14D, (jawPos.z - sz) * 0.14D);
            }
            if (whale.tickCount % 4 == 0) {
                level.addParticle(
                        TechParticleOptions.ring(NepheleEntity.COLOR_SKY_MIST, NepheleEntity.COLOR_CLOUD_WHITE,
                                1.25F, 0.32F, 9),
                        jawPos.x, jawPos.y, jawPos.z, 0.0D, 0.0D, 0.0D);
                // 气囊充盈轻吐白雾
                Vec3 sac = rand.nextBoolean() ? sacL : sacR;
                level.addParticle(
                        TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_SKY_MIST,
                                0.36F, 0.85F, 16, -0.012F),
                        sac.x, sac.y + 0.15D, sac.z, 0.0D, 0.04D, 0.0D);
            }
        } else {
            // 吐云释放余波：鲸口喷出柔和翻涌云雾与星尘，冠冕余光绽放
            for (int i = 0; i < 2; i++) {
                level.addParticle(
                        TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, accent, 0.55F, 1.35F, 16, -0.012F),
                        jawPos.x + (rand.nextDouble() - 0.5D) * 0.8D,
                        jawPos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                        jawPos.z + (rand.nextDouble() - 0.5D) * 0.8D,
                        (rand.nextDouble() - 0.5D) * 0.10D, 0.04D, (rand.nextDouble() - 0.5D) * 0.10D);
            }
            if (whale.tickCount % 2 == 0) {
                level.addParticle(
                        TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, NepheleEntity.COLOR_CLOUD_WHITE,
                                0.24F, 0.03F, 14, -0.008F),
                        haloPos.x + (rand.nextDouble() - 0.5D) * 1.4D,
                        haloPos.y,
                        haloPos.z + (rand.nextDouble() - 0.5D) * 1.4D,
                        (rand.nextDouble() - 0.5D) * 0.06D, 0.08D, (rand.nextDouble() - 0.5D) * 0.06D);
            }
        }
    }

    private static void emitDiveWindupFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                         Vec3 jawPos, Vec3 haloPos, Vec3 finL, Vec3 finR, boolean windingUp) {
        if (!windingUp) {
            return;
        }
        // 俯冲蓄力：双翼尖卷起螺旋云涡，雷云金弧在冠冕闪烁
        for (int i = 0; i < 2; i++) {
            Vec3 tip = (i == 0) ? finL : finR;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_STORM_INDIGO,
                            0.46F, 1.05F, 16, -0.008F),
                    tip.x + (rand.nextDouble() - 0.5D) * 0.5D,
                    tip.y + (rand.nextDouble() - 0.5D) * 0.4D,
                    tip.z + (rand.nextDouble() - 0.5D) * 0.5D,
                    (jawPos.x - tip.x) * 0.05D, 0.03D, (jawPos.z - tip.z) * 0.05D);
        }
        if (whale.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(NepheleEntity.COLOR_AURORA_LAVENDER, NepheleEntity.COLOR_STORM_ARC,
                            1.65F, 0.35F, 10),
                    jawPos.x, jawPos.y, jawPos.z, 0.0D, 0.0D, 0.0D);
        }
        if (whale.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.arc(NepheleEntity.COLOR_STORM_ARC, NepheleEntity.COLOR_STORM_INDIGO, 0.78F, 6),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 1.8D,
                    haloPos.y + (rand.nextDouble() - 0.5D) * 0.8D,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 1.8D,
                    0.0D, 0.02D, 0.0D);
        }
    }

    private static void emitDiveSwoopFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                        Vec3 jawPos, Vec3 haloPos, Vec3 finL, Vec3 finR, Vec3 ventPos) {
        // 高速穿云滑翔：翼尖、冠冕与尾端狂涌密集云带与闪烁星辉
        for (int i = 0; i < 2; i++) {
            Vec3 tip = (i == 0) ? finL : finR;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_AURORA_LAVENDER,
                            0.68F, 1.55F, 20, -0.006F),
                    tip.x + (rand.nextDouble() - 0.5D) * 0.4D,
                    tip.y + (rand.nextDouble() - 0.5D) * 0.4D,
                    tip.z + (rand.nextDouble() - 0.5D) * 0.4D,
                    (rand.nextDouble() - 0.5D) * 0.08D, 0.02D, (rand.nextDouble() - 0.5D) * 0.08D);
            level.addParticle(
                    TechParticleOptions.star(NepheleEntity.COLOR_STORM_ARC, NepheleEntity.COLOR_AZURE_HALO,
                            0.28F, 0.04F, 16, 0.0F),
                    tip.x, tip.y, tip.z,
                    (rand.nextDouble() - 0.5D) * 0.12D, (rand.nextDouble() - 0.5D) * 0.08D,
                    (rand.nextDouble() - 0.5D) * 0.12D);
        }
        level.addParticle(
                TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_SKY_MIST,
                        0.72F, 1.65F, 18, -0.010F),
                ventPos.x, ventPos.y, ventPos.z,
                (rand.nextDouble() - 0.5D) * 0.06D, 0.02D, (rand.nextDouble() - 0.5D) * 0.06D);
        if (whale.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.glow(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_AURORA_LAVENDER,
                            0.44F, 0.06F, 10, 0.0F),
                    jawPos.x, jawPos.y, jawPos.z, 0.0D, 0.0D, 0.0D);
            level.addParticle(
                    TechParticleOptions.arc(NepheleEntity.COLOR_STORM_ARC, NepheleEntity.COLOR_STORM_INDIGO, 0.85F, 5),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 1.4D,
                    haloPos.y,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 1.4D,
                    0.0D, 0.0D, 0.0D);
        }
    }

    private static void emitTailSweepActionFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                              Vec3 fanPos, Vec3 ventPos, boolean windingUp) {
        int accent = whale.getPhase() >= 2 ? NepheleEntity.COLOR_AURORA_LAVENDER : NepheleEntity.COLOR_AZURE_HALO;
        int count = windingUp ? 3 : 2;
        for (int i = 0; i < count; i++) {
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, accent,
                            windingUp ? 0.52F : 0.64F, windingUp ? 1.15F : 1.45F, 16, -0.008F),
                    fanPos.x + (rand.nextDouble() - 0.5D) * 1.1D,
                    fanPos.y + (rand.nextDouble() - 0.5D) * 0.7D,
                    fanPos.z + (rand.nextDouble() - 0.5D) * 1.1D,
                    (rand.nextDouble() - 0.5D) * 0.12D, 0.03D, (rand.nextDouble() - 0.5D) * 0.12D);
        }
        if (whale.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, accent, 0.26F, 0.04F, 14, 0.0F),
                    ventPos.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    ventPos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    ventPos.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    (rand.nextDouble() - 0.5D) * 0.10D, 0.04D, (rand.nextDouble() - 0.5D) * 0.10D);
        }
    }

    private static void emitSummonSongFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                         Vec3 jawPos, Vec3 haloPos, Vec3 finL, Vec3 finR) {
        // 唤鳐鲸歌：柔粉与星金光点从冠冕与鲸口如音符般飘升
        if (whale.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, NepheleEntity.COLOR_PEARL_PINK,
                            0.28F, 0.05F, 22, -0.014F),
                    jawPos.x + (rand.nextDouble() - 0.5D) * 1.0D,
                    jawPos.y + 0.2D,
                    jawPos.z + (rand.nextDouble() - 0.5D) * 1.0D,
                    (rand.nextDouble() - 0.5D) * 0.05D, 0.12D, (rand.nextDouble() - 0.5D) * 0.05D);
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_PEARL_PINK,
                            0.48F, 1.15F, 20, -0.014F),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 1.6D,
                    haloPos.y + 0.2D,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 1.6D,
                    (rand.nextDouble() - 0.5D) * 0.04D, 0.08D, (rand.nextDouble() - 0.5D) * 0.04D);
        }
        if (whale.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(NepheleEntity.COLOR_PEARL_PINK, NepheleEntity.COLOR_CLOUD_WHITE,
                            0.55F, 2.25F, 14),
                    haloPos.x, haloPos.y + 0.15D, haloPos.z, 0.0D, 0.05D, 0.0D);
            Vec3 tip = rand.nextBoolean() ? finL : finR;
            level.addParticle(
                    TechParticleOptions.star(0xFFFFFF, NepheleEntity.COLOR_AZURE_HALO, 0.22F, 0.03F, 18, -0.01F),
                    tip.x, tip.y, tip.z, 0.0D, 0.07D, 0.0D);
        }
    }

    private static void emitPhaseTransitionFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                              Vec3 haloPos, Vec3 sacL, Vec3 sacR, int phase) {
        int col = (phase == 2) ? NepheleEntity.COLOR_STORM_INDIGO : NepheleEntity.COLOR_PEARL_PINK;
        for (int i = 0; i < 3; i++) {
            double ang = whale.tickCount * 0.32D + i * (Math.PI * 2.0D / 3.0D);
            double r = 2.6D + rand.nextDouble() * 1.6D;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, col, 0.65F, 1.55F, 20, -0.012F),
                    haloPos.x + Math.cos(ang) * r,
                    haloPos.y - 1.2D + rand.nextDouble() * 1.8D,
                    haloPos.z + Math.sin(ang) * r,
                    -Math.sin(ang) * 0.12D, 0.06D, Math.cos(ang) * 0.12D);
        }
        if (whale.tickCount % 2 == 0) {
            Vec3 sac = rand.nextBoolean() ? sacL : sacR;
            level.addParticle(
                    TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, col, 0.30F, 0.05F, 18, -0.01F),
                    sac.x + (rand.nextDouble() - 0.5D) * 0.8D,
                    sac.y + 0.2D,
                    sac.z + (rand.nextDouble() - 0.5D) * 0.8D,
                    (rand.nextDouble() - 0.5D) * 0.08D, 0.10D, (rand.nextDouble() - 0.5D) * 0.08D);
        }
        if (phase == 2 && whale.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.arc(NepheleEntity.COLOR_STORM_ARC, NepheleEntity.COLOR_STORM_INDIGO, 0.95F, 6),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 2.4D,
                    haloPos.y + (rand.nextDouble() - 0.5D) * 1.2D,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 2.4D,
                    0.0D, 0.02D, 0.0D);
        }
    }

    private static void emitPlateShatterFx(ClientLevel level, RandomSource rand, Vec3 sacL, Vec3 sacR) {
        Vec3 anchor = rand.nextBoolean() ? sacL : sacR;
        level.addParticle(
                TechParticleOptions.snowflake(0xFFFFFF, NepheleEntity.COLOR_AZURE_HALO, 0.26F, 0.04F, 16, 0.015F),
                anchor.x + (rand.nextDouble() - 0.5D) * 1.2D,
                anchor.y + 0.2D,
                anchor.z + (rand.nextDouble() - 0.5D) * 1.2D,
                (rand.nextDouble() - 0.5D) * 0.14D, 0.09D, (rand.nextDouble() - 0.5D) * 0.14D);
        level.addParticle(
                TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_SKY_MIST,
                        0.46F, 1.15F, 18, -0.012F),
                anchor.x, anchor.y, anchor.z,
                (rand.nextDouble() - 0.5D) * 0.07D, 0.08D, (rand.nextDouble() - 0.5D) * 0.07D);
    }

    private static void emitVulnerableMistFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                             Vec3 ventPos, Vec3 sacL, Vec3 sacR, Vec3 haloPos) {
        if (whale.tickCount % 2 == 0) {
            Vec3 origin = switch ((whale.tickCount / 2) % 3) {
                case 0 -> ventPos;
                case 1 -> sacL;
                default -> sacR;
            };
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_STAR_GOLD,
                            0.44F, 1.12F, 18, -0.018F),
                    origin.x + (rand.nextDouble() - 0.5D) * 0.5D,
                    origin.y + (rand.nextDouble() - 0.5D) * 0.4D,
                    origin.z + (rand.nextDouble() - 0.5D) * 0.5D,
                    (rand.nextDouble() - 0.5D) * 0.04D, 0.09D, (rand.nextDouble() - 0.5D) * 0.04D);
        }
        if (whale.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.star(0xFFFFFF, NepheleEntity.COLOR_STAR_GOLD, 0.28F, 0.04F, 16, -0.010F),
                    haloPos.x + (rand.nextDouble() - 0.5D) * 1.8D,
                    haloPos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    haloPos.z + (rand.nextDouble() - 0.5D) * 1.8D,
                    (rand.nextDouble() - 0.5D) * 0.04D, 0.06D, (rand.nextDouble() - 0.5D) * 0.04D);
        }
    }

    private static void emitWhaleAmbientFx(ClientLevel level, RandomSource rand, NepheleEntity whale,
                                           int phase, boolean sacsExposed,
                                           Vec3 haloPos, Vec3 finL, Vec3 finR,
                                           Vec3 streamerL, Vec3 streamerR,
                                           Vec3 sacL, Vec3 sacR, Vec3 ventPos) {
        int cloudEndCol = switch (phase) {
            case 2 -> NepheleEntity.COLOR_STORM_INDIGO;
            case 3 -> NepheleEntity.COLOR_AURORA_LAVENDER;
            default -> NepheleEntity.COLOR_SKY_MIST;
        };

        // 1. 双胸鳍翼尖常驻飘逸云朵拖尾（随拍翅画出轻柔天空云轨）
        int finPeriod = phase >= 2 ? 3 : 4;
        if (whale.tickCount % finPeriod == 0) {
            Vec3 tip = ((whale.tickCount / finPeriod) % 2 == 0) ? finL : finR;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, cloudEndCol,
                            0.44F + rand.nextFloat() * 0.16F, 1.05F + rand.nextFloat() * 0.25F,
                            24 + rand.nextInt(8), -0.006F),
                    tip.x + (rand.nextDouble() - 0.5D) * 0.35D,
                    tip.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    tip.z + (rand.nextDouble() - 0.5D) * 0.35D,
                    (rand.nextDouble() - 0.5D) * 0.025D, 0.015D, (rand.nextDouble() - 0.5D) * 0.025D);
            if (rand.nextInt(3) == 0) {
                level.addParticle(
                        TechParticleOptions.star(0xFFFFFF, NepheleEntity.COLOR_AZURE_HALO,
                                0.16F + rand.nextFloat() * 0.08F, 0.02F, 22, -0.004F),
                        tip.x, tip.y, tip.z,
                        (rand.nextDouble() - 0.5D) * 0.02D, 0.02D, (rand.nextDouble() - 0.5D) * 0.02D);
            }
        }

        // 2. 双尾翼丝带轻拂出的细碎星雾与飘云
        if (whale.tickCount % 5 == 0) {
            Vec3 sTip = ((whale.tickCount / 5) % 2 == 0) ? streamerL : streamerR;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_SKY_MIST, NepheleEntity.COLOR_AURORA_LAVENDER,
                            0.32F, 0.78F, 20, -0.005F),
                    sTip.x + (rand.nextDouble() - 0.5D) * 0.25D,
                    sTip.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    sTip.z + (rand.nextDouble() - 0.5D) * 0.25D,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.012D, (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 3. 冠冕光环四周漂浮的星辉微粒（P2 雷云阶段夹杂偶发柔金雷云电弧）
        int haloStarPeriod = phase >= 2 ? 3 : 5;
        if (whale.tickCount % haloStarPeriod == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.85D + rand.nextDouble() * 0.95D;
            int starCol = (phase == 2 && rand.nextBoolean()) ? NepheleEntity.COLOR_STORM_ARC
                    : (phase >= 3 ? NepheleEntity.COLOR_PEARL_PINK : NepheleEntity.COLOR_AZURE_HALO);
            level.addParticle(
                    TechParticleOptions.star(0xFFFFFF, starCol, 0.18F + rand.nextFloat() * 0.08F, 0.02F,
                            24 + rand.nextInt(10), -0.006F),
                    haloPos.x + Math.cos(ang) * r,
                    haloPos.y + (rand.nextDouble() - 0.5D) * 0.45D,
                    haloPos.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.018D, 0.026D, (rand.nextDouble() - 0.5D) * 0.018D);
        }
        if (phase == 2 && whale.tickCount % 11 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 1.1D + rand.nextDouble() * 0.8D;
            level.addParticle(
                    TechParticleOptions.arc(NepheleEntity.COLOR_STORM_ARC, NepheleEntity.COLOR_STORM_INDIGO,
                            0.55F + rand.nextFloat() * 0.25F, 5),
                    haloPos.x + Math.cos(ang) * r,
                    haloPos.y + (rand.nextDouble() - 0.5D) * 0.6D,
                    haloPos.z + Math.sin(ang) * r,
                    0.0D, 0.01D, 0.0D);
        }

        // 4. 尾部常驻散热口：柔亮云雾与微光呼吸（引导常驻弱点位置）
        if (whale.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_AZURE_HALO,
                            0.36F, 0.88F, 18, -0.010F),
                    ventPos.x + (rand.nextDouble() - 0.5D) * 0.35D,
                    ventPos.y + (rand.nextDouble() - 0.5D) * 0.30D,
                    ventPos.z + (rand.nextDouble() - 0.5D) * 0.35D,
                    (rand.nextDouble() - 0.5D) * 0.03D, 0.035D, (rand.nextDouble() - 0.5D) * 0.03D);
        }

        // 5. P3 力竭 / 开窗期：背部双气囊暴露，升腾虹彩微雾与星辉（清晰指引弱点）
        if (sacsExposed && whale.tickCount % 3 == 0) {
            Vec3 sac = ((whale.tickCount / 3) % 2 == 0) ? sacL : sacR;
            level.addParticle(
                    TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE, NepheleEntity.COLOR_PEARL_PINK,
                            0.40F, 0.96F, 20, -0.015F),
                    sac.x + (rand.nextDouble() - 0.5D) * 0.45D,
                    sac.y + 0.15D,
                    sac.z + (rand.nextDouble() - 0.5D) * 0.45D,
                    (rand.nextDouble() - 0.5D) * 0.025D, 0.055D, (rand.nextDouble() - 0.5D) * 0.025D);
            if (rand.nextBoolean()) {
                level.addParticle(
                        TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD, NepheleEntity.COLOR_PEARL_PINK,
                                0.20F, 0.03F, 18, -0.010F),
                        sac.x + (rand.nextDouble() - 0.5D) * 0.55D,
                        sac.y + 0.25D,
                        sac.z + (rand.nextDouble() - 0.5D) * 0.55D,
                        0.0D, 0.05D, 0.0D);
            }
        }
    }
}
