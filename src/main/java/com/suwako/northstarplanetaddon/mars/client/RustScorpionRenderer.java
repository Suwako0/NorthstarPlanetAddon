package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.mars.entity.RustScorpionEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 赤锈巨蝎渲染器。
 *
 * <p>模型按 1 单位 = 1/16 格制作（体长 43 px ≈ 2.7 格、最宽 28 px ≈ 1.75 格），不额外缩放；
 * 阴影半径 0.9 格贴合它低伏的体型（体型越大阴影越假，别照着体长给）。</p>
 *
 * <p>{@link AutoGlowingGeoLayer} 只点亮 {@code rust_scorpion_glowmask.png} 里不透明的像素 ——
 * 也就是六道甲缝与一对眼睛；甲壳其余部分保持哑光锈。</p>
 */
public class RustScorpionRenderer extends GeoEntityRenderer<RustScorpionEntity> {

    public RustScorpionRenderer(EntityRendererProvider.Context context) {
        super(context, new RustScorpionModel());
        this.shadowRadius = 0.9F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
