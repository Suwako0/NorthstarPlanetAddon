package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.client.model.OrbitalFlareModel;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 轨道照明弹 GeckoLib 渲染器（含 {@link AutoGlowingGeoLayer} 独立发光层）。
 *
 * <p>模型按美术参考建模：4.5 格高（72 单位）、顶伞跨度 3.2 格（51.2 单位），
 * 含伞翼 / 吊索 / 护笼 / 磷光核 / 标敌透镜五段骨骼。</p>
 *
 * <ul>
 *   <li>{@code STATE_DESCENDING}：从部署点上方 +14 格旋转降落；</li>
 *   <li>{@code STATE_DEPLOYED}：轻微摇摆悬停。</li>
 * </ul>
 */
public class OrbitalFlareRenderer extends GeoEntityRenderer<OrbitalFlareEntity> {

    public OrbitalFlareRenderer(EntityRendererProvider.Context context) {
        super(context, new OrbitalFlareModel());
        this.shadowRadius = 0.0F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean shouldRender(OrbitalFlareEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        if (entity.getFlareState() == OrbitalFlareEntity.STATE_DESCENDING) {
            return true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void render(OrbitalFlareEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        if (entity.getFlareState() == OrbitalFlareEntity.STATE_DESCENDING) {
            float progress = Mth.clamp(
                    (entity.getClientDescendTicks() + partialTick)
                            / (float) OrbitalFlareEntity.DESCENDING_DURATION_TICKS, 0.0F, 1.0F);
            poseStack.translate(0.0D,
                    OrbitalFlareEntity.DESCEND_VISUAL_OFFSET * (1.0D - progress), 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(progress * 540.0F));
        } else {
            // 缓降悬停：轻微摇摆
            float t = entity.getStateTicks() + partialTick;
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(t * 0.07F) * 8.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.12F) * 3.5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(Mth.cos(t * 0.09F) * 2.5F));
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(OrbitalFlareEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
