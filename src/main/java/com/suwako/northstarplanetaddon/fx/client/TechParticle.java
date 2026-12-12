package com.suwako.northstarplanetaddon.fx.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

/**
 * 通用全亮科技风粒子（支持 RGB 生命周期渐变、尺寸缓动、叠加发光 Additive 与多帧电弧）。
 */
public class TechParticle extends TextureSheetParticle {

    /** 叠加发光渲染类型（Additive Bloom）：用于高能等离子、电弧与扫描脉冲。 */
    @SuppressWarnings("deprecation")
    public static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textureManager) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public String toString() {
            return "NORTHSTAR_TECH_ADDITIVE";
        }
    };

    private final SpriteSet sprites;
    private final float startR, startG, startB;
    private final float endR, endG, endB;
    private final float startScale;
    private final float endScale;
    private final boolean additive;
    private final boolean animateSprites;
    private final float spinSpeed;
    private final boolean twinkle;
    private final float twinklePhase;

    protected TechParticle(ClientLevel level, double x, double y, double z,
                           double vx, double vy, double vz,
                           TechParticleOptions options, SpriteSet sprites,
                           boolean animateSprites, float spinSpeed) {
        this(level, x, y, z, vx, vy, vz, options, sprites, animateSprites, spinSpeed, false);
    }

    protected TechParticle(ClientLevel level, double x, double y, double z,
                           double vx, double vy, double vz,
                           TechParticleOptions options, SpriteSet sprites,
                           boolean animateSprites, float spinSpeed, boolean twinkle) {
        super(level, x, y, z, vx, vy, vz);
        this.sprites = sprites;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;

        this.startR = ((options.startColor() >> 16) & 0xFF) / 255.0F;
        this.startG = ((options.startColor() >> 8) & 0xFF) / 255.0F;
        this.startB = (options.startColor() & 0xFF) / 255.0F;
        this.endR = ((options.endColor() >> 16) & 0xFF) / 255.0F;
        this.endG = ((options.endColor() >> 8) & 0xFF) / 255.0F;
        this.endB = (options.endColor() & 0xFF) / 255.0F;

        this.startScale = Math.max(0.02F, options.startScale());
        this.endScale = Math.max(0.0F, options.endScale());
        this.lifetime = Math.max(2, options.lifetime());
        this.gravity = options.gravity();
        this.additive = options.additive();
        this.animateSprites = animateSprites;
        this.spinSpeed = spinSpeed;
        this.twinkle = twinkle;
        this.twinklePhase = level.random.nextFloat() * Mth.TWO_PI;

        this.friction = 0.94F;
        this.hasPhysics = false;

        this.roll = level.random.nextFloat() * Mth.TWO_PI;
        this.oRoll = this.roll;

        this.rCol = this.startR;
        this.gCol = this.startG;
        this.bCol = this.startB;
        this.quadSize = this.startScale;
        this.alpha = 0.95F;

        if (animateSprites) {
            this.setSpriteFromAge(sprites);
        } else {
            this.pickSprite(sprites);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.removed) {
            return;
        }
        float t = Mth.clamp((float) this.age / (float) this.lifetime, 0.0F, 1.0F);
        float easeOut = 1.0F - (1.0F - t) * (1.0F - t);

        this.rCol = Mth.lerp(easeOut, this.startR, this.endR);
        this.gCol = Mth.lerp(easeOut, this.startG, this.endG);
        this.bCol = Mth.lerp(easeOut, this.startB, this.endB);
        this.quadSize = Mth.lerp(easeOut, this.startScale, this.endScale);

        // 前 15% 淡入，后 35% 淡出；星尘粒子附加梦幻呼吸闪烁
        float baseAlpha;
        if (t < 0.15F) {
            baseAlpha = Mth.clamp(t / 0.15F, 0.0F, 1.0F);
        } else if (t > 0.65F) {
            baseAlpha = Mth.clamp((1.0F - t) / 0.35F, 0.0F, 1.0F);
        } else {
            baseAlpha = 1.0F;
        }
        if (this.twinkle) {
            float shimmer = 0.62F + 0.38F * Mth.sin(this.age * 0.55F + this.twinklePhase);
            this.alpha = baseAlpha * shimmer;
            this.quadSize *= (0.88F + 0.24F * shimmer);
        } else {
            this.alpha = baseAlpha;
        }

        this.oRoll = this.roll;
        this.roll += this.spinSpeed;

        if (this.animateSprites) {
            this.setSpriteFromAge(this.sprites);
        }
    }

    @Override
    public int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return this.additive ? ADDITIVE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class GlowProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public GlowProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            return new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, 0.04F);
        }
    }

    public static final class SparkProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public SparkProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.12F + level.random.nextFloat() * 0.16F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin);
            p.friction = 0.90F;
            return p;
        }
    }

    public static final class ArcProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public ArcProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, true, 0.08F);
            p.friction = 0.85F;
            return p;
        }
    }

    public static final class RingProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public RingProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, 0.15F);
            p.friction = 0.98F;
            return p;
        }
    }

    public static final class StarProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public StarProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.02F + level.random.nextFloat() * 0.04F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, true);
            p.friction = 0.95F;
            return p;
        }
    }

    public static final class CrescentProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public CrescentProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.015F + level.random.nextFloat() * 0.025F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, false);
            p.friction = 0.96F;
            p.roll = (level.random.nextFloat() - 0.5F) * 0.9F;
            p.oRoll = p.roll;
            return p;
        }
    }

    public static final class GearProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public GearProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.09F + level.random.nextFloat() * 0.11F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, false);
            p.friction = 0.95F;
            return p;
        }
    }

    public static final class SnowflakeProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public SnowflakeProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.035F + level.random.nextFloat() * 0.055F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, true);
            p.friction = 0.96F;
            return p;
        }
    }

    public static final class FlameProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public FlameProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            // 火焰粒子保持近似直立微摆（不 360° 狂转），配合轻微闪烁更像跃动火舌
            float sway = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.008F + level.random.nextFloat() * 0.014F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, sway, true);
            p.friction = 0.94F;
            p.roll = (level.random.nextFloat() - 0.5F) * 0.42F;
            p.oRoll = p.roll;
            return p;
        }
    }

    public static final class SteamProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public SteamProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.018F + level.random.nextFloat() * 0.028F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, false);
            p.friction = 0.96F;
            return p;
        }
    }

    public static final class CloudProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public CloudProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            // 奇幻云朵保持舒展直立微摇（不上下颠倒狂转），轻盈飘浮
            float sway = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.004F + level.random.nextFloat() * 0.007F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, sway, false);
            p.friction = 0.965F;
            p.roll = (level.random.nextFloat() - 0.5F) * 0.24F;
            p.oRoll = p.roll;
            return p;
        }
    }

    public static final class AcidDropletProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public AcidDropletProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            // 酸液液滴保持近似竖直微晃（像黏稠坠落或飞溅的酸珠，不 360° 狂转）
            float sway = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.008F + level.random.nextFloat() * 0.014F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, sway, false);
            p.friction = 0.94F;
            p.roll = (level.random.nextFloat() - 0.5F) * 0.36F;
            p.oRoll = p.roll;
            return p;
        }
    }

    public static final class AcidBubbleProvider implements ParticleProvider<TechParticleOptions> {
        private final SpriteSet sprites;

        public AcidBubbleProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Nullable
        @Override
        public Particle createParticle(TechParticleOptions options, ClientLevel level,
                                       double x, double y, double z, double vx, double vy, double vz) {
            // 沸腾酸液气泡轻盈慢旋并带微弱荧光闪烁，上浮膨胀感强
            float spin = (level.random.nextBoolean() ? 1.0F : -1.0F) * (0.012F + level.random.nextFloat() * 0.020F);
            TechParticle p = new TechParticle(level, x, y, z, vx, vy, vz, options, this.sprites, false, spin, true);
            p.friction = 0.96F;
            p.roll = (level.random.nextFloat() - 0.5F) * 0.40F;
            p.oRoll = p.roll;
            return p;
        }
    }
}
