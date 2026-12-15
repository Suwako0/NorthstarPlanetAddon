package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.industry.client.model.OrbitalSentryGunModel;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 轨道哨戒机枪 GeckoLib 渲染器（含 {@link AutoGlowingGeoLayer} 独立发光层）。
 *
 * <ul>
 *   <li>FALLING：按 {@code dropHeight * (1 - progress²)} 抬起模型；</li>
 *   <li>DEPLOYING / ACTIVE：模型动画播放 deploy / idle；</li>
 *   <li>瞄准：在 {@code preRender} 里用 {@code yaw} / {@code gun} 骨骼按同步的瞄准角旋转
 *       （yaw/gun 骨骼不打动画关键帧，避免动画覆写）；</li>
 *   <li>开火：{@code DATA_FIRE_FLASH_TICKS > 0} 时在枪口点画枪口焰，并沿瞄准方向画一条
 *       长度 {@code DATA_TRACER_LENGTH} 的曳光线（纯客户端表现，RenderType.lightning）。</li>
 * </ul>
 */
public class OrbitalSentryGunRenderer extends GeoEntityRenderer<OrbitalSentryGunEntity> {

    private static final int TRACER_COLOR = 0xFFE59E;
    private static final int TRACER_CORE = 0xFFFFFF;
    private static final int FLASH_COLOR = 0xFFF4D2;

    public OrbitalSentryGunRenderer(EntityRendererProvider.Context context) {
        super(context, new OrbitalSentryGunModel());
        this.shadowRadius = 0.7F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean shouldRender(OrbitalSentryGunEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        if (entity.getSentryState() == OrbitalSentryGunEntity.STATE_FALLING) {
            return true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void preRender(PoseStack poseStack, OrbitalSentryGunEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                          int colour) {
        // 瞄准骨骼：yaw 绕 Y，gun 绕 X（枪身俯仰）。rest 模型朝 -Z，GeoEntityRenderer 已按实体 yaw 旋转。
        model.getBone("yaw").ifPresent(bone -> {
            bone.setRotY((float) Math.toRadians(-animatable.getAimYaw()));
            bone.markRotationAsChanged();
        });
        model.getBone("gun").ifPresent(bone -> {
            bone.setRotX((float) Math.toRadians(-animatable.getAimPitch()));
            bone.markRotationAsChanged();
        });
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
    }

    @Override
    public void render(OrbitalSentryGunEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        if (entity.getSentryState() == OrbitalSentryGunEntity.STATE_FALLING) {
            int fallTicks = Math.max(1, entity.getFallTicks());
            float progress = Mth.clamp((entity.getStateTicks() + partialTick) / (float) fallTicks, 0.0F, 1.0F);
            float yOffset = entity.getDropHeight() * (1.0F - progress * progress);
            poseStack.translate(0.0D, yOffset, 0.0D);
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();

        if (entity.getFireFlashTicks() > 0) {
            renderMuzzleFlashAndTracer(entity, poseStack, bufferSource);
        }
    }

    /** 枪口焰（两片交叉亮片）+ 曳光线（两片互相垂直的细长亮带）。 */
    private static void renderMuzzleFlashAndTracer(OrbitalSentryGunEntity entity,
                                                   PoseStack poseStack, MultiBufferSource bufferSource) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f m = poseStack.last().pose();
        double yawRad = Math.toRadians(entity.getAimYaw());
        double pitchRad = Math.toRadians(entity.getAimPitch());
        double dx = -Math.sin(yawRad) * Math.cos(pitchRad);
        double dy = -Math.sin(pitchRad);
        double dz = Math.cos(yawRad) * Math.cos(pitchRad);
        double sx = 0.0D;
        double sy = OrbitalSentryGunEntity.MUZZLE_HEIGHT;
        double sz = 0.0D;
        float flash = Math.min(1.0F, entity.getFireFlashTicks() / 2.0F);

        // 枪口焰：两片交叉亮片（XY 平面 + ZY 平面）
        float fs = 0.16F * flash;
        float fxs = (float) sx;
        float fys = (float) sy;
        float fzs = (float) sz;
        putQuad(m, vc,
                fxs - fs, fys - fs, fzs, fxs + fs, fys - fs, fzs,
                fxs + fs, fys + fs, fzs, fxs - fs, fys + fs, fzs,
                FLASH_COLOR, 0.95F * flash);
        putQuad(m, vc,
                fxs, fys - fs, fzs - fs, fxs, fys - fs, fzs + fs,
                fxs, fys + fs, fzs + fs, fxs, fys + fs, fzs - fs,
                FLASH_COLOR, 0.95F * flash);

        // 曳光线：沿瞄准方向，用两个垂直偏移方向各画一条细长亮带
        float length = Math.max(0.5F, entity.getTracerLength());
        double ex = sx + dx * length;
        double ey = sy + dy * length;
        double ez = sz + dz * length;

        double ux = 0.0D;
        double uy = Math.abs(dy) > 0.95D ? 0.0D : 1.0D;
        double uz = 0.0D;
        if (Math.abs(dy) > 0.95D) {
            ux = 1.0D;
        }
        // right = normalize(cross(dir, up))
        double rx = dy * uz - dz * uy;
        double ry = dz * ux - dx * uz;
        double rz = dx * uy - dy * ux;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen > 1.0E-6D) {
            rx /= rLen;
            ry /= rLen;
            rz /= rLen;
        }
        // up2 = normalize(cross(right, dir))
        double vx = ry * dz - rz * dy;
        double vy = rz * dx - rx * dz;
        double vz = rx * dy - ry * dx;

        float width = 0.045F;
        drawTracerRibbon(m, vc, sx, sy, sz, ex, ey, ez, rx * width, ry * width, rz * width, TRACER_COLOR, 0.85F * flash);
        drawTracerRibbon(m, vc, sx, sy, sz, ex, ey, ez, vx * width, vy * width, vz * width, TRACER_COLOR, 0.85F * flash);
        drawTracerRibbon(m, vc, sx, sy, sz, ex, ey, ez, rx * width * 0.35D, ry * width * 0.35D, rz * width * 0.35D,
                TRACER_CORE, 0.95F * flash);

        if (bufferSource instanceof MultiBufferSource.BufferSource batch) {
            batch.endBatch(RenderType.lightning());
        }
    }

    private static void drawTracerRibbon(Matrix4f m, VertexConsumer vc,
                                         double sx, double sy, double sz,
                                         double ex, double ey, double ez,
                                         double ox, double oy, double oz,
                                         int rgb, float alpha) {
        putQuad(m, vc,
                (float) (sx - ox), (float) (sy - oy), (float) (sz - oz),
                (float) (sx + ox), (float) (sy + oy), (float) (sz + oz),
                (float) (ex + ox), (float) (ey + oy), (float) (ez + oz),
                (float) (ex - ox), (float) (ey - oy), (float) (ez - oz),
                rgb, alpha);
    }

    private static void putQuad(Matrix4f m, VertexConsumer vc,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        if (a <= 2) {
            return;
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }

    @Override
    public RenderType getRenderType(OrbitalSentryGunEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
