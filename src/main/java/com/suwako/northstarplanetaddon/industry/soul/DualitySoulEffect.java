package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.mercury.world.SunbathManager;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 双面魂灵：夜间提供饱和效果与额外 5 点护甲；日间攻击实体时在目标位置召唤
 * 雅努斯 BOSS 昼面同款【日冕光环】（范围场），每个玩家 20 秒至多触发一次。
 *
 * <ul>
 *   <li><b>夜间</b>：{@link SunbathManager#isDaytime} 为 false 且穿着双面魂灵时，
 *       刷新原版 {@link MobEffects#SATURATION}（与月面温泉同款 100 tick / 低于 49 续满），
 *       并给 {@link Attributes#ARMOR} 加一个 +5 的瞬时属性修饰符；天亮或卸下魂灵时都移除。</li>
 *   <li><b>日间【日冕光环】</b>：与 {@code JanusEntity.FieldGoal} 昼面完全相同：
 *       半径 6、持续 160 tick（8 秒）、每 40 tick（2 秒）一次 6 点无来源魔法伤害；
 *       起始冲击波 + 日冕法阵、每 40 tick 刷新法阵与冲击波、每 6 tick 沿 6 格边缘喷一圈火焰粒子。</li>
 *   <li><b>目标</b>：复用眠月魂灵的友军过滤——只打原始被攻击目标与 {@code Enemy}，
 *       不伤召唤者、队友、召唤者宠物与友方恶魔蛾；无来源魔法伤害不会反向触发魂灵。</li>
 *   <li><b>冷却</b>：每个玩家 400 tick（20 秒），只在日间真正召出光环时开始计时。</li>
 * </ul>
 */
public final class DualitySoulEffect {

    /** 日冕光环冷却：20 秒。 */
    public static final long CORONA_COOLDOWN_TICKS = 400L;
    /** 与 Janus 昼面日冕光环相同的半径 / 持续时间 / 脉冲间隔 / 单次伤害。 */
    public static final double CORONA_RADIUS = 6.0D;
    public static final int CORONA_DURATION_TICKS = 160;
    public static final int CORONA_PULSE_INTERVAL = 40;
    public static final float CORONA_DAMAGE = 6.0F;
    /** 夜间额外护甲：+5。 */
    public static final double NIGHT_ARMOR_BONUS = 5.0D;

    private static final int SATURATION_DURATION = 100;
    private static final int SATURATION_RENEW_BELOW = 49;
    private static final String TAG_SATURATION_GRANTED = "NSDualitySoulSaturationGranted";
    private static final ResourceLocation NIGHT_ARMOR_ID =
            IndustryModule.id("duality_soul_night_armor");
    private static final AttributeModifier NIGHT_ARMOR =
            new AttributeModifier(NIGHT_ARMOR_ID, NIGHT_ARMOR_BONUS,
                    AttributeModifier.Operation.ADD_VALUE);

    /** 上次触发日冕光环的服务器 tick（按玩家实例弱引用）。 */
    private static final Map<Player, Long> LAST_CORONA = new WeakHashMap<>();

    private DualitySoulEffect() {
    }

    public static boolean hasSoul(Player player) {
        return CosmicAlloySouls.wearsSoul(player, ModItems.DUALITY_SOUL.get());
    }

    public static boolean isNight(Player player) {
        return !SunbathManager.isDaytime(player.level());
    }

    /** 测试 / 诊断用：清空日冕光环冷却。 */
    public static void resetCooldowns() {
        LAST_CORONA.clear();
    }

    /**
     * 服务端玩家 tick：夜间维持饱和效果与 +2 护甲，白天或卸下魂灵时移除它们。
     */
    public static void onPlayerTick(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        boolean active = hasSoul(player) && isNight(player);
        CompoundTag data = player.getPersistentData();
        AttributeInstance armor = player.getAttribute(Attributes.ARMOR);

        if (active) {
            if (armor != null && !armor.hasModifier(NIGHT_ARMOR_ID)) {
                armor.addTransientModifier(NIGHT_ARMOR);
            }
            MobEffectInstance saturation = player.getEffect(MobEffects.SATURATION);
            if (saturation == null || saturation.getDuration() <= SATURATION_RENEW_BELOW) {
                // 与月面温泉同款：真正的原版饱和效果（会持续喂食并可见图标）
                player.addEffect(new MobEffectInstance(MobEffects.SATURATION,
                        SATURATION_DURATION, 0, true, true, true));
                data.putBoolean(TAG_SATURATION_GRANTED, true);
            }
        } else {
            if (armor != null && armor.hasModifier(NIGHT_ARMOR_ID)) {
                armor.removeModifier(NIGHT_ARMOR_ID);
            }
            // 只回收由双面魂灵授予的饱和；其他来源（例如温泉）的饱和不主动清掉。
            if (data.getBoolean(TAG_SATURATION_GRANTED)) {
                player.removeEffect(MobEffects.SATURATION);
                data.remove(TAG_SATURATION_GRANTED);
            }
        }
    }

    /**
     * 日间攻击实体后的入口（调用方已确认服务端 + 穿着带双面魂灵的宇宙合金装备）。
     *
     * @return 本次是否成功召唤了日冕光环
     */
    public static boolean onPlayerDealtDamage(ServerLevel level, Player caster, LivingEntity target) {
        if (!hasSoul(caster) || !SunbathManager.isDaytime(level)) {
            return false;
        }
        long now = level.getServer().getTickCount();
        Long last = LAST_CORONA.get(caster);
        if (last != null && now - last < CORONA_COOLDOWN_TICKS) {
            return false;
        }
        LAST_CORONA.put(caster, now);
        summonCoronaHalo(level, caster, target);
        return true;
    }

    /** 与 JanusEntity.FieldGoal 的昼面施放完全同款的范围场。 */
    private static void summonCoronaHalo(ServerLevel level, Player caster, LivingEntity target) {
        final UUID casterId = caster.getUUID();
        final UUID primaryTargetId = target.getUUID();
        final double x = target.getX();
        final double y = target.getY();
        final double z = target.getZ();

        // 起手：与 Janus FieldGoal.cast() 相同的施放音、冲击波与日冕法阵
        level.playSound(null, x, y, z, MNASounds.JANUS_CAST.get(),
                SoundSource.PLAYERS, 1.0F, 1.2F);
        VfxNetwork.shockwave(level, x, y + 0.10D, z,
                1.0F, 6.2F, 0.90F, 16,
                JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_CORE, 0.35F, 24.0F);
        VfxNetwork.solarSigil(level, x, y + 0.05D, z,
                6.0F, 0.0F, 46, JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_GOLD);

        // 每 6 tick 沿 6 格边缘喷一圈火焰粒子（同 BOSS onCastTick 的 elapsed % 6 == 0）
        for (int delay = 6; delay < CORONA_DURATION_TICKS; delay += 6) {
            final int elapsed = delay;
            SkillFx.schedule(level, delay, () -> emitCoronaRim(level, x, y, z, elapsed));
        }
        // 每 40 tick：刷新法阵 / 冲击波并结算 6 点范围魔法伤害（同 elapsed % 40 == 0）
        for (int delay = CORONA_PULSE_INTERVAL; delay <= CORONA_DURATION_TICKS;
             delay += CORONA_PULSE_INTERVAL) {
            final int elapsed = delay;
            SkillFx.schedule(level, delay,
                    () -> coronaPulse(level, casterId, primaryTargetId, x, y, z, elapsed));
        }
    }

    private static void emitCoronaRim(ServerLevel level, double x, double y, double z, int elapsed) {
        TechParticleOptions flame = TechParticleOptions.flame(
                JanusEntity.COLOR_SOLAR_CORE, JanusEntity.COLOR_SOLAR_FLAME,
                0.28F, 0.05F, 15, -0.015F);
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2.0D * i / 10.0D + elapsed * 0.08D;
            VfxNetwork.forceParticles(level, flame,
                    x + Math.cos(angle) * CORONA_RADIUS, y + 0.25D,
                    z + Math.sin(angle) * CORONA_RADIUS,
                    1, 0.18D, 0.18D, 0.18D, 0.02D);
        }
    }

    private static void coronaPulse(ServerLevel level, UUID casterId, UUID primaryTargetId,
                                    double x, double y, double z, int elapsed) {
        if (elapsed < CORONA_DURATION_TICKS) {
            VfxNetwork.solarSigil(level, x, y + 0.05D, z,
                    6.0F, 0.0F, 46, JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_GOLD);
        }
        VfxNetwork.shockwave(level, x, y + 0.12D, z,
                1.2F, 6.2F, 0.75F, 14,
                JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_CORE, 0.22F, 18.0F);

        Player caster = level.getPlayerByUUID(casterId);
        LivingEntity primary = level.getEntity(primaryTargetId) instanceof LivingEntity living
                ? living : null;
        AABB area = new AABB(x - CORONA_RADIUS, y - 1.5D, z - CORONA_RADIUS,
                x + CORONA_RADIUS, y + 5.5D, z + CORONA_RADIUS);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> isCoronaTarget(caster, e, primary, x, z))) {
            // 无来源魔法伤害：不会反过来再次触发其他魂灵，也不吃 BOSS 技能专属减伤
            entity.hurt(level.damageSources().magic(), CORONA_DAMAGE);
        }
    }

    private static boolean isCoronaTarget(@Nullable Player caster, LivingEntity entity,
                                           @Nullable LivingEntity primary, double centerX, double centerZ) {
        if (!SleepingMoonSoulEffect.isSoulAreaTarget(caster, entity, primary)) {
            return false;
        }
        double dx = entity.getX() - centerX;
        double dz = entity.getZ() - centerZ;
        return dx * dx + dz * dz <= CORONA_RADIUS * CORONA_RADIUS;
    }
}
