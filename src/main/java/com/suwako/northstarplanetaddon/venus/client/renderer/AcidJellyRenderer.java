package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.AcidJellyModel;
import com.suwako.northstarplanetaddon.venus.entity.AcidJellyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 酸潮水母渲染器。
 *
 * <p>模型 32 单位高（2 格），{@code withScale(0.85)} 压到约 1.7 格，与 {@code sized(1.4, 1.75)} 的判定箱对齐。
 * {@link AutoGlowingGeoLayer} 读取 {@code acid_jelly_glowmask.png}，只让呼吸环、伞骨端头、触手节点与中枢核心发光，
 * 伞面金属保持哑光，夜里看到的是一圈漂浮的绿光而不是一颗发光土豆。</p>
 *
 * <p>伞盖是八边形斜切面、触手很细，必须 no-cull cutout，否则斜着看会缺面。</p>
 */
public class AcidJellyRenderer extends GeoEntityRenderer<AcidJellyEntity> {

    /** 模型 32 单位 × 0.85 ≈ 1.7 格，与判定箱 1.75 格对齐。 */
    private static final float MODEL_SCALE = 0.85F;

    public AcidJellyRenderer(EntityRendererProvider.Context context) {
        super(context, new AcidJellyModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.55F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(AcidJellyEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
