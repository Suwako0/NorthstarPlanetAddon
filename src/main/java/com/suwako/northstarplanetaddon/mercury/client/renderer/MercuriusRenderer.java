package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import com.suwako.northstarplanetaddon.mercury.client.model.MercuriusModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 墨丘利渲染器（GeckoLib）。
 *
 * <h2>缩放</h2>
 * <p>模型是按 2 倍尺度建的（gecko 里 1 单位 = 1/16 格，模型高 103.6 单位 ≈ 6.5 格），
 * 但设计案的碰撞箱是 1.6 × 3.2 格。这里在 {@link #preRender} 里统一缩 0.5：
 * 视觉高度 3.24 格，与判定箱对齐，脚底仍在 y=0（缩放以实体原点为轴，模型脚底就是原点）。</p>
 *
 * <h2>渲染类型</h2>
 * <p>贴图里有全透明的 UV 空隙（薄片方块用的 per-face UV），必须走 cutout，
 * 否则透明像素会被画成黑边。</p>
 */
public class MercuriusRenderer extends GeoEntityRenderer<MercuriusEntity> {

    /** gecko 单位 → 格：模型按 2 倍尺度建，这里缩回设计案的 3.2 格高。 */
    private static final float MODEL_SCALE = 0.5F;
    private static final float SHADOW_RADIUS = 0.95F;

    public MercuriusRenderer(EntityRendererProvider.Context context) {
        super(context, new MercuriusModel());
        this.shadowRadius = SHADOW_RADIUS;
    }

    @Override
    public RenderType getRenderType(MercuriusEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void preRender(PoseStack poseStack, MercuriusEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }
}
