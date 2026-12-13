package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.AcidJellyEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 酸潮水母的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/acid_jelly.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/acid_jelly.geo.json} —— 19 根骨骼 / 162 个方块 / 256×256 逐面 UV；
 *       八边形双层伞盖 + 发光呼吸环 + 八根伞骨 + 四条四节触手；</li>
 *   <li>{@code animations/entity/acid_jelly.animation.json} —— {@code idle}（3.2 s 悬浮呼吸）、
 *       {@code float}（1.5 s 推进，触手后拖）、{@code spray}（1.1 s 喷酸）、
 *       {@code hurt}（0.45 s）、{@code death}（1.4 s 崩解下坠）；</li>
 *   <li>{@code textures/entity/acid_jelly.png} + {@code acid_jelly_glowmask.png}
 *       （{@link software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer} 只点亮呼吸环、伞骨端头、
 *       触手节点与中枢核心）。</li>
 * </ul>
 *
 * <p>模型宽 26.8、高 32 模型单位（1 单位 = 1/16 格），渲染器按 0.85 缩放落到 1.4×1.7 格，
 * 与判定箱一致。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class AcidJellyModel extends GeoModel<AcidJellyEntity> {

    private static final ResourceLocation MODEL = VenusModule.id("geo/entity/acid_jelly.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/acid_jelly.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/acid_jelly.animation.json");

    @Override
    public ResourceLocation getModelResource(AcidJellyEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(AcidJellyEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(AcidJellyEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(AcidJellyEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
