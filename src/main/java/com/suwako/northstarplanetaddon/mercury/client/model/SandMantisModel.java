package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.entity.SandMantisEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 伏沙石螂的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/sand_mantis.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/sand_mantis.geo.json} — 30 根骨骼 / 105 个方块 / 64×256 逐面 UV；</li>
 *   <li>{@code animations/entity/sand_mantis.animation.json} — {@code idle} / {@code walk} /
 *       {@code attack} / {@code burrow} / {@code emerge} / {@code death}；</li>
 *   <li>{@code textures/entity/sand_mantis.png}（沙色本体）与
 *       {@code sand_mantis_buried.png}（埋沙伪装：水星沙的蓝灰 + 金屑，只在背脊露出时使用）。</li>
 * </ul>
 *
 * <p>覆写 {@link #getAnimation} 的原因同本模组其它 GeckoLib 实体：静态动画缓存可能扫不到本模组的
 * 文件，而父类实现查不到会先打栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class SandMantisModel extends GeoModel<SandMantisEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "geo/entity/sand_mantis.geo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "textures/entity/sand_mantis.png");
    private static final ResourceLocation TEXTURE_BURIED =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "textures/entity/sand_mantis_buried.png");
    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE,
                    "animations/entity/sand_mantis.animation.json");

    @Override
    public ResourceLocation getModelResource(SandMantisEntity animatable) {
        return MODEL;
    }

    /** Buried swaps to the mercury-sand camouflage sheet. */
    @Override
    public ResourceLocation getTextureResource(SandMantisEntity animatable) {
        return animatable.isBuried() ? TEXTURE_BURIED : TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(SandMantisEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(SandMantisEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
