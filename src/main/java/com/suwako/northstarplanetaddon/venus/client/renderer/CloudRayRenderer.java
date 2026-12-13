package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.CloudRayModel;
import com.suwako.northstarplanetaddon.venus.entity.CloudRayEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 云帆鳐渲染器。
 *
 * <p>模型 74.4 × 9.2 × 63.95 模型单位（4.65 × 0.58 × 4.0 格），{@code withScale(0.5)} 压到
 * 约 2.33 × 0.29 × 2.0 格，与 {@code sized(2.0, 0.6)} 的判定箱对齐；阴影 0.55。
 * {@link AutoGlowingGeoLayer} 读取 {@code cloud_ray_glowmask.png}，只让前置舷窗、驾驶舱信标与
 * 两翼尖的航行灯发光——雾里先看到三颗青灯，再看到翼展。</p>
 *
 * <p>翼面是 0.16 格厚的薄板，斜看必须 no-cull cutout，否则背面会缺面。</p>
 */
public class CloudRayRenderer extends GeoEntityRenderer<CloudRayEntity> {

    /** 模型 74.4 单位 × 0.5 ≈ 2.33 格翼展，与判定箱 2.0 格对齐。 */
    private static final float MODEL_SCALE = 0.5F;

    public CloudRayRenderer(EntityRendererProvider.Context context) {
        super(context, new CloudRayModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.55F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(CloudRayEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
