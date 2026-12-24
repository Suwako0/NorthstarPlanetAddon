package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity.*;

/**
 * 赫菲斯托斯巨像远程招式与服务端轻量化抛体调度（熔弹齐射 / 高压蒸汽炮束 / 熔炉齿轮弹幕）。
 *
 * <p>严格遵守金星 Boss 零方块破坏约束：所有抛体、光束与爆裂仅作用于实体与视觉特效，不破坏任何世界方块。</p>
 */
public final class HephaestusRangedSkills {

    // ------------------------------------------------------------------ 远程招式参数
    public static final double MAGMA_SHELL_GRAVITY = 0.045D;
    public static final int MAGMA_SHELL_FLIGHT_TICKS = 22;
    public static final double MAGMA_SHELL_BLAST_RADIUS = 2.8D;
    public static final float MAGMA_SHELL_DAMAGE = 9.0F;

    public static final double STEAM_CANNON_LENGTH = 34.0D;
    public static final double STEAM_CANNON_HIT_RADIUS = 1.45D;
    public static final float STEAM_CANNON_DAMAGE = 13.0F;

    public static final double GEAR_SPEED = 1.05D;
    public static final int GEAR_MAX_LIFE_TICKS = 42;
    public static final double GEAR_HIT_RADIUS = 1.35D;
    public static final double GEAR_SPLASH_RADIUS = 2.3D;
    public static final float GEAR_DIRECT_DAMAGE = 8.5F;
    public static final float GEAR_SPLASH_DAMAGE = 4.0F;

    private final List<MagmaShell> magmaShells = new ArrayList<>();
    private final List<BlazingGear> blazingGears = new ArrayList<>();

    public int activeProjectileCount() {
        return this.magmaShells.size() + this.blazingGears.size();
    }

    public int magmaShellCount() {
        return this.magmaShells.size();
    }

    public int blazingGearCount() {
        return this.blazingGears.size();
    }

    public void clear() {
        this.magmaShells.clear();
        this.blazingGears.clear();
    }

    /**
     * 精确求解抛物线初速度（逐 tick 累加重力 {@code gravity}，先加位移再减重力）：
     * 保证经过 {@code flightTicks} 后炮弹准确落入目标落点附近。
     */
    public static Vec3 solveBallisticVelocity(Vec3 start, Vec3 target, int flightTicks, double gravity) {
        int ticks = Math.max(1, flightTicks);
        double dx = (target.x - start.x) / ticks;
        double dz = (target.z - start.z) / ticks;
        // 离散步进：y(N) = y0 + N*vy - g * N*(N-1)/2
        double dy = (target.y - start.y + 0.5D * gravity * ticks * (ticks - 1)) / ticks;
        return new Vec3(dx, dy, dz);
    }

    /**
     * 远程技能 ①：锻炉熔弹齐射 —— 从双肩熔炉炮口抛射多枚高热熔岩锻弹，落点带日冕预警圈，撞击炸裂熔火坑。
     */
    public void launchMagmaVolley(ServerLevel serverLevel, HephaestusEntity caster,
                                  Vec3 primaryTarget, int shellCount) {
        int count = Math.max(1, shellCount);

        for (int i = 0; i < count; i++) {
            boolean leftShoulder = (i % 2 == 1);
            Vec3 muzzle = caster.localToWorld(leftShoulder ? -46.0D : 46.0D, 134.0D, -22.0D);

            // 第 0 枚直指目标当前位置，其余围绕目标呈战术散布封锁走位
            Vec3 landing;
            if (i == 0) {
                landing = primaryTarget;
            } else {
                double spreadAngle = ((i - 1) * (Math.PI * 2.0D / Math.max(1, count - 1))) + (caster.tickCount * 0.25D);
                double spreadRadius = 2.8D + (i % 2) * 1.4D;
                landing = primaryTarget.add(
                        Math.cos(spreadAngle) * spreadRadius,
                        0.0D,
                        Math.sin(spreadAngle) * spreadRadius);
            }

            int flightTicks = MAGMA_SHELL_FLIGHT_TICKS + (i * 3);
            Vec3 velocity = solveBallisticVelocity(muzzle, landing, flightTicks, MAGMA_SHELL_GRAVITY);
            this.magmaShells.add(new MagmaShell(muzzle, velocity, landing, flightTicks + 14));

            // 炮口喷射烈焰 + 蒸汽 + 落地烈焰日冕预警圈
            VfxNetwork.solarSigil(serverLevel, landing.x, landing.y + 0.08D, landing.z,
                    (float) MAGMA_SHELL_BLAST_RADIUS, 3.2F, flightTicks + 2,
                    COLOR_MAGMA_ORANGE, COLOR_FURNACE_WHITE);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.flame(COLOR_FURNACE_WHITE, COLOR_MAGMA_ORANGE, 0.42F, 0.08F, 14, -0.02F),
                    muzzle.x, muzzle.y, muzzle.z, 12, 0.55D, 0.55D, 0.55D, 0.09D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.steam(COLOR_STEAM_WHITE, COLOR_STEAM_MIST, 0.48F, 1.15F, 18, -0.022F),
                    muzzle.x, muzzle.y + 0.2D, muzzle.z, 8, 0.45D, 0.45D, 0.45D, 0.06D);
        }

        // 双肩发射后座微光环与重炮轰鸣
        Vec3 chest = caster.localToWorld(0.0D, 118.0D, -26.0D);
        VfxNetwork.clockworkBurst(serverLevel, chest.x, chest.y, chest.z,
                3.6F, 0.0F, 14, COLOR_BRASS_BRONZE, COLOR_MOLTEN_GOLD, 0.35F, 26.0F);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.BLAZE_SHOOT,
                SoundSource.HOSTILE, 2.4F, 0.55F);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 1.8F, 0.85F);
    }

    /**
     * 远程技能 ②：高压蒸汽炮束 —— 沿前摇锁定方向发射 34 格白热高压熔炉炮束，穿透伤害 + 强击退 + 蒸汽齿轮尾迹。
     */
    public void fireSteamCannon(ServerLevel serverLevel, HephaestusEntity caster,
                                Vec3 origin, Vec3 direction, Predicate<LivingEntity> victims) {
        Vec3 dir = direction.lengthSqr() > 1.0E-6D ? direction.normalize() : caster.horizontalLook();
        Vec3 rawEnd = origin.add(dir.scale(STEAM_CANNON_LENGTH));

        // 射线遇实心方块自然截断（不破坏方块）
        BlockHitResult clip = serverLevel.clip(new ClipContext(
                origin, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        Vec3 end = clip.getType() == HitResult.Type.BLOCK ? clip.getLocation() : rawEnd;
        double actualLen = origin.distanceTo(end);

        // 3D 主光束（白热核心 + 熔橙外焰）+ 机械齿轮高压流光带 + 末端机械爆发
        VfxNetwork.phosphorosStarLance(serverLevel,
                origin.x, origin.y, origin.z,
                end.x, end.y, end.z,
                18, COLOR_FURNACE_WHITE, COLOR_MAGMA_ORANGE, 0.72F);
        VfxNetwork.dashTrail(serverLevel,
                origin.x, origin.y, origin.z,
                end.x, end.y, end.z,
                16, COLOR_BRASS_BRONZE, COLOR_STEAM_WHITE);
        VfxNetwork.clockworkBurst(serverLevel, end.x, end.y, end.z,
                4.2F, 5.0F, 20, COLOR_MAGMA_ORANGE, COLOR_FURNACE_WHITE, 0.55F, 30.0F);
        VfxNetwork.shockwave(serverLevel, end.x, end.y + 0.12D, end.z,
                0.5F, 4.5F, 0.9F, 14, COLOR_STEAM_WHITE, COLOR_MOLTEN_GOLD, 0.0F, 0.0F);

        // 沿程高压白蒸汽马赫云与炽白火星
        int steps = Math.max(4, (int) Math.ceil(actualLen / 2.4D));
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            double px = Mth.lerp(t, origin.x, end.x);
            double py = Mth.lerp(t, origin.y, end.y);
            double pz = Mth.lerp(t, origin.z, end.z);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.steam(COLOR_STEAM_WHITE, COLOR_STEAM_MIST, 0.52F, 1.35F, 18, -0.018F),
                    px, py, pz, 4, 0.45D, 0.45D, 0.45D, 0.05D);
            if (i % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_FURNACE_WHITE, COLOR_MAGMA_ORANGE, 0.26F, 0.04F, 14, 0.025F),
                        px, py, pz, 5, 0.4D, 0.4D, 0.4D, 0.16D);
            }
        }

        // 线段精确命中判定（宽半径 STEAM_CANNON_HIT_RADIUS）
        AABB beamBounds = new AABB(origin, end).inflate(STEAM_CANNON_HIT_RADIUS + 1.0D);
        List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(LivingEntity.class, beamBounds, victims);
        Vec3 flatPush = new Vec3(dir.x, 0.0D, dir.z);
        Vec3 pushDir = flatPush.lengthSqr() > 1.0E-4D ? flatPush.normalize() : caster.horizontalLook();

        for (LivingEntity victim : candidates) {
            Vec3 center = victim.getBoundingBox().getCenter();
            double distToRay = distancePointToSegment(center, origin, end);
            double hitRadius = STEAM_CANNON_HIT_RADIUS + Math.max(victim.getBbWidth(), victim.getBbHeight()) * 0.35D;
            if (distToRay <= hitRadius) {
                victim.hurt(serverLevel.damageSources().mobAttack(caster), STEAM_CANNON_DAMAGE);
                victim.igniteForSeconds(2.5F);
                victim.push(pushDir.x * 1.15D, 0.42D, pushDir.z * 1.15D);
                victim.hurtMarked = true;
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_FURNACE_WHITE, COLOR_MOLTEN_GOLD, 0.32F, 0.05F, 16, 0.03F),
                        center.x, center.y, center.z, 18, 0.45D, 0.55D, 0.45D, 0.22D);
            }
        }

        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.HOSTILE, 2.8F, 0.68F);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 2.6F, 0.72F);
    }

    /**
     * 远程技能 ③：熔炉齿轮弹幕（P2/P3）—— 水平扇形甩出多枚高速自旋炽热黄铜锯齿飞轮，命中或撞墙触发子母熔火爆裂。
     */
    public void launchGearBarrage(ServerLevel serverLevel, HephaestusEntity caster,
                                  Vec3 baseForward, int gearCount) {
        int count = Math.max(3, gearCount);
        Vec3 forward = new Vec3(baseForward.x, 0.0D, baseForward.z);
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = caster.horizontalLook();
        } else {
            forward = forward.normalize();
        }

        // 从巨像胸前推出（置于自身碰撞箱前缘附近，避免刚生成就撞进身体后面）
        Vec3 origin = caster.position().add(forward.scale(4.6D)).add(0.0D, 2.0D, 0.0D);
        double totalArcDeg = count >= 7 ? 84.0D : 72.0D;

        for (int i = 0; i < count; i++) {
            double t = count == 1 ? 0.5D : i / (double) (count - 1);
            double ang = Math.toRadians((t - 0.5D) * totalArcDeg);
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            Vec3 dir = new Vec3(
                    forward.x * cos - forward.z * sin,
                    0.0D,
                    forward.x * sin + forward.z * cos).normalize();
            this.blazingGears.add(new BlazingGear(origin, origin, dir.scale(GEAR_SPEED), GEAR_MAX_LIFE_TICKS));
        }

        float yawDeg = (float) (Mth.atan2(-forward.x, forward.z) * Mth.RAD_TO_DEG);
        VfxNetwork.slashArc(serverLevel, caster.getX(), caster.getY() + 2.4D, caster.getZ(),
                yawDeg, 7.6F, (float) totalArcDeg + 20.0F, 14, COLOR_BRASS_BRONZE, COLOR_FURNACE_WHITE);
        VfxNetwork.clockworkBurst(serverLevel, origin.x, origin.y, origin.z,
                4.2F, 0.0F, 16, COLOR_MOLTEN_GOLD, COLOR_MAGMA_ORANGE, 0.42F, 28.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.gear(COLOR_BRASS_BRONZE, COLOR_MAGMA_ORANGE, 0.36F, 0.06F, 18, 0.02F),
                origin.x, origin.y, origin.z, 18, 1.4D, 0.6D, 1.4D, 0.22D);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.GRINDSTONE_USE,
                SoundSource.HOSTILE, 2.6F, 0.55F);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.ANVIL_LAND,
                SoundSource.HOSTILE, 2.0F, 0.85F);
    }

    /** 每 tick 推进所有在空中的熔岩锻弹与炽热齿轮。 */
    public void tick(ServerLevel serverLevel, HephaestusEntity caster, Predicate<LivingEntity> victims) {
        if (!this.magmaShells.isEmpty()) {
            this.tickMagmaShells(serverLevel, caster, victims);
        }
        if (!this.blazingGears.isEmpty()) {
            this.tickBlazingGears(serverLevel, caster, victims);
        }
    }

    private void tickMagmaShells(ServerLevel serverLevel, HephaestusEntity caster, Predicate<LivingEntity> victims) {
        Iterator<MagmaShell> it = this.magmaShells.iterator();
        while (it.hasNext()) {
            MagmaShell shell = it.next();
            shell.lifeTicks--;
            Vec3 next = shell.pos.add(shell.vel);
            shell.vel = shell.vel.add(0.0D, -MAGMA_SHELL_GRAVITY, 0.0D);
            shell.pos = next;

            // 飞行轨迹：炽白火核 + 火星 + 蒸汽尾烟
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.flame(COLOR_FURNACE_WHITE, COLOR_MAGMA_ORANGE, 0.44F, 0.09F, 10, -0.015F),
                    shell.pos.x, shell.pos.y, shell.pos.z, 3, 0.14D, 0.14D, 0.14D, 0.02D);
            if (shell.lifeTicks % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_FURNACE_WHITE, COLOR_MOLTEN_GOLD, 0.24F, 0.04F, 10, 0.03F),
                        shell.pos.x, shell.pos.y, shell.pos.z, 3, 0.18D, 0.18D, 0.18D, 0.08D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.steam(COLOR_STEAM_WHITE, COLOR_STEAM_MIST, 0.34F, 0.85F, 14, -0.02F),
                        shell.pos.x, shell.pos.y, shell.pos.z, 1, 0.12D, 0.12D, 0.12D, 0.02D);
            }

            boolean hitVictim = !serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(shell.pos, shell.pos).inflate(1.1D), victims).isEmpty();
            BlockPos bp = BlockPos.containing(shell.pos);
            boolean hitBlock = !serverLevel.getBlockState(bp).getCollisionShape(serverLevel, bp).isEmpty();
            boolean reachedFloor = shell.vel.y < 0.0D && shell.pos.y <= shell.targetHint.y + 0.15D;

            if (hitVictim || hitBlock || reachedFloor || shell.lifeTicks <= 0) {
                this.detonateMagmaShell(serverLevel, caster, shell.pos, victims);
                it.remove();
            }
        }
    }

    private void detonateMagmaShell(ServerLevel serverLevel, HephaestusEntity caster,
                                    Vec3 impact, Predicate<LivingEntity> victims) {
        AABB area = new AABB(
                impact.x - MAGMA_SHELL_BLAST_RADIUS, impact.y - 2.0D, impact.z - MAGMA_SHELL_BLAST_RADIUS,
                impact.x + MAGMA_SHELL_BLAST_RADIUS, impact.y + 2.5D, impact.z + MAGMA_SHELL_BLAST_RADIUS);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, area, victims)) {
            if (Math.hypot(victim.getX() - impact.x, victim.getZ() - impact.z) <= MAGMA_SHELL_BLAST_RADIUS + 0.4D) {
                victim.hurt(serverLevel.damageSources().mobAttack(caster), MAGMA_SHELL_DAMAGE);
                victim.igniteForSeconds(3.0F);
                Vec3 push = new Vec3(victim.getX() - impact.x, 0.0D, victim.getZ() - impact.z);
                Vec3 norm = push.lengthSqr() > 1.0E-4D ? push.normalize() : Vec3.ZERO;
                victim.push(norm.x * 0.55D, 0.32D, norm.z * 0.55D);
            }
        }

        SkillFx.broadcast(serverLevel, ParticleTypes.LAVA, impact.x, impact.y + 0.3D, impact.z,
                14, 1.0D, 0.4D, 1.0D, 0.0D);
        VfxNetwork.forgeCrater(serverLevel, impact.x, impact.y + 0.08D, impact.z,
                (float) MAGMA_SHELL_BLAST_RADIUS * 1.15F, 2.8F, 20,
                COLOR_MAGMA_ORANGE, COLOR_BRASS_BRONZE, 0.38F);
        VfxNetwork.shockwave(serverLevel, impact.x, impact.y + 0.12D, impact.z,
                0.35F, (float) MAGMA_SHELL_BLAST_RADIUS * 1.15F, 0.65F, 12,
                COLOR_MOLTEN_GOLD, COLOR_FURNACE_WHITE, 0.0F, 0.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.flame(COLOR_FURNACE_WHITE, COLOR_FORGE_CRIMSON, 0.38F, 0.07F, 16, -0.02F),
                impact.x, impact.y + 0.35D, impact.z, 18, 1.1D, 0.5D, 1.1D, 0.09D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.gear(COLOR_BRASS_BRONZE, COLOR_MAGMA_ORANGE, 0.24F, 0.04F, 16, 0.025F),
                impact.x, impact.y + 0.45D, impact.z, 6, 0.9D, 0.5D, 0.9D, 0.14D);
        serverLevel.playSound(null, BlockPos.containing(impact), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 1.5F, 0.95F);
    }

    private void tickBlazingGears(ServerLevel serverLevel, HephaestusEntity caster, Predicate<LivingEntity> victims) {
        Iterator<BlazingGear> it = this.blazingGears.iterator();
        while (it.hasNext()) {
            BlazingGear gear = it.next();
            gear.lifeTicks--;
            Vec3 next = gear.pos.add(gear.vel);

            // 允许翻越 1 格小台阶，遇到高墙则爆裂销毁
            BlockPos bp = BlockPos.containing(next);
            boolean blocked = !serverLevel.getBlockState(bp).getCollisionShape(serverLevel, bp).isEmpty();
            if (blocked) {
                BlockPos stepUp = bp.above();
                if (serverLevel.getBlockState(stepUp).getCollisionShape(serverLevel, stepUp).isEmpty()) {
                    next = new Vec3(next.x, stepUp.getY() + 0.55D, next.z);
                    blocked = false;
                }
            }
            gear.pos = next;

            // 高速自旋炽热齿轮视觉特效
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.gear(COLOR_BRASS_BRONZE, COLOR_MAGMA_ORANGE, 0.46F, 0.08F, 8, 0.0F),
                    gear.pos.x, gear.pos.y, gear.pos.z, 2, 0.10D, 0.08D, 0.10D, 0.015D);
            if (gear.lifeTicks % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_FURNACE_WHITE, COLOR_MOLTEN_GOLD, 0.24F, 0.04F, 10, 0.03F),
                        gear.pos.x, gear.pos.y, gear.pos.z, 4, 0.22D, 0.16D, 0.22D, 0.12D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.flame(COLOR_MOLTEN_GOLD, COLOR_FORGE_CRIMSON, 0.28F, 0.05F, 9, -0.01F),
                        gear.pos.x, gear.pos.y, gear.pos.z, 2, 0.16D, 0.12D, 0.16D, 0.03D);
            }

            List<LivingEntity> directHits = serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(gear.pos, gear.pos).inflate(GEAR_HIT_RADIUS), victims);
            if (!directHits.isEmpty()) {
                Set<UUID> hitIds = new HashSet<>();
                Vec3 knock = new Vec3(gear.vel.x, 0.0D, gear.vel.z);
                Vec3 knockDir = knock.lengthSqr() > 1.0E-4D ? knock.normalize() : Vec3.ZERO;
                for (LivingEntity victim : directHits) {
                    victim.hurt(serverLevel.damageSources().mobAttack(caster), GEAR_DIRECT_DAMAGE);
                    victim.igniteForSeconds(1.5F);
                    victim.push(knockDir.x * 0.65D, 0.25D, knockDir.z * 0.65D);
                    hitIds.add(victim.getUUID());
                }
                this.shatterGear(serverLevel, caster, gear, hitIds, victims);
                it.remove();
                continue;
            }

            if (blocked || gear.lifeTicks <= 0) {
                this.shatterGear(serverLevel, caster, gear, Set.of(), victims);
                it.remove();
            }
        }
    }

    private void shatterGear(ServerLevel serverLevel, HephaestusEntity caster, BlazingGear gear,
                             Set<UUID> alreadyHit, Predicate<LivingEntity> victims) {
        Vec3 pos = gear.pos;
        AABB splashBox = new AABB(pos, pos).inflate(GEAR_SPLASH_RADIUS);
        for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, splashBox, victims)) {
            if (alreadyHit.contains(victim.getUUID())) {
                continue;
            }
            if (victim.position().distanceToSqr(pos) <= (GEAR_SPLASH_RADIUS + 0.5D) * (GEAR_SPLASH_RADIUS + 0.5D)) {
                victim.hurt(serverLevel.damageSources().mobAttack(caster), GEAR_SPLASH_DAMAGE);
                victim.igniteForSeconds(1.5F);
            }
        }
        VfxNetwork.clusterSubmunition(serverLevel, gear.origin.x, gear.origin.z,
                pos.x, pos.y, pos.z, (float) GEAR_SPLASH_RADIUS, 16,
                COLOR_MAGMA_ORANGE, COLOR_FURNACE_WHITE, 0.28F, 22.0F);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.spark(COLOR_FURNACE_WHITE, COLOR_MAGMA_ORANGE, 0.28F, 0.05F, 14, 0.04F),
                pos.x, pos.y, pos.z, 16, 0.45D, 0.45D, 0.45D, 0.20D);
        serverLevel.playSound(null, BlockPos.containing(pos), SoundEvents.ANVIL_BREAK,
                SoundSource.HOSTILE, 1.2F, 1.35F);
    }

    /** 点到三维线段的最短距离（用于蒸汽炮束精准碰撞判定）。 */
    public static double distancePointToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSqr = ab.lengthSqr();
        if (lenSqr <= 1.0E-8D) {
            return p.distanceTo(a);
        }
        double t = Mth.clamp(p.subtract(a).dot(ab) / lenSqr, 0.0D, 1.0D);
        Vec3 closest = a.add(ab.scale(t));
        return p.distanceTo(closest);
    }

    private static final class MagmaShell {
        Vec3 pos;
        Vec3 vel;
        final Vec3 targetHint;
        int lifeTicks;

        MagmaShell(Vec3 pos, Vec3 vel, Vec3 targetHint, int lifeTicks) {
            this.pos = pos;
            this.vel = vel;
            this.targetHint = targetHint;
            this.lifeTicks = lifeTicks;
        }
    }

    private static final class BlazingGear {
        final Vec3 origin;
        Vec3 pos;
        final Vec3 vel;
        int lifeTicks;

        BlazingGear(Vec3 origin, Vec3 pos, Vec3 vel, int lifeTicks) {
            this.origin = origin;
            this.pos = pos;
            this.vel = vel;
            this.lifeTicks = lifeTicks;
        }
    }
}
