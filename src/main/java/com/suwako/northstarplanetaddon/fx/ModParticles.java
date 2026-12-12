package com.suwako.northstarplanetaddon.fx;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 公共科技风自定义粒子注册表（四星球通用）。
 */
public final class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, NorthstarPlanetAddon.MODID);

    /** 柔光能量球 / 等离子核心粒子。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> TECH_GLOW =
            PARTICLE_TYPES.register("tech_glow", () -> new TechParticleType(true));

    /** 锐利菱形电火花 / 焊接飞溅火花。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> TECH_SPARK =
            PARTICLE_TYPES.register("tech_spark", () -> new TechParticleType(true));

    /** 高压短促跳动电弧（4 帧动态贴图）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> TECH_ARC =
            PARTICLE_TYPES.register("tech_arc", () -> new TechParticleType(true));

    /** 分段式科技感脉冲光环粒子。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> TECH_RING =
            PARTICLE_TYPES.register("tech_ring", () -> new TechParticleType(true));

    private ModParticles() {
    }
}
