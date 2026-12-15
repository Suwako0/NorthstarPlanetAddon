package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 眠月魂灵：玩家攻击造成伤害时，以受击目标为中心召来梦眠月鹿的「月之雨」。
 *
 * <p>整套流程、配色、时间轴与 BOSS 的月之雨同款（数值直接引用 {@link MoonDeerEntity} 的公开常量）：</p>
 * <ul>
 *   <li>0–30 tick：地面星月法阵预警（{@code VfxNetwork.lunarSigil}）+ 每 5 tick 沿圈飘一圈星尘，
 *       和 BOSS 的 {@code emitGroundWarning} 一致；</li>
 *   <li>第 31 tick：7 个落点各来一发 {@code VfxNetwork.celestialBurst} + 升腾四芒星 + 弯月粒子，
 *       与 BOSS 的 {@code moonRainStrike} 同一组调用；</li>
 *   <li>范围伤害：每个落点 ±1.6 格、向上 6 格内，7 点魔法伤害（BOSS 也是 7 点）；
 *       同一实体一次月之雨只结算一次。</li>
 * </ul>
 *
 * <p>冷却：每个玩家 10 秒（200 tick）至多触发一次，用服务器全局 tick 计时。</p>
 */
public final class SleepingMoonSoulEffect {

    /** 触发间隔：10 秒。 */
    public static final long COOLDOWN_TICKS = 200L;
    /** 每个落点的范围伤害。 */
    private static final float STRIKE_DAMAGE = 7.0F;
    /** 命中判定半宽（BOSS 同款 1.5 格，略微放宽到 1.6 以贴合法阵视觉圈）。 */
    private static final double STRIKE_HALF_WIDTH = 1.6D;
    /** 中心必中落点之外的额外落点数量。 */
    private static final int EXTRA_CIRCLES = 6;

    // 与 MoonDeerEntity 的月之雨配色保持逐值一致（那边是 private，这里复制一份）
    private static final int VFX_WHITE = 0xFFFFFF;
    private static final int VFX_STAR_WHITE = 0xF0F8FF;
    private static final int VFX_PALE_BLUE = 0xB8E6FF;
    private static final int VFX_MOON_BLUE = 0x86CCFF;

    /** 上次触发时的服务器 tick（按玩家实例弱引用，玩家下线后自动回收）。 */
    private static final Map<Player, Long> LAST_TRIGGER = new WeakHashMap<>();

    private SleepingMoonSoulEffect() {
    }

    /** 玩家造成伤害后的入口（调用方已确认：服务端 + 玩家穿戴着带眠月魂灵的宇宙合金装备）。 */
    public static void onPlayerDealtDamage(ServerLevel level, Player caster, LivingEntity target) {
        long now = level.getServer().getTickCount();
        Long last = LAST_TRIGGER.get(caster);
        if (last != null && now - last < COOLDOWN_TICKS) {
            return;
        }
        LAST_TRIGGER.put(caster, now);
        trigger(level, caster, target);
    }

    /** 测试 / 诊断用：清空冷却记录（服务端停止或 GameTest 之间隔离）。 */
    public static void resetCooldowns() {
        LAST_TRIGGER.clear();
    }

    private static void trigger(ServerLevel level, Player caster, LivingEntity target) {
        final UUID casterId = caster.getUUID();
        final UUID primaryTargetId = target.getUUID();
        final double centerX = target.getX();
        final double centerY = target.getY();
        final double centerZ = target.getZ();

        // 落点：中心必中目标脚下，外围加 6 个 1.8–4.0 格的随机落点（以目标位置为中心）
        List<Vec3> points = new ArrayList<>(EXTRA_CIRCLES + 1);
        points.add(new Vec3(centerX, centerY, centerZ));
        for (int i = 0; i < EXTRA_CIRCLES; i++) {
            double angle = (Math.PI * 2.0D / EXTRA_CIRCLES) * i + level.random.nextDouble() * 0.35D;
            double radius = 1.8D + level.random.nextDouble() * 2.2D;
            points.add(new Vec3(centerX + Math.cos(angle) * radius, centerY,
                    centerZ + Math.sin(angle) * radius));
        }
        final List<Vec3> strikePoints = List.copyOf(points);

        // 0 tick：地面星月法阵预警（与 BOSS prepareMoonRain 相同的调用）
        for (Vec3 point : strikePoints) {
            VfxNetwork.lunarSigil(level, point.x, point.y + 0.04D, point.z,
                    1.65F, 12.0F, MoonDeerEntity.MOON_RAIN_WARNING_TICKS, VFX_PALE_BLUE, VFX_WHITE);
        }
        // 预警期每 5 tick 沿每个法阵边缘飘一圈星尘（BOSS tickMoonRain → emitGroundWarning）
        for (int delay = 0; delay <= MoonDeerEntity.MOON_RAIN_WARNING_TICKS; delay += 5) {
            final int phase = delay / 5;
            SkillFx.schedule(level, delay, () -> emitGroundWarningRings(level, strikePoints, phase));
        }
        // 第 31 tick：落雨结算
        SkillFx.schedule(level, MoonDeerEntity.MOON_RAIN_STRIKE_TICK,
                () -> strike(level, casterId, primaryTargetId, strikePoints));
    }

    /** 与 BOSS 的 {@code emitGroundWarning(point, 1.3D)} 同款：8 颗四芒星沿圈缓慢旋转。 */
    private static void emitGroundWarningRings(ServerLevel level, List<Vec3> points, int phase) {
        for (Vec3 point : points) {
            for (int index = 0; index < 8; index++) {
                double angle = Math.PI * 2.0D * index / 8.0D + phase * 0.30D;
                VfxNetwork.forceParticles(level,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.18F, 0.02F, 14, -0.006F),
                        point.x + Math.cos(angle) * 1.3D, point.y + 0.10D, point.z + Math.sin(angle) * 1.3D,
                        1, 0.0D, 0.03D, 0.0D, 0.005D);
            }
        }
    }

    /** 与 BOSS 的 {@code moonRainStrike(point)} 同款的落雨表现 + 范围伤害。 */
    private static void strike(ServerLevel level, UUID casterId, UUID primaryTargetId, List<Vec3> points) {
        Player caster = level.getPlayerByUUID(casterId);
        LivingEntity primaryTarget = level.getEntity(primaryTargetId) instanceof LivingEntity living ? living : null;

        for (Vec3 point : points) {
            VfxNetwork.celestialBurst(level, point.x, point.y + 0.06D, point.z,
                    2.4F, 16.0F, 18, VFX_WHITE, VFX_MOON_BLUE, 0.25F, 24.0F);
            VfxNetwork.forceParticles(level,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.26F, 0.03F, 18, -0.005F),
                    point.x, point.y + 4.5D, point.z, 18, 0.35D, 2.8D, 0.35D, 0.05D);
            VfxNetwork.forceParticles(level,
                    TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.28F, 0.06F, 22, -0.006F),
                    point.x, point.y + 1.2D, point.z, 4, 0.7D, 0.8D, 0.7D, 0.04D);
        }
        Vec3 soundPos = points.get(0);
        level.playSound(null, soundPos.x, soundPos.y, soundPos.z,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.4F);

        Set<UUID> alreadyHit = new HashSet<>();
        for (Vec3 point : points) {
            AABB area = new AABB(
                    point.x - STRIKE_HALF_WIDTH, point.y - 1.0D, point.z - STRIKE_HALF_WIDTH,
                    point.x + STRIKE_HALF_WIDTH, point.y + 6.0D, point.z + STRIKE_HALF_WIDTH);
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> isSoulAreaTarget(caster, e, primaryTarget))) {
                if (alreadyHit.add(entity.getUUID())) {
                    // 与 BOSS 一样使用无来源魔法伤害：不会反过来再次触发眠月魂灵，也不会误伤友军
                    entity.hurt(level.damageSources().magic(), STRIKE_DAMAGE);
                }
            }
        }
    }

    /**
     * 玩家月之雨的可命中目标：原始攻击目标 + 所有敌对生物（{@link Enemy}）。
     *
     * <p>不伤召唤者本人、同队队友、召唤者的宠物与友方恶魔蛾；也不会波及无关的玩家或被动生物。</p>
     */
    private static boolean isSoulAreaTarget(@Nullable Player caster, LivingEntity entity,
                                            @Nullable LivingEntity primaryTarget) {
        if (!entity.isAlive()) {
            return false;
        }
        if (caster != null) {
            if (entity == caster) {
                return false;
            }
            if (caster.isAlliedTo(entity)) {
                return false;
            }
            if (entity instanceof TamableAnimal tame && caster.getUUID().equals(tame.getOwnerUUID())) {
                return false;
            }
            if (entity instanceof DemonMothEntity moth && moth.isAllySummoned()
                    && caster.getUUID().equals(moth.getAllyOwnerUuid())) {
                return false;
            }
        }
        if (primaryTarget != null && entity == primaryTarget) {
            return true;
        }
        return entity instanceof Enemy;
    }
}
