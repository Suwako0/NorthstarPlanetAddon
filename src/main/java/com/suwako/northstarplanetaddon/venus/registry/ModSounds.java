package com.suwako.northstarplanetaddon.venus.registry;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 金星模块自定义音效与 Boss 战斗 BGM 注册表。 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, VenusModule.NAMESPACE);

    /** 云鲸涅斐勒战斗 BGM（The Whale Call，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_NEPHELE_BGM =
            registerVariableRange("boss.nephele.bgm");

    /** 赫菲斯托斯巨像战斗 BGM（Furnace Room Boss，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_HEPHAESTUS_BGM =
            registerVariableRange("boss.hephaestus.bgm");

    /** 启明星圣骸 · 阿佛洛狄忒战斗 BGM（TheFinalRitual，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_APHRODITE_BGM =
            registerVariableRange("boss.aphrodite.bgm");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerVariableRange(String path) {
        return SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(VenusModule.id(path)));
    }
}
