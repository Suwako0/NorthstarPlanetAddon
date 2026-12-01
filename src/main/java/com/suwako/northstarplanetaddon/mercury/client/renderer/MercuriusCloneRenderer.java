package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusCloneEntity;
import com.suwako.northstarplanetaddon.mercury.client.model.MercuriusCloneModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 分身 / 残影渲染器：与真身完全同一套模型、贴图与缩放。
 *
 * <p>「分不出来」是设计需求，不是偷懒：玩家必须靠技能行为（谁在冲刺、谁在抬手）判断真身。</p>
 */
public class MercuriusCloneRenderer extends GeoEntityRenderer<MercuriusCloneEntity> {

    private static final float MODEL_SCALE = 0.5F;
    private static final float SHADOW_RADIUS = 0.9F;

    public MercuriusCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new MercuriusCloneModel());
        this.shadowRadius = SHADOW_RADIUS;
    }

    @Override
    public RenderType getRenderType(MercuriusCloneEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void preRender(PoseStack poseStack, MercuriusCloneEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }
}
