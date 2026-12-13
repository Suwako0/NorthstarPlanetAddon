package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.entity.IceGrubEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 冰壳尺蠖的 GeckoLib 模型（idle / crawl / buried / erupt / bite / dive）。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/ice_grub.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/ice_grub.geo.json} —— 13 根骨骼 / 108 个立方体 / 256×256 逐面 UV；</li>
 *   <li>{@code animations/entity/ice_grub.animation.json} —— 待机（五节核依次亮）/ 拱行 /
 *       雪下（整只下沉 5.6 px）/ 顶出 / 咬 / 钻入；</li>
 *   <li>{@code textures/entity/ice_grub.png} ＋ {@code ice_grub_glowmask.png}：后者只点亮五节蓝核，
 *       由 {@code AutoGlowingGeoLayer} 读取，白天也能看见雪面下透出的冷光。</li>
 * </ul>
 *
 * <p>覆写 {@link #getAnimation} 的原因同本模组其它 GeckoLib 实体：GeckoLib 的静态烘焙缓存可能扫不到
 * 本模组的动画文件，而父类实现查不到会先打调用栈再抛异常（渲染线程每帧一次）。这里走
 * {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class IceGrubModel extends GeoModel<IceGrubEntity> {

    private static final ResourceLocation MODEL = MarsModule.id("geo/entity/ice_grub.geo.json");
    private static final ResourceLocation TEXTURE = MarsModule.id("textures/entity/ice_grub.png");
    private static final ResourceLocation ANIMATIONS =
            MarsModule.id("animations/entity/ice_grub.animation.json");

    @Override
    public ResourceLocation getModelResource(IceGrubEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(IceGrubEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(IceGrubEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(IceGrubEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
