package com.suwako.northstarplanetaddon.venus.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * 金星 Boss 战斗循环 BGM 的客户端音频实例。
 *
 * <p>使用 {@link SoundSource#MUSIC}、{@code looping = true} 与 {@link Attenuation#NONE}，
 * 配合 {@code sounds.json} 中的 {@code "stream": true} 实现 OpenAL 零间隙流式无限循环，
 * 并支持进入战斗 1 秒平滑淡入与脱离/击杀 1.5 秒平滑淡出。</p>
 */
public final class VenusBossMusicInstance extends AbstractTickableSoundInstance {

    private static final float TARGET_VOLUME = 1.0F;
    private static final float FADE_IN_STEP = 1.0F / 20.0F;
    private static final float FADE_OUT_STEP = 1.0F / 30.0F;

    private final SoundEvent soundEvent;
    private boolean fadingOut;

    public VenusBossMusicInstance(SoundEvent soundEvent) {
        super(soundEvent, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.soundEvent = soundEvent;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.05F;
        this.pitch = 1.0F;
        this.x = 0.0D;
        this.y = 0.0D;
        this.z = 0.0D;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
    }

    public SoundEvent getSoundEvent() {
        return this.soundEvent;
    }

    public void beginFadeOut() {
        this.fadingOut = true;
    }

    public void cancelFadeOut() {
        this.fadingOut = false;
    }

    public boolean isFadingOut() {
        return this.fadingOut;
    }

    public void forceStop() {
        this.volume = 0.0F;
        this.stop();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (this.isStopped()) {
            return;
        }
        if (this.fadingOut) {
            this.volume = Math.max(0.0F, this.volume - FADE_OUT_STEP);
            if (this.volume <= 0.001F) {
                this.volume = 0.0F;
                this.stop();
            }
        } else if (this.volume < TARGET_VOLUME) {
            this.volume = Mth.clamp(this.volume + FADE_IN_STEP, 0.0F, TARGET_VOLUME);
        }
    }
}
