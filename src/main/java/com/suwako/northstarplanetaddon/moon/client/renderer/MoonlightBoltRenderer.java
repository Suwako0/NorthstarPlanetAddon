package com.suwako.northstarplanetaddon.moon.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.moon.client.MoonDeerClientFx;
import com.suwako.northstarplanetaddon.moon.entity.MoonlightBoltEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 月光箭渲染器：以 {@code RenderType.lightning()} 绘制一颗飞驰的星月流星（白热四芒星核 + 淡蓝旋月光晕），
 * 配合粒子拖尾呈现梦幻星弹质感。
 */
public final class MoonlightBoltRenderer extends EntityRenderer<MoonlightBoltEntity> {

    public MoonlightBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(MoonlightBoltEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        float time = entity.tickCount + partialTick;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.6F);

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 18.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(time * 11.0F));
        Matrix4f m = poseStack.last().pose();

        // 外层淡蓝星芒光晕
        TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, 0.0F,
                0.38F * pulse, 0.11F * pulse, MoonDeerClientFx.COLOR_MOON_BLUE, 0.72F);
        // 内层纯白星核
        TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, 0.0F,
                0.24F * pulse, 0.07F * pulse, MoonDeerClientFx.COLOR_PURE_WHITE, 0.96F);
        // 环绕的微光弯月
        TechVfxRenderer.drawCrescentXY(m, vc, 0.0F, 0.0F, 0.0F,
                0.28F, 0.09F, time * 0.25F, 12, MoonDeerClientFx.COLOR_PALE_BLUE, 0.78F);

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(MoonlightBoltEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
