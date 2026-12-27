package com.suwako.northstarplanetaddon.mercury.registry;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sound events used by the solar storm and the Mercury bosses.
 * <p>
 * The storm's cues point at existing files inside Northstar's own resource pack, so the addon ships
 * no binary assets at all. The boss cues are registered here and mapped in {@code sounds.json} to
 * vanilla sound files as placeholders — when the real recordings arrive, only that JSON changes.
 */
public final class MNASounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, MercuryModule.NAMESPACE);

    /** The single call that opens a storm. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOLAR_STORM_WARNING =
            registerVariableRange("solar_storm_warning");
    /** The continuous wind layer played locally for the storm's full duration. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOLAR_STORM_WIND =
            registerVariableRange("solar_storm_wind");
    /** The burning whistle of a meteorite on its way down. */
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_FALLING = registerVariableRange("meteor_falling");
    /** The blast of a meteorite hitting the ground. */
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_IMPACT = registerVariableRange("meteor_impact");

    // ------------------------------------------------------------------ 墨丘利
    /** 入场：传送门升起 / 召唤完成。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_APPEAR = registerVariableRange("boss.mercurius.appear");
    /** 冲刺前摇（1.2 秒红线的同期声）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_WINDUP = registerVariableRange("boss.mercurius.windup");
    /** 冲刺位移开始。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_DASH = registerVariableRange("boss.mercurius.dash");
    /** 撞墙 / 撞锚钉硬直。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_STUN = registerVariableRange("boss.mercurius.stun");
    /** 窃取命中。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_STEAL = registerVariableRange("boss.mercurius.steal");
    /** 死亡。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_DEATH = registerVariableRange("boss.mercurius.death");
    /** 墨丘利战斗 BGM（AncientCivilization，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MERCURIUS_BGM = registerVariableRange("boss.mercurius.bgm");

    // ------------------------------------------------------------------ 雅努斯
    /** 入场。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_APPEAR = registerVariableRange("boss.janus.appear");
    /** 昼夜形态切换（双层音效的一层）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_SWITCH = registerVariableRange("boss.janus.switch");
    /** 技能出手（日冕 / 陨石 / 冰刺）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_CAST = registerVariableRange("boss.janus.cast");
    /** 破防：护甲裂开。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_CRACK = registerVariableRange("boss.janus.crack");
    /** 死亡。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_DEATH = registerVariableRange("boss.janus.death");
    /** 雅努斯战斗 BGM（SolarStorm，流式无缝循环）。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> JANUS_BGM = registerVariableRange("boss.janus.bgm");

    // ------------------------------------------------------------------ 灼阳鱼王
    /** 反射镜断光：风暴庇护被打断。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> SUNFISH_KING_BREAK =
            registerVariableRange("boss.sunfish_king.break");

    private MNASounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerVariableRange(String id) {
        return SOUND_EVENTS.register(id, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, id)));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }
}
