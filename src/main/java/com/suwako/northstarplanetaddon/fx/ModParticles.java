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

    /** 四芒星辉粒子（闪烁漂浮，适用于星辰/月华/梦幻风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> STAR_MOTE =
            PARTICLE_TYPES.register("star_mote", () -> new TechParticleType(true));

    /** 柔光弯月粒子（缓飘微摆，适用于月相/星月/梦境风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> CRESCENT_MOON =
            PARTICLE_TYPES.register("crescent_moon", () -> new TechParticleType(true));

    /** 机械奇幻旋转齿轮粒子（稳定自旋，适用于机械齿轮/钟表/奇幻工坊风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> CLOCKWORK_GEAR =
            PARTICLE_TYPES.register("clockwork_gear", () -> new TechParticleType(true));

    /** 六角冰晶雪花粒子（轻盈旋飘微闪，适用于霜雪/极寒/冰霜风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> SNOWFLAKE_CRYSTAL =
            PARTICLE_TYPES.register("snowflake_crystal", () -> new TechParticleType(true));

    /** 炽烈火焰火舌粒子（竖直跃动摇曳，适用于日冕/烈焰/熔核风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> FLAME_WISP =
            PARTICLE_TYPES.register("flame_wisp", () -> new TechParticleType(true));

    /** 高压工业蒸汽云团粒子（半透明柔边翻涌膨胀，适用于蒸汽喷发/液压排气/锻炉热雾）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> STEAM_PUFF =
            PARTICLE_TYPES.register("steam_puff", () -> new TechParticleType(true));

    /** 奇幻蓬松积云粒子（多瓣柔光云朵微摆飘浮，适用于云鲸/云海/天空奇幻风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> CLOUD_PUFF =
            PARTICLE_TYPES.register("cloud_puff", () -> new TechParticleType(true));

    /** 剧毒酸液液滴粒子（水滴高光形态，可滴落或飞溅，适用于酸潮/腐蚀/毒液风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> ACID_DROPLET =
            PARTICLE_TYPES.register("acid_droplet", () -> new TechParticleType(true));

    /** 沸腾酸液气泡粒子（中空高光毒泡，轻盈上浮微颤，适用于酸海沸腾/结茧发酵/毒囊风格）。 */
    public static final DeferredHolder<ParticleType<?>, TechParticleType> ACID_BUBBLE =
            PARTICLE_TYPES.register("acid_bubble", () -> new TechParticleType(true));

    private ModParticles() {
    }
}
