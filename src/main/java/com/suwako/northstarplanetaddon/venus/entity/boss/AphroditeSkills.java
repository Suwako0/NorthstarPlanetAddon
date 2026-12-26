package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

import static com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity.*;

/** Each caster owns its in-flight bolts. Apply the victim filter again at impact. */
public final class AphroditeSkills {
    public static final double P2_VENT_REACH = 11.0D;
    private static final float P2_VENT_DAMAGE = 11.0F;
    private static final float P3_BARRAGE_DAMAGE = 8.0F;
    private final List<StarBolt> starBolts = new ArrayList<>();

    void clear() {
        this.starBolts.clear();
    }

    public int boltCount() {
        return starBolts.size();
    }

    public static void vent(ServerLevel serverLevel, LivingEntity caster, Vec3 forward, double gy,
                            Predicate<LivingEntity> victims) {
        double baseAngle = Math.atan2(forward.z, forward.x);
        AABB area = caster.getBoundingBox().inflate(P2_VENT_REACH);
        List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                victims);

        for (int i = 0; i < 3; i++) {
            double ang = baseAngle + i * (Math.PI * 2.0D / 3.0D);
            double dx = Math.cos(ang);
            double dz = Math.sin(ang);
            float yawDeg = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
            VfxNetwork.acidWaveArc(serverLevel, caster.getX(), gy, caster.getZ(),
                    yawDeg, (float) P2_VENT_REACH, 58.0F, 18,
                    COLOR_SULFUR_CHARTREUSE, COLOR_TARNISHED_GOLD, 0.26F);
            SkillFx.waveArc(serverLevel,
                    TechParticleOptions.steam(COLOR_TOXIC_MIST, COLOR_SULFUR_CHARTREUSE, 0.68F, 1.55F, 20, -0.012F),
                    caster.getX(), gy + 0.9D, caster.getZ(),
                    P2_VENT_REACH, dx, dz, 58.0D, 9, 6);

            for (LivingEntity victim : candidates) {
                Vec3 rel = new Vec3(victim.getX() - caster.getX(), 0.0D, victim.getZ() - caster.getZ());
                double dist = rel.length();
                if (dist <= P2_VENT_REACH && dist > 1.0E-4D
                        && (rel.x * dx + rel.z * dz) / dist >= Math.cos(Math.toRadians(29))) {
                    victim.hurt(ModDamageSources.acid(serverLevel, caster), P2_VENT_DAMAGE);
                    victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 180, 1));
                }
            }
        }
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 2.5F, 0.65F);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.LAVA_EXTINGUISH,
                SoundSource.HOSTILE, 2.2F, 0.85F);
    }

    public void barrage(ServerLevel serverLevel, LivingEntity caster, Vec3 origin, Vec3 baseDir) {
        for (int i = -3; i <= 3; i++) {
            double ang = Math.toRadians(i * 12.0D);
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            Vec3 dir = new Vec3(
                    baseDir.x * cos - baseDir.z * sin,
                    baseDir.y * 0.85D,
                    baseDir.x * sin + baseDir.z * cos).normalize();
            this.starBolts.add(new StarBolt(origin, dir.scale(0.85D), 48));
        }
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.star(COLOR_STAR_WHITE, COLOR_PHOSPHOROS_GOLD, 0.42F, 0.05F, 14, 0.0F),
                origin.x, origin.y, origin.z, 18, 1.2D, 0.8D, 1.2D, 0.16D);
        serverLevel.playSound(null, caster.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.HOSTILE, 2.4F, 1.55F);
    }

    public void tick(ServerLevel serverLevel, LivingEntity caster, Predicate<LivingEntity> victims) {
        if (this.starBolts.isEmpty()) {
            return;
        }
        Iterator<StarBolt> it = this.starBolts.iterator();
        while (it.hasNext()) {
            StarBolt bolt = it.next();
            bolt.lifeTicks--;
            bolt.pos = bolt.pos.add(bolt.vel);
            if (bolt.lifeTicks % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN, 0.36F, 0.06F, 12, 0.0F),
                        bolt.pos.x, bolt.pos.y, bolt.pos.z, 3, 0.10D, 0.10D, 0.10D, 0.015D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.glow(COLOR_PHOSPHOROS_GOLD, COLOR_PHOSPHOROS_CYAN, 0.22F, 0.04F, 8, 0.0F),
                        bolt.pos.x, bolt.pos.y, bolt.pos.z, 1, 0.06D, 0.06D, 0.06D, 0.01D);
            }
            List<LivingEntity> hitTargets = serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(bolt.pos, bolt.pos).inflate(1.25D), victims);
            if (!hitTargets.isEmpty()) {
                for (LivingEntity victim : hitTargets) {
                    victim.hurt(serverLevel.damageSources().indirectMagic(caster, caster), P3_BARRAGE_DAMAGE);
                }
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(COLOR_STAR_WHITE, COLOR_PHOSPHOROS_GOLD, 0.34F, 0.05F, 14, 0.01F),
                        bolt.pos.x, bolt.pos.y, bolt.pos.z, 14, 0.35D, 0.35D, 0.35D, 0.16D);
                it.remove();
                continue;
            }
            BlockPos bp = BlockPos.containing(bolt.pos);
            if (bolt.lifeTicks <= 0 || !serverLevel.getBlockState(bp).getCollisionShape(serverLevel, bp).isEmpty()) {
                it.remove();
            }
        }
    }

    private static final class StarBolt {
        Vec3 pos;
        final Vec3 vel;
        int lifeTicks;

        StarBolt(Vec3 pos, Vec3 vel, int lifeTicks) {
            this.pos = pos;
            this.vel = vel;
            this.lifeTicks = lifeTicks;
        }
    }
}
