package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
 * <h2>两面性：靠 yaw 180° 而不是两套模型</h2>
 * <p>同一块双面头石：正面熔金昼面、背面粉蓝夜面（贴图里左右两套颜色，UV 共用）。
 * 形态切换时把整只模型绕 Y 转 180° —— 玩家看到的就变成另一张脸，模型、贴图、动画都不用第二套。</p>
 *
 * <h2>破防换贴图</h2>
 * <p>{@link JanusModel#getTextureResource} 按同步位在 {@code janus.png} / {@code janus_exposed.png}
 * 之间切换：破防期石壳冷裂、缝隙白热。</p>
 *
 * <h2>缩放</h2>
 * <p>模型按 2 倍尺度建（约 129 单位 ≈ 8 格），这里缩 0.5 → 4.03 格，与设计案的 2.2 × 4.0 判定箱对齐。</p>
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
            if (!animatable.isDayFormSynced()) {
                // 夜面：把模型转过来，让粉蓝那张脸朝向观察者
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
        }
    }
}
