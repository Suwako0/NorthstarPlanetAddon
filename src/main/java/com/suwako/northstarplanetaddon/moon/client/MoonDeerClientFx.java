package com.suwako.northstarplanetaddon.moon.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.client.TechVfxManager;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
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
 * 梦眠月鹿客户端常驻与骨骼追踪星月特效。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.moon.client.renderer.MoonDeerRenderer} 每帧回填
 * 鹿角尖端（{@code antler_l} / {@code antler_r}）、眉心冠冕（{@code crown}）与胸口月纹（{@code rune}）
 * 的实时世界坐标，本类在客户端每 tick 根据月相、动作与虚弱/眩晕状态发射柔光星尘、飘浮弯月与淡蓝梦雾。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class MoonDeerClientFx {

    /** 梦眠月鹿公共配色：星辉白 + 月华冰蓝 + 梦境淡蓝。 */
    public static final int COLOR_PURE_WHITE = 0xFFFFFF;
    public static final int COLOR_STAR_WHITE = 0xF2F9FF;
    public static final int COLOR_PALE_BLUE = 0xB8E6FF;
    public static final int COLOR_MOON_BLUE = 0x86CCFF;
    public static final int COLOR_DREAM_AZURE = 0x62B2FF;
    public static final int COLOR_MIST_BLUE = 0xD8F0FF;

    private static final class BoneCache {
        Vec3 antlerL;
        Vec3 antlerR;
        Vec3 crown;
        Vec3 rune;
        long lastSeenTick;
    }

    private static final Map<Integer, BoneCache> CACHE = new HashMap<>();

    private MoonDeerClientFx() {
    }

    public static void updateBone(MoonDeerEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > 144.0D) {
            return; // 过滤 GUI / 刷怪蛋预览等非世界渲染
        }
        BoneCache cache = CACHE.computeIfAbsent(entity.getId(), id -> new BoneCache());
        cache.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "antler_l" -> cache.antlerL = worldPos;
            case "antler_r" -> cache.antlerR = worldPos;
            case "crown" -> cache.crown = worldPos;
            case "rune" -> cache.rune = worldPos;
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
            if (entity instanceof MoonDeerEntity deer && deer.isAlive()) {
                tickMoonDeer(level, deer);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CACHE.clear();
    }

    private static void tickMoonDeer(ClientLevel level, MoonDeerEntity deer) {
        RandomSource rand = level.random;
        Vec3 base = deer.position();

        // 影袭潜行隐身时：仅留极其轻淡的月雾星尘，避免暴露准确本体轮廓
        if (deer.isInvisible()) {
            if (deer.tickCount % 3 == 0) {
                level.addParticle(
                        TechParticleOptions.glowTranslucent(COLOR_PALE_BLUE, COLOR_DREAM_AZURE, 0.28F, 0.55F, 18, -0.01F),
                        base.x + (rand.nextDouble() - 0.5D) * 1.1D,
                        base.y + 0.35D + rand.nextDouble() * 0.6D,
                        base.z + (rand.nextDouble() - 0.5D) * 1.1D,
                        (rand.nextDouble() - 0.5D) * 0.03D, 0.02D, (rand.nextDouble() - 0.5D) * 0.03D);
            }
            return;
        }

        BoneCache bones = CACHE.get(deer.getId());
        Vec3 crownPos = bones != null && bones.crown != null ? bones.crown : base.add(0.0D, 3.1D, 0.0D);
        Vec3 antlerL = bones != null && bones.antlerL != null ? bones.antlerL : crownPos.add(-0.65D, 0.45D, 0.0D);
        Vec3 antlerR = bones != null && bones.antlerR != null ? bones.antlerR : crownPos.add(0.65D, 0.45D, 0.0D);
        Vec3 runePos = bones != null && bones.rune != null ? bones.rune : base.add(0.0D, 1.55D, 0.0D);

        int phase = deer.getSyncedPhase(); // 0=新月, 1=上弦, 2=满月, 3=月蚀
        boolean stunned = deer.isStunned();
        boolean weakened = deer.isWeakened();
        NMACombatAnimation anim = deer.getCombatAnimation();

        // 1. 常驻鹿角星尘：两支鹿角尖端柔和洒下闪烁四芒星
        int starInterval = phase >= 2 ? 2 : 3;
        if (deer.tickCount % starInterval == 0) {
            Vec3 tip = rand.nextBoolean() ? antlerL : antlerR;
            int c0 = rand.nextBoolean() ? COLOR_PURE_WHITE : COLOR_PALE_BLUE;
            int c1 = phase >= 3 ? COLOR_DREAM_AZURE : COLOR_MOON_BLUE;
            level.addParticle(
                    TechParticleOptions.star(c0, c1, 0.16F + rand.nextFloat() * 0.10F, 0.02F, 22 + rand.nextInt(12), -0.004F),
                    tip.x + (rand.nextDouble() - 0.5D) * 0.35D,
                    tip.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    tip.z + (rand.nextDouble() - 0.5D) * 0.35D,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.018D + rand.nextDouble() * 0.015D,
                    (rand.nextDouble() - 0.5D) * 0.02D);
        }

        // 2. 常驻梦幻弯月漂浮粒子（满月与月蚀更密集，新月轻盈点缀）
        int crescentInterval = phase >= 3 ? 7 : (phase >= 2 ? 11 : 18);
        if (deer.tickCount % crescentInterval == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.7D + rand.nextDouble() * 0.9D;
            level.addParticle(
                    TechParticleOptions.crescent(COLOR_STAR_WHITE, COLOR_PALE_BLUE,
                            0.20F + rand.nextFloat() * 0.08F, 0.06F, 28 + rand.nextInt(14), -0.005F),
                    crownPos.x + Math.cos(ang) * r,
                    crownPos.y - 0.4D + rand.nextDouble() * 0.9D,
                    crownPos.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.018D, 0.022D + rand.nextDouble() * 0.012D,
                    (rand.nextDouble() - 0.5D) * 0.018D);
        }

        // 3. 梦幻淡蓝月雾 + 蹄步微光
        if (deer.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.glowTranslucent(COLOR_MIST_BLUE, COLOR_MOON_BLUE, 0.26F, 0.58F, 26, -0.006F),
                    base.x + (rand.nextDouble() - 0.5D) * 1.6D,
                    base.y + 0.15D + rand.nextDouble() * 0.45D,
                    base.z + (rand.nextDouble() - 0.5D) * 1.6D,
                    (rand.nextDouble() - 0.5D) * 0.02D, 0.015D, (rand.nextDouble() - 0.5D) * 0.02D);
        }
        if (deer.getDeltaMovement().horizontalDistanceSqr() > 0.0025D && deer.tickCount % 3 == 0) {
            level.addParticle(
                    TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_PALE_BLUE, 0.14F, 0.01F, 14, 0.0F),
                    base.x + (rand.nextDouble() - 0.5D) * 1.1D,
                    base.y + 0.08D,
                    base.z + (rand.nextDouble() - 0.5D) * 1.1D,
                    0.0D, 0.025D, 0.0D);
        }

        // 4. 满月 / 月蚀高阶段：地面周期性舒展柔光星月波纹
        if (phase >= 2 && anim == NMACombatAnimation.IDLE && deer.tickCount % (phase >= 3 ? 28 : 42) == 0) {
            TechVfxManager.add(TechVfxManager.Kind.SHOCKWAVE_RING,
                    base.x, base.y + 0.05D, base.z,
                    0.7F, phase >= 3 ? 4.2F : 3.2F, 0.25F, 22,
                    phase >= 3 ? COLOR_DREAM_AZURE : COLOR_PALE_BLUE, COLOR_PURE_WHITE);
        }

        // 5. 眩晕 / 虚弱状态视觉反馈
        if (stunned && deer.tickCount % 3 == 0) {
            double ang = deer.tickCount * 0.35D;
            double sx = crownPos.x + Math.cos(ang) * 0.85D;
            double sz = crownPos.z + Math.sin(ang) * 0.85D;
            level.addParticle(
                    TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_PALE_BLUE, 0.22F, 0.05F, 12, 0.0F),
                    sx, crownPos.y + 0.45D, sz, 0.0D, 0.01D, 0.0D);
        } else if (weakened && deer.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.glowTranslucent(COLOR_PALE_BLUE, COLOR_DREAM_AZURE, 0.22F, 0.48F, 18, 0.015F),
                    runePos.x + (rand.nextDouble() - 0.5D) * 0.8D,
                    runePos.y + (rand.nextDouble() - 0.5D) * 0.5D,
                    runePos.z + (rand.nextDouble() - 0.5D) * 0.8D,
                    0.0D, -0.02D, 0.0D);
        }

        // 6. 技能动作实时客户端蓄力 / 咏唱星辉粒子
        emitSkillClientFx(level, rand, deer, anim, base, crownPos, antlerL, antlerR, runePos);
    }

    private static void emitSkillClientFx(ClientLevel level, RandomSource rand, MoonDeerEntity deer,
                                          NMACombatAnimation anim, Vec3 base,
                                          Vec3 crownPos, Vec3 antlerL, Vec3 antlerR, Vec3 runePos) {
        switch (anim) {
            case DASH -> {
                // 星辉向胸口与双角汇聚，冲刺时身后拉出白蓝星尘流
                for (int i = 0; i < 2; i++) {
                    double ang = rand.nextDouble() * Math.PI * 2.0D;
                    double r = 1.1D + rand.nextDouble() * 0.9D;
                    double sx = runePos.x + Math.cos(ang) * r;
                    double sy = runePos.y + (rand.nextDouble() - 0.5D) * 0.8D;
                    double sz = runePos.z + Math.sin(ang) * r;
                    level.addParticle(
                            TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_MOON_BLUE, 0.22F, 0.03F, 10, 0.0F),
                            sx, sy, sz,
                            (runePos.x - sx) * 0.12D, (runePos.y - sy) * 0.12D, (runePos.z - sz) * 0.12D);
                }
            }
            case BEAM -> {
                // 大量星辰向眉心冠冕与鹿角尖坍缩凝聚
                for (int i = 0; i < 3; i++) {
                    double ang = rand.nextDouble() * Math.PI * 2.0D;
                    double r = 1.2D + rand.nextDouble() * 1.4D;
                    double sx = crownPos.x + Math.cos(ang) * r;
                    double sy = crownPos.y + (rand.nextDouble() - 0.5D) * 1.2D;
                    double sz = crownPos.z + Math.sin(ang) * r;
                    level.addParticle(
                            TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_PALE_BLUE, 0.24F, 0.04F, 11, 0.0F),
                            sx, sy, sz,
                            (crownPos.x - sx) * 0.15D, (crownPos.y - sy) * 0.15D, (crownPos.z - sz) * 0.15D);
                }
                if (deer.tickCount % 4 == 0) {
                    level.addParticle(
                            TechParticleOptions.glow(COLOR_PURE_WHITE, COLOR_MOON_BLUE, 0.36F, 0.08F, 9, 0.0F),
                            crownPos.x, crownPos.y, crownPos.z, 0.0D, 0.0D, 0.0D);
                }
            }
            case MOON_RAIN -> {
                // 仰首唤月：双角不断升起飘飞的弯月与星尘直入夜空
                Vec3 tip = (deer.tickCount % 2 == 0) ? antlerL : antlerR;
                level.addParticle(
                        TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_PALE_BLUE, 0.22F, 0.05F, 22, -0.015F),
                        tip.x + (rand.nextDouble() - 0.5D) * 0.4D, tip.y, tip.z + (rand.nextDouble() - 0.5D) * 0.4D,
                        (rand.nextDouble() - 0.5D) * 0.04D, 0.18D + rand.nextDouble() * 0.08D,
                        (rand.nextDouble() - 0.5D) * 0.04D);
                if (deer.tickCount % 4 == 0) {
                    level.addParticle(
                            TechParticleOptions.crescent(COLOR_STAR_WHITE, COLOR_MOON_BLUE, 0.26F, 0.08F, 24, -0.012F),
                            crownPos.x + (rand.nextDouble() - 0.5D) * 1.2D, crownPos.y + 0.3D,
                            crownPos.z + (rand.nextDouble() - 0.5D) * 1.2D,
                            0.0D, 0.15D, 0.0D);
                }
            }
            case METEOR -> {
                // 梦陨升空/下砸：周身环绕绚丽螺旋银河星涡与弯月
                for (int i = 0; i < 4; i++) {
                    double ang = deer.tickCount * 0.28D + i * (Math.PI * 0.5D);
                    double r = 2.0D + rand.nextDouble() * 1.6D;
                    double sx = base.x + Math.cos(ang) * r;
                    double sy = base.y + 0.6D + rand.nextDouble() * 2.6D;
                    double sz = base.z + Math.sin(ang) * r;
                    level.addParticle(
                            TechParticleOptions.star(COLOR_PURE_WHITE, COLOR_DREAM_AZURE, 0.28F, 0.04F, 16, -0.008F),
                            sx, sy, sz,
                            -Math.sin(ang) * 0.14D, 0.06D, Math.cos(ang) * 0.14D);
                }
                if (deer.tickCount % 3 == 0) {
                    double ang = rand.nextDouble() * Math.PI * 2.0D;
                    level.addParticle(
                            TechParticleOptions.crescent(COLOR_PURE_WHITE, COLOR_PALE_BLUE, 0.32F, 0.08F, 20, 0.0F),
                            base.x + Math.cos(ang) * 1.8D, base.y + 1.4D + rand.nextDouble() * 1.5D,
                            base.z + Math.sin(ang) * 1.8D,
                            (base.x - (base.x + Math.cos(ang) * 1.8D)) * 0.06D, 0.05D,
                            (base.z - (base.z + Math.sin(ang) * 1.8D)) * 0.06D);
                }
            }
            case RING, BARRAGE, MOON_DUST -> {
                // 环绕胸口与双角的柔光月华星辉
                if (deer.tickCount % 2 == 0) {
                    double ang = rand.nextDouble() * Math.PI * 2.0D;
                    double r = 1.4D;
                    level.addParticle(
                            TechParticleOptions.glow(COLOR_STAR_WHITE, COLOR_PALE_BLUE, 0.22F, 0.04F, 14, -0.005F),
                            base.x + Math.cos(ang) * r, base.y + 0.6D + rand.nextDouble() * 1.4D,
                            base.z + Math.sin(ang) * r,
                            Math.cos(ang) * 0.05D, 0.03D, Math.sin(ang) * 0.05D);
                }
            }
            default -> {
            }
        }
    }
}
