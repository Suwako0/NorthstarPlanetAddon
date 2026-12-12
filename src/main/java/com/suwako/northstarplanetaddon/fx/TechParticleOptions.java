package com.suwako.northstarplanetaddon.fx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 通用科技风自定义粒子参数（四星球 Boss 共用）。
 *
 * <p>支持在单次生成时指定起止 RGB 颜色、起止尺寸、存活 tick、重力与是否叠加发光（Additive）。</p>
 */
public record TechParticleOptions(
        ParticleType<TechParticleOptions> particleType,
        int startColor,
        int endColor,
        float startScale,
        float endScale,
        int lifetime,
        float gravity,
        boolean additive
) implements ParticleOptions {

    public static TechParticleOptions glow(int startColor, int endColor, float startScale, float endScale,
                                           int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.TECH_GLOW.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions glowTranslucent(int startColor, int endColor, float startScale, float endScale,
                                                      int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.TECH_GLOW.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, false);
    }

    public static TechParticleOptions spark(int startColor, int endColor, float startScale, float endScale,
                                            int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.TECH_SPARK.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions arc(int startColor, int endColor, float scale, int lifetime) {
        return new TechParticleOptions(ModParticles.TECH_ARC.get(),
                startColor, endColor, scale, scale * 1.15F, lifetime, 0.0F, true);
    }

    public static TechParticleOptions ring(int startColor, int endColor, float startScale, float endScale,
                                           int lifetime) {
        return new TechParticleOptions(ModParticles.TECH_RING.get(),
                startColor, endColor, startScale, endScale, lifetime, 0.0F, true);
    }

    public static TechParticleOptions star(int startColor, int endColor, float startScale, float endScale,
                                           int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.STAR_MOTE.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions crescent(int startColor, int endColor, float startScale, float endScale,
                                               int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.CRESCENT_MOON.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions gear(int startColor, int endColor, float startScale, float endScale,
                                           int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.CLOCKWORK_GEAR.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions snowflake(int startColor, int endColor, float startScale, float endScale,
                                                int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.SNOWFLAKE_CRYSTAL.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions flame(int startColor, int endColor, float startScale, float endScale,
                                            int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.FLAME_WISP.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions steam(int startColor, int endColor, float startScale, float endScale,
                                            int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.STEAM_PUFF.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, false);
    }

    public static TechParticleOptions cloud(int startColor, int endColor, float startScale, float endScale,
                                            int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.CLOUD_PUFF.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, false);
    }

    public static TechParticleOptions cloudGlow(int startColor, int endColor, float startScale, float endScale,
                                                int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.CLOUD_PUFF.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions acidDroplet(int startColor, int endColor, float startScale, float endScale,
                                                  int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.ACID_DROPLET.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions acidDropletTranslucent(int startColor, int endColor, float startScale, float endScale,
                                                             int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.ACID_DROPLET.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, false);
    }

    public static TechParticleOptions acidBubble(int startColor, int endColor, float startScale, float endScale,
                                                 int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.ACID_BUBBLE.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, true);
    }

    public static TechParticleOptions acidBubbleTranslucent(int startColor, int endColor, float startScale, float endScale,
                                                            int lifetime, float gravity) {
        return new TechParticleOptions(ModParticles.ACID_BUBBLE.get(),
                startColor, endColor, startScale, endScale, lifetime, gravity, false);
    }

    public static MapCodec<TechParticleOptions> codec(ParticleType<TechParticleOptions> type) {
        return RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("start_color").forGetter(TechParticleOptions::startColor),
                Codec.INT.fieldOf("end_color").forGetter(TechParticleOptions::endColor),
                Codec.FLOAT.fieldOf("start_scale").forGetter(TechParticleOptions::startScale),
                Codec.FLOAT.fieldOf("end_scale").forGetter(TechParticleOptions::endScale),
                Codec.INT.fieldOf("lifetime").forGetter(TechParticleOptions::lifetime),
                Codec.FLOAT.fieldOf("gravity").forGetter(TechParticleOptions::gravity),
                Codec.BOOL.fieldOf("additive").forGetter(TechParticleOptions::additive)
        ).apply(instance, (sc, ec, ss, es, life, grav, add) ->
                new TechParticleOptions(type, sc, ec, ss, es, life, grav, add)));
    }

    public static StreamCodec<RegistryFriendlyByteBuf, TechParticleOptions> streamCodec(
            ParticleType<TechParticleOptions> type) {
        return StreamCodec.of(
                (buf, opt) -> {
                    buf.writeInt(opt.startColor);
                    buf.writeInt(opt.endColor);
                    buf.writeFloat(opt.startScale);
                    buf.writeFloat(opt.endScale);
                    buf.writeVarInt(opt.lifetime);
                    buf.writeFloat(opt.gravity);
                    buf.writeBoolean(opt.additive);
                },
                buf -> new TechParticleOptions(
                        type,
                        buf.readInt(),
                        buf.readInt(),
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readVarInt(),
                        buf.readFloat(),
                        buf.readBoolean()
                )
        );
    }

    @Override
    public ParticleType<TechParticleOptions> getType() {
        return this.particleType;
    }
}
