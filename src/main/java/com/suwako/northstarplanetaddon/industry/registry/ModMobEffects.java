package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.effect.MessengerShieldEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线状态效果（魂灵效果用）。 */
public final class ModMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, IndustryModule.NAMESPACE);

    /** 信使魂灵：防护罩持续期间玩家免疫任何伤害。 */
    public static final DeferredHolder<MobEffect, MobEffect> MESSENGER_SHIELD =
            MOB_EFFECTS.register("messenger_shield", MessengerShieldEffect::new);

    private ModMobEffects() {
    }
}
