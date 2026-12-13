package com.suwako.northstarplanetaddon.moon.client.renderer;

import com.suwako.northstarplanetaddon.moon.client.model.MoondustFireflyModel;
import com.suwako.northstarplanetaddon.moon.entity.MoondustFireflyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 月尘萤渲染器。
 *
 * <p>0.55 缩放把模型从制作尺寸（体长约 0.64 格）压到约 0.35 格；阴影半径 0.12 格，和它落在花上的
 * 小影子一致。{@link AutoGlowingGeoLayer} 读取 {@code moondust_firefly_glowmask.png}，只让腹末三节
 * 与复眼自发光，身体其余部分保持哑光，因此夜里看到的是一粒移动的光点而不是整只发光的虫子。</p>
 *
 * <p>翅膀是薄片，必须用 no-cull cutout，否则从下方/侧面看会缺面。</p>
 */
public class MoondustFireflyRenderer extends GeoEntityRenderer<MoondustFireflyEntity> {

    /** 模型体长约 0.64 格 × 0.55 ≈ 0.35 格，与实体判定箱一致。 */
    private static final float MODEL_SCALE = 0.55F;

    public MoondustFireflyRenderer(EntityRendererProvider.Context context) {
        super(context, new MoondustFireflyModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.12F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(MoondustFireflyEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        // The wings are single-sided thin plates and the texture has transparent UV padding.
        return RenderType.entityCutoutNoCull(texture);
    }
}
