package com.suwako.northstarplanetaddon.moon.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.entity.MoondustFireflyEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 月尘萤的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/moondust_firefly.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *     <li>{@code geo/entity/moondust_firefly.geo.json} —— 7 根骨骼 / 69 个方块 / 32×128 box UV；</li>
 *     <li>{@code animations/entity/moondust_firefly.animation.json} —— {@code idle}（折翅停落）与
 *         {@code fly}（0.5 s 振翅循环）；</li>
 *     <li>{@code textures/entity/moondust_firefly.png} + {@code moondust_firefly_glowmask.png}
 *         （由 {@link software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer} 读取，只点亮腹末三节与复眼）。</li>
 * </ul>
 *
 * <p>模型按 1 单位 = 1/16 格制作，体长约 0.64 格；渲染器以 0.55 缩放把它压到约 0.35 格，和
 * {@code sized(0.3, 0.35)} 的判定箱对齐。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class MoondustFireflyModel extends GeoModel<MoondustFireflyEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "geo/entity/moondust_firefly.geo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "textures/entity/moondust_firefly.png");
    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE,
                    "animations/entity/moondust_firefly.animation.json");

    @Override
    public ResourceLocation getModelResource(MoondustFireflyEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MoondustFireflyEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MoondustFireflyEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(MoondustFireflyEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
