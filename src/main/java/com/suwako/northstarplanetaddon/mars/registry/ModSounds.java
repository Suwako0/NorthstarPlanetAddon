package com.suwako.northstarplanetaddon.mars.registry;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 火星模块自定义音效与 Boss 战斗 BGM 注册表。 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, MarsModule.NAMESPACE);

    /** 熔核巨像·阿瑞斯战斗 BGM（eruption，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_ARES_BGM =
            registerVariableRange("boss.ares.bgm");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerVariableRange(String path) {
        return SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(MarsModule.id(path)));
    }
}
