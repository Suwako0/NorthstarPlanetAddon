package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.FrostStalkerModel;
import com.suwako.northstarplanetaddon.venus.entity.FrostStalkerEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 霜甲潜行者渲染器。
 *
 * <p>模型 13.5 单位高（0.84 格）、1.75 格宽，与判定箱 1.75×0.95 对齐，不需要 {@code withScale}。
 * 阴影半径 0.7 贴合它扁平宽大的体型（照抄体长会得到一个假得离谱的大圆影）。</p>
 *
 * <p>{@link AutoGlowingGeoLayer} 只点亮 {@code frost_stalker_glowmask.png} 里不透明的像素 ——
 * 也就是两颗甲下小眼与四道甲缝；甲片其余部分保持哑光霜白。</p>
 */
public class FrostStalkerRenderer extends GeoEntityRenderer<FrostStalkerEntity> {

    public FrostStalkerRenderer(EntityRendererProvider.Context context) {
        super(context, new FrostStalkerModel());
        this.shadowRadius = 0.7F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(FrostStalkerEntity animatable, ResourceLocation texture,
                                    @Nullable net.minecraft.client.renderer.MultiBufferSource bufferSource,
                                    float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
