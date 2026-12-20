package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.industry.client.model.OrbitalPayloadDropModel;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 轨道支援载荷空投实体渲染器。
 *
 * <p>模型按三视图真实比例建模（1 单位 = 1/16 格）：集束温压弹 4.5 格、应急庇护舱 4 格、
 * 补给空投舱 3.5 格、气象干预弹 5.5 格、声呐勘探柱 4.5 格。下落态由本渲染器按
 * `dropHeight` 抬到高空并匀加速砸落（实体本体始终停在落点）。</p>
 *
 * <p>庇护舱落成后额外绘制持续可见的<b>半球形防护罩</b>：
 * 地面粗亮范围环（半径 = 实际庇护半径）+ 淡淡的地面填充盘 + 低矮围栏光墙 +
 * 半透明半球壳 + 4 条纬度环 + 12 条经线 + 自下而上循环扫描的亮环 + 罩顶光点。
 * 护罩半径来自实体同步数据（{@link OrbitalPayloadDropEntity#getShelterRadius()}），
 * 与服务端实际保护范围严格一致。</p>
 */
public class OrbitalPayloadDropRenderer extends GeoEntityRenderer<OrbitalPayloadDropEntity> {

    private static final int DOME_COLOR = 0x5CE6E0;
    private static final int DOME_ACCENT = 0x3BA6E8;
    private static final int DOME_HIGHLIGHT = 0xE8FFFF;

    public OrbitalPayloadDropRenderer(EntityRendererProvider.Context context) {
        super(context, new OrbitalPayloadDropModel());
        this.shadowRadius = 1.0F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean shouldRender(OrbitalPayloadDropEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        if (entity.getDropState() == OrbitalPayloadDropEntity.STATE_FALLING) {
            return true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void render(OrbitalPayloadDropEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        if (entity.getDropState() == OrbitalPayloadDropEntity.STATE_FALLING) {
            int fallTicks = Math.max(1, entity.getFallTicks());
            float progress = Mth.clamp((entity.getStateTicks() + partialTick) / (float) fallTicks, 0.0F, 1.0F);
            float yOffset = entity.getDropHeight() * (1.0F - progress * progress);
            poseStack.translate(0.0D, yOffset, 0.0D);
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();

        if (entity.getKind() == OrbitalPayloadDropEntity.Kind.SHELTER_POD && entity.isDeployed()) {
            renderShelterDome(entity, partialTick, poseStack, bufferSource);
        }
    }

    // ------------------------------------------------------------------ 庇护舱防护罩

    private static void renderShelterDome(OrbitalPayloadDropEntity entity, float partialTick,
                                          PoseStack poseStack, MultiBufferSource bufferSource) {
        float radius = Math.max(1.0F, entity.getShelterRadius());
        float height = radius; // 正半球
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f m = poseStack.last().pose();
        float time = entity.level() == null ? partialTick : entity.level().getGameTime() + partialTick;
        float pulse = 0.80F + 0.20F * Mth.sin(time * 0.10F);

        // 地面范围环：粗亮外环 + 白芯，一眼看出保护半径
        drawRing(m, vc, 0.03F, Math.max(0.1F, radius - 0.16F), radius, 40, DOME_COLOR, 0.90F * pulse);
        drawRing(m, vc, 0.04F, Math.max(0.1F, radius - 0.07F), radius - 0.02F, 40, DOME_HIGHLIGHT, 0.95F);
        // 地面范围淡填充盘
        drawRing(m, vc, 0.02F, 0.0F, radius * 0.995F, 40, DOME_ACCENT, 0.05F * pulse);
        // 低矮围栏光墙：从任意角度都能看出边界
        drawCylinder(m, vc, 0.03F, height * 0.16F, radius, 40, DOME_COLOR, 0.24F * pulse, 0.0F);
        // 半球壳半透明填充
        drawDomeShell(m, vc, radius, height, 40, 6, DOME_ACCENT, 0.075F * pulse);
        // 纬度环
        for (int k = 0; k < 4; k++) {
            float f = (k + 1) / 5.0F;
            float y = height * f;
            float ringRadius = radius * Mth.sqrt(Math.max(0.0F, 1.0F - f * f));
            drawRing(m, vc, y, Math.max(0.02F, ringRadius - 0.055F), ringRadius, 40, DOME_COLOR,
                    (0.65F - 0.07F * k) * pulse);
        }
        // 12 条经线
        for (int i = 0; i < 12; i++) {
            drawDomeMeridian(m, vc, radius, height, i * Mth.TWO_PI / 12.0F, 0.045F, DOME_COLOR, 0.42F * pulse);
        }
        // 自下而上循环扫描的亮环
        float scanF = ((time * 0.012F) % 1.0F) * 0.9F;
        float scanY = height * scanF;
        float scanRadius = radius * Mth.sqrt(Math.max(0.0F, 1.0F - scanF * scanF));
        drawRing(m, vc, scanY, Math.max(0.03F, scanRadius - 0.10F), scanRadius, 40, DOME_HIGHLIGHT,
                (1.0F - scanF) * 0.85F);
        // 罩顶光点
        drawRing(m, vc, height + 0.03F, 0.0F, 0.22F, 16, DOME_HIGHLIGHT, 0.90F);

        if (bufferSource instanceof MultiBufferSource.BufferSource batch) {
            batch.endBatch(RenderType.lightning());
        }
    }

    private static void drawDomeShell(Matrix4f m, VertexConsumer vc, float radius, float height,
                                      int segments, int rows, int rgb, float alpha) {
        for (int row = 0; row < rows; row++) {
            float f0 = row / (float) rows;
            float f1 = (row + 1) / (float) rows;
            float phi0 = f0 * Mth.HALF_PI;
            float phi1 = f1 * Mth.HALF_PI;
            float y0 = height * Mth.sin(phi0);
            float y1 = height * Mth.sin(phi1);
            float r0 = radius * Mth.cos(phi0);
            float r1 = radius * Mth.cos(phi1);
            for (int i = 0; i < segments; i++) {
                float a0 = i * Mth.TWO_PI / segments;
                float a1 = (i + 1) * Mth.TWO_PI / segments;
                float c0 = Mth.cos(a0);
                float s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1);
                float s1 = Mth.sin(a1);
                putQuad(m, vc,
                        c0 * r0, y0, s0 * r0,
                        c0 * r1, y1, s0 * r1,
                        c1 * r1, y1, s1 * r1,
                        c1 * r0, y0, s1 * r0,
                        rgb, alpha);
            }
        }
    }

    private static void drawDomeMeridian(Matrix4f m, VertexConsumer vc, float radius, float height,
                                         float azimuth, float halfWidth, int rgb, float alpha) {
        int steps = 6;
        float dirX = Mth.cos(azimuth);
        float dirZ = Mth.sin(azimuth);
        // 水平切向（与子午面垂直）：给细线一个宽度，任何角度看起来都不是零宽
        float tanX = -dirZ * halfWidth;
        float tanZ = dirX * halfWidth;
        for (int s = 0; s < steps; s++) {
            float phiA = (s / (float) steps) * Mth.HALF_PI;
            float phiB = ((s + 1) / (float) steps) * Mth.HALF_PI;
            float rA = radius * Mth.cos(phiA);
            float yA = height * Mth.sin(phiA);
            float rB = radius * Mth.cos(phiB);
            float yB = height * Mth.sin(phiB);
            putQuad(m, vc,
                    dirX * rA - tanX, yA, dirZ * rA - tanZ,
                    dirX * rA + tanX, yA, dirZ * rA + tanZ,
                    dirX * rB + tanX, yB, dirZ * rB + tanZ,
                    dirX * rB - tanX, yB, dirZ * rB - tanZ,
                    rgb, alpha);
        }
    }

    private static void drawRing(Matrix4f m, VertexConsumer vc, float y, float innerR, float outerR,
                                 int segments, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR) {
            return;
        }
        for (int i = 0; i < segments; i++) {
            float a0 = i * Mth.TWO_PI / segments;
            float a1 = (i + 1) * Mth.TWO_PI / segments;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * innerR, y, s0 * innerR,
                    c0 * outerR, y, s0 * outerR,
                    c1 * outerR, y, s1 * outerR,
                    c1 * innerR, y, s1 * innerR,
                    rgb, alpha);
        }
    }

    private static void drawCylinder(Matrix4f m, VertexConsumer vc, float yBottom, float height,
                                     float radius, int sides, int rgb, float alphaBottom, float alphaTop) {
        if ((alphaBottom <= 0.01F && alphaTop <= 0.01F) || radius <= 0.01F) {
            return;
        }
        float yTop = yBottom + height;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int aBottom = Mth.clamp(Math.round(alphaBottom * 255.0F), 0, 255);
        int aTop = Mth.clamp(Math.round(alphaTop * 255.0F), 0, 255);
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides;
            float a1 = (i + 1) * Mth.TWO_PI / sides;
            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;
            vc.addVertex(m, x0, yBottom, z0).setColor(r, g, b, aBottom);
            vc.addVertex(m, x1, yBottom, z1).setColor(r, g, b, aBottom);
            vc.addVertex(m, x1, yTop, z1).setColor(r, g, b, aTop);
            vc.addVertex(m, x0, yTop, z0).setColor(r, g, b, aTop);
        }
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
    public RenderType getRenderType(OrbitalPayloadDropEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
