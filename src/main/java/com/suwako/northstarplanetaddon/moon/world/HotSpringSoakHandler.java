package com.suwako.northstarplanetaddon.moon.world;

import com.suwako.northstarplanetaddon.moon.registry.NMAFluidTypes;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Soaking in 温泉 grants 饱和 and 生命恢复 I as real, visible effects.
 * <p>
 * 饱和 is the vanilla Saturation effect rather than a silent refill of {@code FoodData}: it feeds
 * {@code amplifier + 1} hunger and twice that in saturation on every tick it is active, so the buff
 * icon stays on the screen and the food bar fills even from empty — which is the point of the pool.
 * 生命恢复 I is refreshed in the same way, and both lapse a few seconds after leaving the water.
 */
public final class HotSpringSoakHandler {

    /** Both effects are renewed on this cadence; the durations are what make them drop off. */
    private static final int CHECK_INTERVAL = 5;
    /**
     * Long enough that the effect actually reaches the tick on which vanilla's 生命恢复 heals.
     * <p>
     * {@code MobEffect#isDurationEffectTick} heals Regeneration I only when {@code duration % 50 == 0},
     * so the old 20-tick constant meant the duration counted 20…1 and never landed on 50 — the pool
     * gave out a Regeneration icon that could not heal. 100 ticks always crosses 50. This is the same
     * reason the renewal threshold below is 49: the effect is topped back up to 100 only after it has
     * passed 50, so every cycle heals exactly once.
     */
    private static final int EFFECT_DURATION = 100;
    /** Renew once less than half of {@link #EFFECT_DURATION} is left, i.e. after the 50-tick heal. */
    private static final int RENEW_BELOW = 49;
    private static final int REGENERATION_LEVEL = 0;
    private static final int SATURATION_LEVEL = 0;

    private HotSpringSoakHandler() {
    }

    /** Runs for every entity on the logical server; the fluid test itself is throttled. */
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()
                || entity.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        if (!entity.isInFluidType(NMAFluidTypes.HOT_SPRING.get())) {
            return;
        }

        refresh(entity, MobEffects.REGENERATION, REGENERATION_LEVEL);
        refresh(entity, MobEffects.SATURATION, SATURATION_LEVEL);
    }

    /**
     * Renews the effect only once its remaining time has fallen to {@link #RENEW_BELOW}, so standing
     * in a pool is not a steady stream of effect updates on the wire.
     */
    private static void refresh(LivingEntity entity, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance active = entity.getEffect(effect);
        if (active != null && active.getDuration() > RENEW_BELOW) {
            return;
        }
        entity.addEffect(new MobEffectInstance(effect, EFFECT_DURATION, amplifier, true, true, true));
    }
}
