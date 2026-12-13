package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.suwako.northstarplanetaddon.mercury.client.model.ScorchSkinkModel;
import com.suwako.northstarplanetaddon.mercury.entity.ScorchSkinkEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 焦壳蜥渲染器。
 *
 * <p>模型按 1 单位 = 1/16 格制作，体长约 0.98 格，所以不额外缩放；阴影半径 0.3 格贴合它贴地的体型。
 * {@link AutoGlowingGeoLayer} 只点亮 {@code scorch_skink_glowmask.png} 里不透明的像素——也就是背甲
 * 裂缝与眼睛，身体其余部分保持哑光。</p>
 */
public class ScorchSkinkRenderer extends GeoEntityRenderer<ScorchSkinkEntity> {

    public ScorchSkinkRenderer(EntityRendererProvider.Context context) {
        super(context, new ScorchSkinkModel());
        this.shadowRadius = 0.3F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
