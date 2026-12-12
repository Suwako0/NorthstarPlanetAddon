package com.suwako.northstarplanetaddon.fx;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** 绑定自身类型的参数化科技风粒子类型。 */
public class TechParticleType extends ParticleType<TechParticleOptions> {

    private final MapCodec<TechParticleOptions> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, TechParticleOptions> streamCodec;

    public TechParticleType(boolean overrideLimiter) {
        super(overrideLimiter);
        this.codec = TechParticleOptions.codec(this);
        this.streamCodec = TechParticleOptions.streamCodec(this);
    }

    @Override
    public MapCodec<TechParticleOptions> codec() {
        return this.codec;
    }

    @Override
    public StreamCodec<? super RegistryFriendlyByteBuf, TechParticleOptions> streamCodec() {
        return this.streamCodec;
    }
}
