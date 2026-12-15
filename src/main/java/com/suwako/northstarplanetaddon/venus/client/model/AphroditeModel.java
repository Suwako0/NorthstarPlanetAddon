package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 阿佛洛狄忒 · 硫之女王的 GeckoLib 模型（按三视图参考图重制）。
 *
 * <p>资源（Blockbench 工程只作制作期暂存，不入库）：
 * <ul>
 *   <li>{@code geo/entity/aphrodite.geo.json}（P1 蚀金星冕，3 对翼）
 *       / {@code aphrodite_p2.geo.json}（P2 反应釜涨潮，4 对翼）
 *       / {@code aphrodite_p3.geo.json}（P3 启明羽化星环，3 对翼 + 大金环）</li>
 *   <li>{@code textures/entity/aphrodite.png}（P1）/ {@code aphrodite_p2.png}（P2）
 *       / {@code aphrodite_p3.png}（P3），各自配一张 {@code *_glowmask.png}</li>
 *   <li>{@code animations/entity/aphrodite.animation.json} ——
 *       idle / float / acid_wave / acid_needle / fire_ring / shockwave /
 *       summon / phase_transition / death（三阶段共用，骨骼名与旧版保持一致）</li>
 * </ul>
 * 模型为 1 单位 = 1/16 格的原生比例，三阶段统一约 5.9 格高；P1/P2 为酸绿晶体，
 * P3 为青色晶体与金色星环。弱点（硫晶核 r=1.5、双酸囊 r=1.2）在模型上都有对应实体：
 * {@code sulfur_core} 骨与 {@code sac_left/right} 骨。</p>
 *
 * <h2>为什么要覆写 {@link #getAnimation}</h2>
 * <p>GeckoLib 的 {@code GeoModel#getAnimation} 只查静态烘焙缓存，查不到<b>先打印调用栈再抛异常</b>；
 * 整合包 / Connector 环境下这张缓存可能不含本模组条目，渲染线程每帧抛一次会刷出 GB 级日志。
 * 这里改用 {@link GeckoSelfLoad#resolve}：直接读缓存表，查不到就自读同一份动画文件，
 * 全程不触发那条会打日志的异常路径。</p>
 */
public class AphroditeModel extends GeoModel<AphroditeEntity> {

    private static final ResourceLocation MODEL_P1 = VenusModule.id("geo/entity/aphrodite.geo.json");
    private static final ResourceLocation MODEL_P2 = VenusModule.id("geo/entity/aphrodite_p2.geo.json");
    private static final ResourceLocation MODEL_P3 = VenusModule.id("geo/entity/aphrodite_p3.geo.json");
    private static final ResourceLocation TEXTURE_P1 = VenusModule.id("textures/entity/aphrodite.png");
    private static final ResourceLocation TEXTURE_P2 = VenusModule.id("textures/entity/aphrodite_p2.png");
    private static final ResourceLocation TEXTURE_P3 = VenusModule.id("textures/entity/aphrodite_p3.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/aphrodite.animation.json");


    @Override
    public ResourceLocation getModelResource(AphroditeEntity animatable) {
        return switch (animatable.getPhase()) {
            case 2 -> MODEL_P2;
            case 3 -> MODEL_P3;
            default -> MODEL_P1;
        };
    }

    @Override
    public ResourceLocation getTextureResource(AphroditeEntity animatable) {
        return switch (animatable.getPhase()) {
            case 2 -> TEXTURE_P2;
            case 3 -> TEXTURE_P3;
            default -> TEXTURE_P1;
        };
    }

    @Override
    public ResourceLocation getAnimationResource(AphroditeEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(AphroditeEntity animatable, String name) {
        // 直接读缓存表 + 自读兜底：不调用会打印调用栈的 super 实现
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }

}
