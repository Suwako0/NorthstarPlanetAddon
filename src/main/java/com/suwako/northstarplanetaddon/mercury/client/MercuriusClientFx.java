package com.suwako.northstarplanetaddon.mercury.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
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

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 墨丘利客户端常驻、骨骼追踪与冲刺拖尾特效（机械齿轮奇幻风格）。
 *
 * <p>由 {@link com.suwako.northstarplanetaddon.mercury.client.renderer.MercuriusRenderer} 每帧回填
 * 胸口齿轮核（{@code chest}）、双蛇法杖尖端（{@code staff_tip}）、翼靴羽翼（{@code ankle_wing_*}）与
 * 翼甲肩部（{@code pauldron_*}）的实时世界坐标；本类在客户端每 tick 根据动作状态发射机械齿轮粒子、
 * 翼靴流光拖尾与蓄力涡流，并维护冲刺高速残影队列供渲染器绘制 3D 半透明残影。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class MercuriusClientFx {

    /** 单枚冲刺残影的存活 tick。 */
    public static final int AFTERIMAGE_LIFETIME = 8;
    private static final int MAX_AFTERIMAGES = 6;

    /** 一帧冲刺残影快照（世界坐标 + 记录时的朝向 + 创建时刻）。 */
    public record AfterimageSnapshot(double x, double y, double z, float bodyYaw, long createdTick) {
    }

    private static final class EntityFxState {
        Vec3 chest;
        Vec3 head;
        Vec3 staffTip;
        Vec3 ankleWingL;
        Vec3 ankleWingR;
        Vec3 pauldronL;
        Vec3 pauldronR;
        Vec3 handL;
        final Deque<AfterimageSnapshot> afterimages = new ArrayDeque<>();
        long lastSeenTick;
    }

    private static final Map<Integer, EntityFxState> STATES = new HashMap<>();

    private MercuriusClientFx() {
    }

    public static void updateBone(MercuriusEntity entity, String boneName, Vec3 worldPos) {
        if (worldPos.distanceToSqr(entity.position()) > 144.0D) {
            return; // 过滤 GUI / 刷怪蛋预览等非世界渲染
        }
        EntityFxState state = STATES.computeIfAbsent(entity.getId(), id -> new EntityFxState());
        state.lastSeenTick = entity.level().getGameTime();
        switch (boneName) {
            case "chest" -> state.chest = worldPos;
            case "head" -> state.head = worldPos;
            case "staff_tip" -> state.staffTip = worldPos;
            case "ankle_wing_left" -> state.ankleWingL = worldPos;
            case "ankle_wing_right" -> state.ankleWingR = worldPos;
            case "pauldron_left" -> state.pauldronL = worldPos;
            case "pauldron_right" -> state.pauldronR = worldPos;
            case "hand_left" -> state.handL = worldPos;
            default -> {
            }
        }
    }

    /** 供渲染器读取当前实体的活跃冲刺残影快照（由旧到新顺序）。 */
    public static Iterable<AfterimageSnapshot> getAfterimages(MercuriusEntity entity) {
        EntityFxState state = STATES.get(entity.getId());
        if (state == null || state.afterimages.isEmpty()) {
            return Collections.emptyList();
        }
        return state.afterimages;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();

        if (now % 40 == 0 && !STATES.isEmpty()) {
            Iterator<Map.Entry<Integer, EntityFxState>> it = STATES.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue().lastSeenTick > 60) {
                    it.remove();
                }
            }
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof MercuriusEntity mercurius && mercurius.isAlive()) {
                tickMercurius(level, mercurius, now);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STATES.clear();
    }

    private static void tickMercurius(ClientLevel level, MercuriusEntity mercurius, long now) {
        RandomSource rand = level.random;
        EntityFxState state = STATES.computeIfAbsent(mercurius.getId(), id -> new EntityFxState());
        state.lastSeenTick = now;

        // 1. 维护冲刺 3D 残影队列（过期淘汰 + 冲刺期间逐 tick 采样）
        while (!state.afterimages.isEmpty()
                && (now - state.afterimages.peekFirst().createdTick()) > AFTERIMAGE_LIFETIME) {
            state.afterimages.pollFirst();
        }

        boolean dashing = mercurius.isDashing();
        int action = mercurius.getAction();
        boolean stunned = mercurius.isStunnedSynced() || action == MercuriusEntity.ACTION_STUN;
        boolean exposed = mercurius.isExposedSynced();
        int phase = mercurius.getPhase();

        if (dashing) {
            if (state.afterimages.size() >= MAX_AFTERIMAGES) {
                state.afterimages.pollFirst();
            }
            state.afterimages.addLast(new AfterimageSnapshot(
                    mercurius.getX(), mercurius.getY(), mercurius.getZ(), mercurius.yBodyRot, now));
        }

        Vec3 base = mercurius.position();
        Vec3 chestPos = state.chest != null ? state.chest : base.add(0.0D, 2.0D, 0.0D);
        Vec3 headPos = state.head != null ? state.head : base.add(0.0D, 2.85D, 0.0D);
        Vec3 staffTip = state.staffTip != null ? state.staffTip : base.add(0.5D, 2.9D, 0.0D);
        Vec3 wingL = state.ankleWingL != null ? state.ankleWingL : base.add(-0.35D, 0.35D, 0.0D);
        Vec3 wingR = state.ankleWingR != null ? state.ankleWingR : base.add(0.35D, 0.35D, 0.0D);
        Vec3 pauldronL = state.pauldronL != null ? state.pauldronL : base.add(-0.5D, 2.55D, 0.0D);
        Vec3 pauldronR = state.pauldronR != null ? state.pauldronR : base.add(0.5D, 2.55D, 0.0D);

        // 2. 高速冲刺：翼靴双流光拖尾 + 双蛇杖矛尖穿透电弧 + 肩甲气旋 + 飞散齿轮
        if (dashing) {
            emitDashTrails(level, rand, mercurius, base, staffTip, wingL, wingR, pauldronL, pauldronR);
            return;
        }

        // 3. 冲刺前摇蓄力：发条上弦齿轮向胸口与杖尖涡旋聚能 + 翼靴预热火花
        if (action == MercuriusEntity.ACTION_WINDUP) {
            emitWindupCharge(level, rand, mercurius, chestPos, staffTip, wingL, wingR);
            return;
        }

        // 4. 硬直 / 破防：齿轮卡死崩裂火花 + 蓝白短路电弧（清晰提示输出窗口）
        if (stunned || exposed) {
            emitStunJammedFx(level, rand, mercurius, chestPos, headPos, stunned);
            return;
        }

        // 5. 环形缠绕 / 信标投掷 / 窃取动作的杖尖与手部齿轮闪光
        if (action == MercuriusEntity.ACTION_COIL) {
            for (int i = 0; i < 3; i++) {
                double ang = mercurius.tickCount * 0.42D + i * (Math.PI * 2.0D / 3.0D);
                double r = 0.75D + rand.nextDouble() * 0.35D;
                level.addParticle(
                        TechParticleOptions.gear(MercuriusEntity.COLOR_BRASS_GOLD,
                                MercuriusEntity.COLOR_AETHER_CYAN, 0.22F, 0.04F, 12, 0.0F),
                        staffTip.x + Math.cos(ang) * r,
                        staffTip.y + (rand.nextDouble() - 0.5D) * 0.35D,
                        staffTip.z + Math.sin(ang) * r,
                        -Math.sin(ang) * 0.08D, 0.02D, Math.cos(ang) * 0.08D);
            }
        } else if ((action == MercuriusEntity.ACTION_BEACON || action == MercuriusEntity.ACTION_STEAL)
                && state.handL != null && mercurius.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.spark(MercuriusEntity.COLOR_CORE_WHITE,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.20F, 0.03F, 9, 0.0F),
                    state.handL.x + (rand.nextDouble() - 0.5D) * 0.25D,
                    state.handL.y + (rand.nextDouble() - 0.5D) * 0.25D,
                    state.handL.z + (rand.nextDouble() - 0.5D) * 0.25D,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.03D, (rand.nextDouble() - 0.5D) * 0.06D);
        }

        // 6. 常驻机械齿轮奇幻氛围：胸口发条微光 + 翼靴奔跑尾焰
        int gearPeriod = phase >= 3 ? 4 : (phase >= 2 ? 6 : 9);
        if (mercurius.tickCount % gearPeriod == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 0.42D + rand.nextDouble() * 0.45D;
            int c0 = rand.nextBoolean() ? MercuriusEntity.COLOR_BRASS_GOLD : MercuriusEntity.COLOR_AETHER_CYAN;
            int c1 = MercuriusEntity.COLOR_BRONZE_AMBER;
            level.addParticle(
                    TechParticleOptions.gear(c0, c1, 0.16F + rand.nextFloat() * 0.08F, 0.03F, 18 + rand.nextInt(8), -0.004F),
                    chestPos.x + Math.cos(ang) * r,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.55D,
                    chestPos.z + Math.sin(ang) * r,
                    (rand.nextDouble() - 0.5D) * 0.015D, 0.020D, (rand.nextDouble() - 0.5D) * 0.015D);
        }

        // 奔跑时脚踝羽翼洒出细碎金青粒子
        if (mercurius.getDeltaMovement().horizontalDistanceSqr() > 0.008D && mercurius.tickCount % 2 == 0) {
            Vec3 footWing = (mercurius.tickCount % 4 == 0) ? wingL : wingR;
            level.addParticle(
                    TechParticleOptions.spark(MercuriusEntity.COLOR_BRASS_GOLD,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.15F, 0.02F, 10, 0.0F),
                    footWing.x + (rand.nextDouble() - 0.5D) * 0.18D,
                    footWing.y + (rand.nextDouble() - 0.5D) * 0.14D,
                    footWing.z + (rand.nextDouble() - 0.5D) * 0.18D,
                    0.0D, 0.025D, 0.0D);
        }
    }

    private static void emitWindupCharge(ClientLevel level, RandomSource rand, MercuriusEntity mercurius,
                                         Vec3 chestPos, Vec3 staffTip, Vec3 wingL, Vec3 wingR) {
        // 发条蓄能涡流：鎏金齿轮与奥术青火花向胸口齿轮核高速汇聚
        for (int i = 0; i < 3; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 1.25D + rand.nextDouble() * 1.15D;
            double sx = chestPos.x + Math.cos(ang) * r;
            double sy = chestPos.y + (rand.nextDouble() - 0.5D) * 1.1D;
            double sz = chestPos.z + Math.sin(ang) * r;
            int c0 = (i == 0) ? MercuriusEntity.COLOR_AETHER_CYAN : MercuriusEntity.COLOR_BRASS_GOLD;
            level.addParticle(
                    TechParticleOptions.spark(MercuriusEntity.COLOR_CORE_WHITE, c0, 0.21F, 0.03F, 9, 0.0F),
                    sx, sy, sz,
                    (chestPos.x - sx) * 0.15D, (chestPos.y - sy) * 0.15D, (chestPos.z - sz) * 0.15D);
        }

        if (mercurius.tickCount % 2 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = 1.4D + rand.nextDouble() * 0.7D;
            double gx = chestPos.x + Math.cos(ang) * r;
            double gy = chestPos.y + (rand.nextDouble() - 0.5D) * 0.8D;
            double gz = chestPos.z + Math.sin(ang) * r;
            level.addParticle(
                    TechParticleOptions.gear(MercuriusEntity.COLOR_BRASS_GOLD,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.24F, 0.05F, 11, 0.0F),
                    gx, gy, gz,
                    (chestPos.x - gx) * 0.12D, (chestPos.y - gy) * 0.12D, (chestPos.z - gz) * 0.12D);
        }

        // 双蛇杖尖端聚能脉冲环
        if (mercurius.tickCount % 4 == 0) {
            level.addParticle(
                    TechParticleOptions.ring(MercuriusEntity.COLOR_AETHER_CYAN,
                            MercuriusEntity.COLOR_BRASS_GOLD, 0.62F, 0.14F, 7),
                    staffTip.x, staffTip.y, staffTip.z, 0.0D, 0.0D, 0.0D);
        }

        // 双翼靴喷口预热火花
        emitWingJet(level, rand, wingL, MercuriusEntity.COLOR_BRASS_GOLD, MercuriusEntity.COLOR_AETHER_CYAN, 0.08D);
        emitWingJet(level, rand, wingR, MercuriusEntity.COLOR_AETHER_CYAN, MercuriusEntity.COLOR_BRASS_GOLD, 0.08D);
    }

    private static void emitDashTrails(ClientLevel level, RandomSource rand, MercuriusEntity mercurius,
                                       Vec3 base, Vec3 staffTip, Vec3 wingL, Vec3 wingR,
                                       Vec3 pauldronL, Vec3 pauldronR) {
        // 1. 双翼靴高速奥术流光拖尾（一金一青交替拉丝）
        for (int i = 0; i < 2; i++) {
            emitWingJet(level, rand, wingL, MercuriusEntity.COLOR_BRASS_GOLD, MercuriusEntity.COLOR_BRONZE_AMBER, 0.12D);
            emitWingJet(level, rand, wingR, MercuriusEntity.COLOR_AETHER_CYAN, MercuriusEntity.COLOR_BRASS_GOLD, 0.12D);
        }

        // 2. 双蛇杖矛尖破空电弧与白金核心流光
        level.addParticle(
                TechParticleOptions.glow(MercuriusEntity.COLOR_CORE_WHITE,
                        MercuriusEntity.COLOR_AETHER_CYAN, 0.34F, 0.05F, 8, 0.0F),
                staffTip.x, staffTip.y, staffTip.z,
                (rand.nextDouble() - 0.5D) * 0.05D, (rand.nextDouble() - 0.5D) * 0.05D,
                (rand.nextDouble() - 0.5D) * 0.05D);
        if (mercurius.tickCount % 2 == 0) {
            level.addParticle(
                    TechParticleOptions.arc(MercuriusEntity.COLOR_CORE_WHITE,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.58F, 5),
                    staffTip.x + (rand.nextDouble() - 0.5D) * 0.35D,
                    staffTip.y + (rand.nextDouble() - 0.5D) * 0.35D,
                    staffTip.z + (rand.nextDouble() - 0.5D) * 0.35D,
                    0.0D, 0.0D, 0.0D);
        }

        // 3. 双肩翼甲气旋拖尾
        level.addParticle(
                TechParticleOptions.glow(MercuriusEntity.COLOR_BRASS_GOLD,
                        MercuriusEntity.COLOR_AETHER_CYAN, 0.24F, 0.04F, 9, 0.0F),
                pauldronL.x, pauldronL.y, pauldronL.z,
                (rand.nextDouble() - 0.5D) * 0.04D, 0.02D, (rand.nextDouble() - 0.5D) * 0.04D);
        level.addParticle(
                TechParticleOptions.glow(MercuriusEntity.COLOR_AETHER_CYAN,
                        MercuriusEntity.COLOR_BRASS_GOLD, 0.24F, 0.04F, 9, 0.0F),
                pauldronR.x, pauldronR.y, pauldronR.z,
                (rand.nextDouble() - 0.5D) * 0.04D, 0.02D, (rand.nextDouble() - 0.5D) * 0.04D);

        // 4. 沿躯干抛洒的自旋机械齿轮尾流
        for (int i = 0; i < 2; i++) {
            int c0 = (i == 0) ? MercuriusEntity.COLOR_BRASS_GOLD : MercuriusEntity.COLOR_AETHER_CYAN;
            int c1 = (i == 0) ? MercuriusEntity.COLOR_BRONZE_AMBER : MercuriusEntity.COLOR_BRASS_GOLD;
            level.addParticle(
                    TechParticleOptions.gear(c0, c1, 0.24F + rand.nextFloat() * 0.08F, 0.04F, 12, 0.008F),
                    base.x + (rand.nextDouble() - 0.5D) * 0.85D,
                    base.y + 0.65D + rand.nextDouble() * 1.65D,
                    base.z + (rand.nextDouble() - 0.5D) * 0.85D,
                    (rand.nextDouble() - 0.5D) * 0.06D, 0.02D, (rand.nextDouble() - 0.5D) * 0.06D);
        }
    }

    private static void emitStunJammedFx(ClientLevel level, RandomSource rand, MercuriusEntity mercurius,
                                         Vec3 chestPos, Vec3 headPos, boolean stunned) {
        // 齿轮卡死：胸口与头部间歇爆出蓝白短路电弧与乱飞的小齿轮
        if (mercurius.tickCount % (stunned ? 3 : 5) == 0) {
            Vec3 origin = rand.nextBoolean() ? chestPos : headPos;
            level.addParticle(
                    TechParticleOptions.arc(MercuriusEntity.COLOR_CORE_WHITE,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.55F + rand.nextFloat() * 0.25F, 6),
                    origin.x + (rand.nextDouble() - 0.5D) * 0.9D,
                    origin.y + (rand.nextDouble() - 0.5D) * 0.7D,
                    origin.z + (rand.nextDouble() - 0.5D) * 0.9D,
                    0.0D, 0.02D, 0.0D);
        }
        if (mercurius.tickCount % 4 == 0) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            level.addParticle(
                    TechParticleOptions.gear(MercuriusEntity.COLOR_BRASS_GOLD,
                            MercuriusEntity.COLOR_WARN_CRIMSON, 0.22F, 0.05F, 16, 0.035F),
                    chestPos.x + (rand.nextDouble() - 0.5D) * 0.5D,
                    chestPos.y + (rand.nextDouble() - 0.5D) * 0.4D,
                    chestPos.z + (rand.nextDouble() - 0.5D) * 0.5D,
                    Math.cos(ang) * 0.10D, 0.09D + rand.nextDouble() * 0.05D, Math.sin(ang) * 0.10D);
        }
        if (stunned && mercurius.tickCount % 3 == 0) {
            // 头顶缓慢盘旋的卡顿齿轮眩晕环
            double ang = mercurius.tickCount * 0.34D;
            level.addParticle(
                    TechParticleOptions.spark(MercuriusEntity.COLOR_BRASS_GOLD,
                            MercuriusEntity.COLOR_AETHER_CYAN, 0.20F, 0.04F, 10, 0.0F),
                    headPos.x + Math.cos(ang) * 0.65D,
                    headPos.y + 0.55D,
                    headPos.z + Math.sin(ang) * 0.65D,
                    0.0D, 0.01D, 0.0D);
        }
    }

    private static void emitWingJet(ClientLevel level, RandomSource rand, Vec3 pos,
                                    int startCol, int endCol, double spread) {
        level.addParticle(
                TechParticleOptions.glow(startCol, endCol, 0.22F, 0.03F, 9, 0.0F),
                pos.x + (rand.nextDouble() - 0.5D) * spread,
                pos.y + (rand.nextDouble() - 0.5D) * spread,
                pos.z + (rand.nextDouble() - 0.5D) * spread,
                (rand.nextDouble() - 0.5D) * 0.03D, 0.015D, (rand.nextDouble() - 0.5D) * 0.03D);
        if (rand.nextBoolean()) {
            level.addParticle(
                    TechParticleOptions.spark(MercuriusEntity.COLOR_CORE_WHITE, startCol, 0.15F, 0.02F, 7, 0.0F),
                    pos.x + (rand.nextDouble() - 0.5D) * spread,
                    pos.y + (rand.nextDouble() - 0.5D) * spread,
                    pos.z + (rand.nextDouble() - 0.5D) * spread,
                    (rand.nextDouble() - 0.5D) * 0.05D, 0.025D, (rand.nextDouble() - 0.5D) * 0.05D);
        }
    }
}
