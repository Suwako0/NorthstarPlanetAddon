package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.entity.ScorchSkinkEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 焦壳蜥的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/scorch_skink.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/scorch_skink.geo.json} —— 19 根骨骼 / 96 个方块 / 64×128 逐面 UV；</li>
 *   <li>{@code animations/entity/scorch_skink.animation.json} —— {@code idle} / {@code walk} /
 *       {@code bask} / {@code attack} / {@code burrow} / {@code emerge} / {@code death}；</li>
 *   <li>{@code textures/entity/scorch_skink.png} 与 {@code scorch_skink_bask.png}：
 *       晒背时裂缝温度升高，所以换一张更亮的贴图；两张各有自己的 {@code _glowmask}，
 *       由 {@link software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer} 读取。</li>
 * </ul>
 *
 * <p>覆写 {@link #getAnimation} 的原因同本模组其它 GeckoLib 实体：静态动画缓存可能扫不到本模组
 * 的文件，而父类实现查不到会先打调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class ScorchSkinkModel extends GeoModel<ScorchSkinkEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "geo/entity/scorch_skink.geo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "textures/entity/scorch_skink.png");
    private static final ResourceLocation TEXTURE_BASK =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "textures/entity/scorch_skink_bask.png");
    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE,
                    "animations/entity/scorch_skink.animation.json");

    @Override
    public ResourceLocation getModelResource(ScorchSkinkEntity animatable) {
        return MODEL;
    }

    /** Basking swaps to the hotter sheet; the glow layer follows it to {@code ..._bask_glowmask.png}. */
    @Override
    public ResourceLocation getTextureResource(ScorchSkinkEntity animatable) {
        return animatable.isBasking() ? TEXTURE_BASK : TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(ScorchSkinkEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(ScorchSkinkEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
