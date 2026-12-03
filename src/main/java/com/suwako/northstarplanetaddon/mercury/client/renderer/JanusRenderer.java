package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.client.model.JanusModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 雅努斯渲染器（GeckoLib）。
 *
 * <h2>昼夜两套配色，几何只有一套</h2>
 * <p>机械仲裁体只有一个正面（方碑头 + 单条眼缝），昼夜差别只在**贴图配色**：昼橙黄、夜冰蓝。
 * 早期双面石像那套「切形态转 180°」已经移除 —— 现在夜里也仍然正面朝前。</p>
 *
 * <h2>破防换贴图</h2>
 * <p>{@link JanusModel#getTextureResource} 按同步位在 {@code janus.png} / {@code janus_exposed.png}
 * 之间切换：破防期石壳冷裂、缝隙白热。</p>
 *
 * <h2>缩放</h2>
 * <p>模型按 2 倍尺度建（约 131 单位 ≈ 8.2 格），这里缩 0.5 → 4.1 格，与设计案的 2.2 × 4.0 判定箱对齐。</p>
 */
public class JanusRenderer extends GeoEntityRenderer<JanusEntity> {

    private static final float MODEL_SCALE = 0.5F;
    private static final float SHADOW_RADIUS = 1.15F;

    public JanusRenderer(EntityRendererProvider.Context context) {
        super(context, new JanusModel());
        this.shadowRadius = SHADOW_RADIUS;
    }

    @Override
    public RenderType getRenderType(JanusEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void preRender(PoseStack poseStack, JanusEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }
}
