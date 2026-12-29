package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.venus.combat.ModDamageSources;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity.*;

/** 启明剑舞。所有判定与 GeckoLib 使用同一 actionStart，切换轨道状态后不留延迟任务。 */
public final class AphroditeDuel {
    public static final float RAIN_RADIUS = 12, LAND_RADIUS = 4, COMET_RADIUS = 3.5F, MIRAGE_RADIUS = 7;
    public static final int COMET_START = 10, COMET_INTERVAL = 18, COMET_FLIGHT = 16, COMET_COUNT = 4;
    private static final int[] ROTATION = {ACTION_DOUBLE, ACTION_PLUMES, ACTION_COMETS, ACTION_MIRAGE, ACTION_PARRY};
    private static final float REACH = 5.8F;
    private final AphroditeEntity boss;
    private int next, pause, basicCd;
    private boolean reverse;
    private Vec3 heading = Vec3.ZERO;
    private double launchY;

    AphroditeDuel(AphroditeEntity boss) {
        this.boss = boss;
    }

    void reset() {
        next = pause = basicCd = 0;
        reverse = false;
    }

    void stop() {
        boss.getNavigation().stop();
        boss.setSpeed(0);
        boss.setDeltaMovement(0, Math.min(boss.getDeltaMovement().y, 0), 0);
    }

    void tick(ServerLevel level, LivingEntity target) {
        int action = boss.getAction();
        if (action != ACTION_NONE) {
            stop();
            int age = (int) (level.getGameTime() - boss.actionStart());
            switch (action) {
                case ACTION_CUT, ACTION_REVERSE, ACTION_DOUBLE -> {
                    face(heading);
                    if (action == ACTION_DOUBLE && (age == 10 || age == 21)) {
                        slash(level, 11, age == 21);
                    } else if ((action == ACTION_CUT && age == 9) || (action == ACTION_REVERSE && age == 10)) {
                        slash(level, 8, action == ACTION_REVERSE);
                    }
                }
                case ACTION_PLUMES -> plumes(level, age);
                case ACTION_COMETS -> comets(level, target, age);
                case ACTION_MIRAGE -> mirage(level, age);
                case ACTION_PARRY -> mist(level, age);
            }
            return;
        }
        if (pause > 0) pause--;
        if (basicCd > 0) basicCd--;
        Vec3 to = target.position().subtract(boss.position());
        double distance = to.horizontalDistance();
        if (distance > .01) heading = new Vec3(to.x / distance, 0, to.z / distance);
        face(heading);
        boolean melee = distance <= REACH && Math.abs(to.y) <= 4 && boss.hasLineOfSight(target);
        if (pause == 0 && boss.onGround()) {
            int skill = ROTATION[next];
            // 远距离先用剑阵接近，避免原地空挥或卡在短程招式。
            if (skill == ACTION_DOUBLE && !melee) skill = ACTION_MIRAGE;
            else if (skill == ACTION_PLUMES && distance > RAIN_RADIUS) skill = ACTION_MIRAGE;
            next = (next + 1) % ROTATION.length;
            start(level, skill, target);
            pause = 42;
        } else if (melee && basicCd == 0 && boss.onGround() && pause >= 6) {
            start(level, reverse ? ACTION_REVERSE : ACTION_CUT, target);
            reverse = !reverse;
            basicCd = 24;
        } else if (distance > 3.4 || !melee) {
            if (boss.tickCount % 10 == 0 || (boss.getNavigation().isDone() && boss.tickCount % 5 == 0)) {
                boss.getNavigation().moveTo(target, 1.12);
            }
        } else {
            stop();
        }
    }

    private void start(ServerLevel level, int skill, LivingEntity target) {
        stop();
        Vec3 pos = boss.position();
        switch (skill) {
            case ACTION_DOUBLE, ACTION_CUT, ACTION_REVERSE -> {
                int impact = skill == ACTION_CUT ? 9 : 10;
                boss.playAction(skill, skill == ACTION_DOUBLE ? 30 : impact * 2);
                VfxNetwork.phosphorosConeTelegraph(level, pos.x, pos.y + .12, pos.z, boss.getYRot(),
                        REACH, 150, impact, COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
                sound(level, SoundEvents.TRIDENT_THROW.value(), .78F);
            }
            case ACTION_PLUMES -> {
                launchY = pos.y;
                boss.lockArena(pos);
                boss.playAction(skill, 66);
                circle(level, RAIN_RADIUS, 38);
                sound(level, SoundEvents.ELYTRA_FLYING, 1.4F);
            }
            case ACTION_COMETS -> {
                boss.playAction(skill, 90);
                sound(level, SoundEvents.BLAZE_AMBIENT, .65F);
            }
            case ACTION_MIRAGE -> {
                boss.lockArena(ground(target));
                boss.playAction(skill, 62);
                circle(level, MIRAGE_RADIUS, 51);
                sound(level, SoundEvents.TRIDENT_RIPTIDE_3.value(), .8F);
            }
            case ACTION_PARRY -> {
                boss.playAction(skill, 80);
                for (var player : level.players()) {
                    if (!player.isSpectator() && player.distanceToSqr(boss) <= 48 * 48) {
                        player.displayClientMessage(Component.translatable("message.northstar_planet_addon.aphrodite_parry"), true);
                    }
                }
                VfxNetwork.acidSigil(level, pos.x, pos.y + .1, pos.z, 5, 3, 12,
                        COLOR_SULFUR_CHARTREUSE, COLOR_PHOSPHOROS_GOLD);
                sound(level, SoundEvents.SHIELD_BLOCK, .6F);
            }
        }
    }

    private Vec3 ground(LivingEntity target) {
        return new Vec3(target.getX(), boss.findGroundY(target.getX(), target.getY() + 1, target.getZ()), target.getZ());
    }

    private void face(Vec3 dir) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        boss.setYRot(yaw);
        boss.yBodyRot = yaw;
        boss.setYHeadRot(yaw);
    }

    private void circle(ServerLevel level, float radius, int ticks) {
        Vec3 c = boss.arenaCenter();
        VfxNetwork.phosphorosAstrolabeDomain(level, c.x, c.y + .12, c.z, radius, 1, 1, ticks,
                COLOR_PHOSPHOROS_CYAN, COLOR_PHOSPHOROS_GOLD);
    }

    private List<LivingEntity> victims(ServerLevel level, Vec3 center, double radius, double height) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, height, radius),
                v -> boss.isValidCombatVictim(v) && Math.abs(v.getY() - center.y) <= height
                        && v.position().subtract(center).horizontalDistanceSqr() <= radius * radius);
    }

    private void slash(ServerLevel level, float damage, boolean rising) {
        Vec3 pos = boss.position();
        VfxNetwork.slashArc(level, pos.x, pos.y + (rising ? 1.1 : 2.1), pos.z, boss.getYRot(),
                REACH, 150, 8, rising ? COLOR_PHOSPHOROS_GOLD : COLOR_PHOSPHOROS_CYAN, COLOR_STAR_WHITE);
        sound(level, SoundEvents.PLAYER_ATTACK_SWEEP, rising ? 1.3F : .8F);
        for (LivingEntity victim : victims(level, pos, REACH, 4)) {
            Vec3 d = victim.position().subtract(pos);
            if (d.dot(heading) >= d.horizontalDistance() * Math.cos(Math.toRadians(75)) && boss.hasLineOfSight(victim)) {
                victim.hurt(level.damageSources().mobAttack(boss), damage);
            }
        }
    }

    private void plumes(ServerLevel level, int age) {
        // 走实体碰撞，低天花板会缩短升程。以起跳点为落点，避免锁定半空中的玩家。
        double dy = age >= 5 && age < 14 ? 1.22 : age >= 44 && age < 52
                ? Math.min(0, (launchY - boss.getY()) / (52 - age)) : 0;
        boss.setDeltaMovement(0, dy, 0);
        boss.resetFallDistance();
        Vec3 c = boss.arenaCenter();
        if (age == 16 || age == 28) sound(level, SoundEvents.ENDER_DRAGON_FLAP, 1.5F);
        if (age == 26 || age == 38) {
            for (LivingEntity v : victims(level, c, RAIN_RADIUS, 6)) {
                v.hurt(level.damageSources().mobAttack(boss), 8);
            }
        }
        if (age == 39) circle(level, LAND_RADIUS, 13);
        if (age == 52) {
            VfxNetwork.shockwave(level, c.x, c.y + .15, c.z, .4F, LAND_RADIUS, 1, 14,
                    COLOR_PHOSPHOROS_GOLD, COLOR_STAR_WHITE, .38F, 23);
            sound(level, SoundEvents.GENERIC_EXPLODE.value(), 1.15F);
            for (LivingEntity v : victims(level, c, LAND_RADIUS, 3)) {
                v.hurt(level.damageSources().mobAttack(boss), 15);
            }
        }
    }

    private void comets(ServerLevel level, LivingEntity target, int age) {
        int elapsed = age - COMET_START;
        if (elapsed < 0 || elapsed >= COMET_COUNT * COMET_INTERVAL) return;
        int t = elapsed % COMET_INTERVAL;
        if (t == 0) {
            boss.lockArena(ground(target));
            Vec3 c = boss.arenaCenter();
            VfxNetwork.acidSigil(level, c.x, c.y + .1, c.z, COMET_RADIUS, 1, COMET_FLIGHT,
                    COLOR_ACID_LIME, COLOR_VENOM_VIOLET);
            sound(level, SoundEvents.FIRECHARGE_USE, .7F);
        } else if (t == COMET_FLIGHT) {
            Vec3 c = boss.arenaCenter();
            VfxNetwork.acidBurst(level, c.x, c.y, c.z, COMET_RADIUS, 5, 15,
                    COLOR_ACID_LIME, COLOR_VENOM_VIOLET, .22F, 20);
            level.playSound(null, BlockPos.containing(c), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2, .85F);
            for (LivingEntity v : victims(level, c, COMET_RADIUS, 4)) {
                if (v.hurt(ModDamageSources.acid(level, boss), 12)) {
                    v.addEffect(new MobEffectInstance(ModEffects.CORROSION, 200, 2), boss);
                }
            }
        }
    }

    private void mirage(ServerLevel level, int age) {
        Vec3 c = boss.arenaCenter();
        if (age >= 14 && age <= 44 && (age - 14) % 6 == 0) {
            int step = (age - 14) / 6;
            for (int i = 0; i < 8; i++) {
                double angle = (step * 3 + i) * Math.PI / 4;
                double x = c.x + Math.cos(angle) * MIRAGE_RADIUS, z = c.z + Math.sin(angle) * MIRAGE_RADIUS;
                if (!level.hasChunkAt(BlockPos.containing(x, c.y, z))) continue;
                double y = boss.findGroundY(x, c.y + 3, z);
                Vec3 dest = new Vec3(x, y, z);
                AABB bounds = boss.getBoundingBox().move(dest.subtract(boss.position()));
                if (Math.abs(y - c.y) > 3 || !level.getWorldBorder().isWithinBounds(bounds)
                        || !level.noCollision(boss, bounds) || level.containsAnyLiquid(bounds)
                        || level.noCollision(boss, bounds.move(0, -.1, 0))) continue;
                VfxNetwork.dashTrail(level, boss.getX(), boss.getY() + 2, boss.getZ(), x, y + 2, z, 7,
                        COLOR_PHOSPHOROS_CYAN, COLOR_STAR_WHITE);
                boss.teleportTo(x, y, z);
                break;
            }
            face(c.subtract(boss.position()));
            sound(level, SoundEvents.ENDERMAN_TELEPORT, 1.7F);
        }
        boolean finisher = age == 51;
        if (!finisher && (age < 16 || age > 46 || (age - 16) % 6 != 0)) return;
        Vec3 start = boss.position().add(0, 2.6, 0);
        Vec3 end = c.add(c.subtract(boss.position()).multiply(1, 0, 1)).add(0, .35, 0);
        VfxNetwork.phosphorosStarLance(level, start.x, start.y, start.z, end.x, end.y, end.z,
                6, COLOR_STAR_WHITE, COLOR_PHOSPHOROS_CYAN, .08F);
        VfxNetwork.slashArc(level, c.x, c.y + 1.3, c.z, boss.getYRot(), MIRAGE_RADIUS, finisher ? 360 : 160,
                7, finisher ? COLOR_PHOSPHOROS_GOLD : COLOR_PHOSPHOROS_CYAN, COLOR_STAR_WHITE);
        sound(level, SoundEvents.PLAYER_ATTACK_SWEEP, finisher ? .7F : 1.6F);
        // 每两剑一轮，避免无敌帧吞掉终结斩。
        if (finisher || (age - 16) % 12 == 0) {
            for (LivingEntity v : victims(level, c, MIRAGE_RADIUS, 4)) {
                v.hurt(level.damageSources().mobAttack(boss), finisher ? 11 : 6);
            }
        }
    }

    private void mist(ServerLevel level, int age) {
        if (age % 3 == 0) {
            VfxNetwork.forceParticles(level, TechParticleOptions.cloud(COLOR_SULFUR_CHARTREUSE, COLOR_TOXIC_MIST,
                    .8F, 2.3F, 24, -.012F), boss.getX(), boss.getY() + .65, boss.getZ(), 15, 2.2, .45, 2.2, .04);
        }
        if (age % 15 == 0) {
            for (LivingEntity v : victims(level, boss.position(), 5, 3)) {
                v.hurt(ModDamageSources.acid(level, boss), 4);
                v.addEffect(new MobEffectInstance(ModEffects.CORROSION, 60, 0), boss);
            }
        }
    }

    void breakGuard(ServerLevel level) {
        boss.playAction(ACTION_STAGGER, 20);
        pause = 35;
        sound(level, SoundEvents.SHIELD_BREAK, .7F);
        VfxNetwork.shockwave(level, boss.getX(), boss.getY() + 1, boss.getZ(), 1, 6, 1, 14,
                COLOR_SULFUR_CHARTREUSE, COLOR_STAR_WHITE, .35F, 20);
    }

    private void sound(ServerLevel level, SoundEvent event, float pitch) {
        level.playSound(null, boss.blockPosition(), event, SoundSource.HOSTILE, 2, pitch);
    }
}
