package com.suwako.northstarplanetaddon.fx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * 3D 科技风几何特效渲染器（纯客户端）。
 *
 * <p>使用原版 {@link RenderType#lightning()} 通道（无纹理、纯顶点色、叠加混合、无背面剔除、不写深度），
 * 兼顾原版、Embeddium 与 Iris 光影的稳定渲染表现。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class TechVfxRenderer {

    private static final double MAX_RENDER_DIST_SQR = 128.0D * 128.0D;

    private TechVfxRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        List<TechVfxManager.Instance> list = TechVfxManager.active();
        if (list.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());

        for (int i = 0; i < list.size(); i++) {
            TechVfxManager.Instance inst = list.get(i);
            double dx = inst.x - cam.x;
            double dy = inst.y - cam.y;
            double dz = inst.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQR) {
                continue;
            }
            float progress = Mth.clamp((inst.age + partialTick) / inst.duration, 0.0F, 1.0F);

            poseStack.pushPose();
            poseStack.translate(dx, dy, dz);
            switch (inst.kind) {
                case TARGET_BEACON -> renderTargetBeacon(poseStack, vc, inst, progress);
                case PLASMA_PILLAR -> renderPlasmaPillar(poseStack, vc, inst, progress);
                case SHOCKWAVE_RING -> renderShockwaveRing(poseStack, vc, inst, progress);
                case WARP_MATRIX -> renderWarpMatrix(poseStack, vc, inst, progress);
                case SLASH_ARC -> renderSlashArc(poseStack, vc, inst, progress);
                case SHIELD_RIPPLE -> renderShieldRipple(poseStack, vc, inst, progress);
                case ENERGY_BURST -> renderEnergyBurst(poseStack, vc, inst, progress);
                case LUNAR_SIGIL -> renderLunarSigil(poseStack, vc, inst, progress);
                case CELESTIAL_BURST -> renderCelestialBurst(poseStack, vc, inst, progress);
                case MOONBEAM_RAY -> renderMoonbeamRay(poseStack, vc, inst, progress);
            }
            poseStack.popPose();
        }

        buffers.endBatch(RenderType.lightning());
    }

    // ------------------------------------------------------------------ 1. 地面雷达锁定圈 + 轨道定位光束

    /**
     * paramA = 伤害半径（如 2.0）, paramB = 定位光束高度（如 18.0）
     */
    private static void renderTargetBeacon(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.5F, inst.paramA);
        float beamHeight = inst.paramB > 0.1F ? inst.paramB : 18.0F;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float pulse = 0.72F + 0.28F * Mth.sin(t * Mth.TWO_PI * 5.0F);
        float urgency = t > 0.75F ? 1.0F : 0.75F;
        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;

        Matrix4f m = ps.last().pose();

        // 外圈：严格匹配伤害半径的旋转分段扫描环
        float rotOuter = t * Mth.TWO_PI * 0.9F;
        drawSegmentedRing(m, vc, 0.07F, radius - 0.12F, radius, 12, 0.72F, rotOuter,
                primary, fadeIn * 0.85F * pulse);

        // 内圈：随前摇进度向圆心收紧的锁定倒计时环
        float innerR = Mth.lerp(t, radius * 0.92F, 0.14F);
        drawRing(m, vc, 0.09F, Math.max(0.02F, innerR - 0.09F), innerR, 32,
                accent, fadeIn * 0.9F);

        // 地面半透明警戒填充盘（临近引爆时亮度升高）
        drawRing(m, vc, 0.04F, 0.0F, radius * 0.96F, 24,
                primary, fadeIn * (0.12F + 0.22F * t * t));

        // 4 方向旋转瞄准十字刻度线
        float crossRot = -t * Mth.TWO_PI * 0.6F;
        for (int i = 0; i < 4; i++) {
            float ang = crossRot + i * Mth.HALF_PI;
            drawRadialBar(m, vc, 0.10F, radius * 0.35F, radius * 1.12F, 0.07F, ang,
                    accent, fadeIn * 0.85F * urgency);
        }

        // 垂直轨道定位激光（由宽淡收窄为炽亮细线）
        float beamR = Mth.lerp(t, 0.22F, 0.07F);
        drawCylinder(m, vc, 0.06F, beamHeight, beamR, 8, accent,
                fadeIn * (0.28F + 0.55F * t), fadeIn * 0.05F);
        drawCylinder(m, vc, 0.06F, beamHeight * 0.85F, beamR * 0.45F, 6, 0xFFFFFF,
                fadeIn * (0.35F + 0.55F * t), 0.0F);
    }

    // ------------------------------------------------------------------ 2. 高能轨道热熔光柱

    /**
     * paramA = 基础半径, paramB = 高度
     */
    private static void renderPlasmaPillar(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float baseR = Math.max(0.4F, inst.paramA);
        float height = inst.paramB > 0.1F ? inst.paramB : 15.0F;
        // 快速冲起 + 缓慢收束消散
        float env = t < 0.18F ? (t / 0.18F) : (1.0F - (t - 0.18F) / 0.82F);
        float easeEnv = env * env;
        float radius = baseR * (0.45F + 0.75F * Mth.sin(Mth.clamp(t * 2.2F, 0.0F, 1.0F) * Mth.HALF_PI))
                * (1.0F - 0.55F * t);

        Matrix4f m = ps.last().pose();

        // 外层等离子护套
        drawCylinder(m, vc, 0.0F, height, radius, 12, inst.secondaryColor,
                0.72F * easeEnv, 0.12F * easeEnv);
        // 内核白热光束
        drawCylinder(m, vc, 0.0F, height * 1.08F, radius * 0.48F, 8, inst.primaryColor,
                0.95F * easeEnv, 0.25F * easeEnv);

        // 地面爆裂光环
        float discR = baseR * (0.8F + 1.8F * (1.0F - (1.0F - t) * (1.0F - t)));
        drawRing(m, vc, 0.12F, Math.max(0.05F, discR - 0.45F), discR, 28,
                inst.secondaryColor, 0.85F * easeEnv);
        drawRing(m, vc, 0.16F, Math.max(0.02F, discR * 0.78F - 0.18F), discR * 0.78F, 24,
                inst.primaryColor, 0.90F * easeEnv);
    }

    // ------------------------------------------------------------------ 3. 贴地高速扩散冲击波

    /**
     * paramA = 起始半径, paramB = 目标半径, paramC = 波墙高度
     */
    private static void renderShockwaveRing(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float easeOut = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = Mth.lerp(easeOut, inst.paramA, inst.paramB);
        float wallH = inst.paramC > 0.05F ? inst.paramC : 0.75F;
        float alpha = (1.0F - t) * (1.0F - t * 0.4F);
        float bandWidth = Math.max(0.28F, (inst.paramB - inst.paramA) * 0.14F * (1.0F - t * 0.5F));

        Matrix4f m = ps.last().pose();

        // 主体水平光带
        drawRing(m, vc, 0.10F, Math.max(0.05F, r - bandWidth), r, 40,
                inst.primaryColor, alpha * 0.80F);
        // 前缘高亮核线
        drawRing(m, vc, 0.14F, Math.max(0.05F, r - bandWidth * 0.28F), r + 0.04F, 40,
                inst.secondaryColor, alpha * 0.95F);
        // 垂直冲击波薄壁
        drawCylinder(m, vc, 0.05F, wallH * (1.0F - t * 0.5F), r, 32,
                inst.primaryColor, alpha * 0.45F, 0.0F);
    }

    // ------------------------------------------------------------------ 4. 全息跃迁矩阵

    /**
     * paramA = 矩阵半径, paramB = 传送光柱高度
     */
    private static void renderWarpMatrix(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(1.0F, inst.paramA);
        float height = inst.paramB > 0.1F ? inst.paramB : 7.0F;
        float fadeIn = Mth.clamp(t * 4.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.72F ? Mth.clamp((1.0F - t) / 0.28F, 0.0F, 1.0F) : 1.0F;
        float alpha = fadeIn * fadeOut;

        Matrix4f m = ps.last().pose();

        // 外层顺时针八角科技环
        float rotA = t * Mth.TWO_PI * 0.75F;
        drawPolygonFrame(m, vc, 0.08F, radius, 0.14F, 8, rotA, inst.primaryColor, alpha * 0.90F);
        // 内层逆时针双正方形交错成八芒星矩阵
        float rotB = -t * Mth.TWO_PI * 1.15F;
        drawPolygonFrame(m, vc, 0.11F, radius * 0.76F, 0.11F, 4, rotB, inst.secondaryColor, alpha * 0.92F);
        drawPolygonFrame(m, vc, 0.11F, radius * 0.76F, 0.11F, 4, rotB + Mth.PI * 0.25F,
                inst.secondaryColor, alpha * 0.92F);

        // 上升的跃迁光环（2 层扫描高度）
        for (int k = 0; k < 2; k++) {
            float scanT = (t * 2.4F + k * 0.5F) % 1.0F;
            float scanY = 0.2F + scanT * height * 0.75F;
            float scanR = radius * (0.95F - scanT * 0.35F);
            drawSegmentedRing(m, vc, scanY, scanR - 0.08F, scanR, 8, 0.65F, rotA + k,
                    inst.secondaryColor, alpha * (1.0F - scanT) * 0.75F);
        }

        // 中央垂直光子传送柱
        float beamAlpha = alpha * (0.25F + 0.45F * Mth.sin(t * Mth.PI));
        drawCylinder(m, vc, 0.05F, height, radius * 0.42F, 8, inst.primaryColor, beamAlpha, 0.02F);
        drawCylinder(m, vc, 0.05F, height, radius * 0.18F, 6, 0xFFFFFF, beamAlpha * 0.85F, 0.0F);
    }

    // ------------------------------------------------------------------ 5. 等离子挥拳弧光

    /**
     * paramA = 实体朝向 Yaw（度）, paramB = 弧光半径, paramC = 张角（度）
     */
    private static void renderSlashArc(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float yawDeg = inst.paramA;
        float radius = Math.max(1.2F, inst.paramB);
        float arcDeg = inst.paramC > 10.0F ? inst.paramC : 135.0F;
        float alpha = (1.0F - t) * (1.0F - t * 0.3F);

        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        ps.mulPose(Axis.ZP.rotationDegrees(14.0F)); // 略微倾斜的力学挥拳平面

        Matrix4f m = ps.last().pose();
        int segs = 22;
        float halfSpan = (float) Math.toRadians(arcDeg * 0.5F);
        // 弧光在生命周期内向前推进并轻微外扩
        float sweepHead = Mth.lerp(Mth.clamp(t * 2.2F, 0.0F, 1.0F), -halfSpan, halfSpan);
        float sweepTail = Mth.lerp(Mth.clamp((t - 0.15F) / 0.85F, 0.0F, 1.0F), -halfSpan, halfSpan * 0.7F);
        float curR = radius * (0.92F + 0.25F * t);

        if (sweepHead <= sweepTail + 0.02F) {
            return;
        }

        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(f0, sweepTail, sweepHead);
            float a1 = Mth.lerp(f1, sweepTail, sweepHead);
            // 中间宽、两头尖的月牙形刀光
            float w0 = Mth.sin(f0 * Mth.PI) * 1.15F * (1.0F - t * 0.35F);
            float w1 = Mth.sin(f1 * Mth.PI) * 1.15F * (1.0F - t * 0.35F);

            // MC 实体 yaw=0 朝 +Z
            float s0 = Mth.sin(a0), c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1), c1 = Mth.cos(a1);

            // 外层等离子橙光
            putQuad(m, vc,
                    s0 * (curR - w0), 0.0F, c0 * (curR - w0),
                    s0 * curR, 0.0F, c0 * curR,
                    s1 * curR, 0.0F, c1 * curR,
                    s1 * (curR - w1), 0.0F, c1 * (curR - w1),
                    inst.primaryColor, alpha * 0.85F * Mth.sin(((f0 + f1) * 0.5F) * Mth.PI));

            // 前缘白热核心
            float cw0 = w0 * 0.32F;
            float cw1 = w1 * 0.32F;
            putQuad(m, vc,
                    s0 * (curR - cw0), 0.04F, c0 * (curR - cw0),
                    s0 * (curR + 0.06F), 0.04F, c0 * (curR + 0.06F),
                    s1 * (curR + 0.06F), 0.04F, c1 * (curR + 0.06F),
                    s1 * (curR - cw1), 0.04F, c1 * (curR - cw1),
                    inst.secondaryColor, alpha * 0.95F);
        }
    }

    // ------------------------------------------------------------------ 6. 护盾受击六边形力场波纹

    /**
     * paramA = 半径
     */
    private static void renderShieldRipple(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float r = inst.paramA * (0.35F + 0.95F * ease);
        float alpha = (1.0F - t) * (1.0F - t);

        Matrix4f m = ps.last().pose();
        // 水平六边形力场环
        drawPolygonFrame(m, vc, 0.0F, r, 0.14F * (1.0F - t * 0.5F), 6, t * 1.6F,
                inst.primaryColor, alpha * 0.92F);
        // 交叉倾斜双力场环，形成立体护盾脉冲感
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(62.0F));
        ps.mulPose(Axis.ZP.rotationDegrees(t * 90.0F));
        drawPolygonFrame(ps.last().pose(), vc, 0.0F, r * 0.88F, 0.10F, 6, 0.0F,
                inst.secondaryColor, alpha * 0.85F);
        ps.popPose();

        ps.pushPose();
        ps.mulPose(Axis.ZP.rotationDegrees(-62.0F));
        ps.mulPose(Axis.XP.rotationDegrees(-t * 90.0F));
        drawPolygonFrame(ps.last().pose(), vc, 0.0F, r * 0.88F, 0.10F, 6, 0.52F,
                inst.primaryColor, alpha * 0.78F);
        ps.popPose();
    }

    // ------------------------------------------------------------------ 7. 多轴陀螺能量爆发（转阶段 / 过载 / 自爆）

    /**
     * paramA = 爆发半径, paramB = 垂直光柱高度
     */
    private static void renderEnergyBurst(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = inst.paramA * (0.15F + 0.95F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.35F);

        // 3 个不同倾角高速旋转扩张的陀螺环
        for (int axis = 0; axis < 3; axis++) {
            ps.pushPose();
            ps.mulPose(Axis.XP.rotationDegrees(axis * 55.0F + t * 140.0F));
            ps.mulPose(Axis.YP.rotationDegrees(axis * 60.0F - t * 180.0F));
            Matrix4f m = ps.last().pose();
            int col = axis == 1 ? inst.secondaryColor : inst.primaryColor;
            drawSegmentedRing(m, vc, 0.0F, Math.max(0.08F, r - 0.32F), r, 10, 0.75F, t * 3.0F,
                    col, alpha * 0.90F);
            ps.popPose();
        }

        // 贯穿星核的垂直能量释放柱
        if (inst.paramB > 0.1F) {
            float beamR = Math.max(0.25F, inst.paramA * 0.18F * (1.0F - t * 0.75F));
            drawCylinder(ps.last().pose(), vc, -2.0F, inst.paramB, beamR, 10,
                    inst.secondaryColor, alpha * 0.85F, 0.05F);
            drawCylinder(ps.last().pose(), vc, -2.0F, inst.paramB, beamR * 0.45F, 8,
                    0xFFFFFF, alpha * 0.95F, 0.0F);
        }
    }

    // ------------------------------------------------------------------ 8. 星月法阵（地面六芒星 + 旋转弯月 + 漂浮星芒）

    /**
     * paramA = 法阵半径, paramB = 柔光月幕高度（<= 0.1 则不绘制垂直光幕）
     */
    private static void renderLunarSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.6F, inst.paramA);
        float veilHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 4.5F, 0.0F, 1.0F);
        float fadeOut = t > 0.82F ? Mth.clamp((1.0F - t) / 0.18F, 0.0F, 1.0F) : 1.0F;
        float pulse = 0.78F + 0.22F * Mth.sin(t * Mth.TWO_PI * 2.5F);
        float alpha = fadeIn * fadeOut;

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 外层双细环（银白外缘 + 淡蓝柔光内环）
        float outerW = Math.min(0.14F, Math.max(0.05F, radius * 0.045F));
        drawRing(m, vc, 0.06F, Math.max(0.04F, radius - outerW), radius, 40, accent, alpha * 0.88F * pulse);
        drawRing(m, vc, 0.07F, Math.max(0.03F, radius * 0.90F - outerW * 0.75F), radius * 0.90F, 36,
                primary, alpha * 0.72F);

        // 地面柔和月辉底盘
        drawRing(m, vc, 0.03F, 0.0F, radius * 0.92F, 32,
                primary, alpha * (0.07F + 0.11F * t));

        // 旋转六芒星（双反向正三角形交织）
        float starRot = t * Mth.TWO_PI * 0.35F;
        float triW = Math.min(0.12F, Math.max(0.045F, radius * 0.04F));
        drawPolygonFrame(m, vc, 0.08F, radius * 0.86F, triW, 3, starRot, primary, alpha * 0.82F);
        drawPolygonFrame(m, vc, 0.08F, radius * 0.86F, triW, 3, starRot + Mth.PI / 3.0F, accent, alpha * 0.76F);

        // 阵心缓旋柔光弯月（随倒计时向中心微微亮起）
        float crescentR = radius * 0.56F;
        float crescentThick = Math.max(0.12F, radius * 0.16F);
        float crescentRot = -t * Mth.TWO_PI * 0.55F;
        drawCrescentXZ(m, vc, 0.10F, crescentR, crescentThick, crescentRot, 20, accent, alpha * 0.92F * pulse);
        drawCrescentXZ(m, vc, 0.11F, crescentR * 1.03F, crescentThick * 1.28F, crescentRot, 20,
                primary, alpha * 0.36F);

        // 六芒星顶点漂浮的 6 颗闪烁四芒星
        float starSize = Mth.clamp(radius * 0.14F, 0.16F, 0.85F);
        for (int i = 0; i < 6; i++) {
            float ang = starRot + i * (Mth.TWO_PI / 6.0F);
            float sx = Mth.cos(ang) * radius * 0.86F;
            float sz = Mth.sin(ang) * radius * 0.86F;
            float sy = 0.22F + 0.24F * (0.5F + 0.5F * Mth.sin(t * Mth.TWO_PI * 2.0F + i * 1.05F));
            float twinkle = 0.60F + 0.40F * Mth.sin(t * Mth.TWO_PI * 4.0F + i * 1.7F);
            int col = (i % 2 == 0) ? accent : primary;
            drawStar3D(m, vc, sx, sy, sz, starSize * twinkle, starSize * 0.24F * twinkle,
                    col, alpha * 0.90F * twinkle);
        }

        // 可选：如月色洒下的柔和光幕
        if (veilHeight > 0.2F) {
            float curtainR = Mth.lerp(t, radius * 0.92F, radius * 0.72F);
            drawCylinder(m, vc, 0.04F, veilHeight, curtainR, 20, primary,
                    alpha * (0.14F + 0.14F * t), 0.0F);
            float coreBeamR = Mth.clamp(radius * 0.08F, 0.06F, 0.42F) * (0.6F + 0.6F * t);
            drawCylinder(m, vc, 0.05F, veilHeight * 1.1F, coreBeamR, 8, accent,
                    alpha * (0.20F + 0.38F * t), 0.0F);
        }
    }

    // ------------------------------------------------------------------ 9. 星月华爆（双月轮 + 升腾立体弯月 + 星芒绽放）

    /**
     * paramA = 爆发半径, paramB = 柔光月华光柱高度（<= 0.1 则无光柱）
     */
    private static void renderCelestialBurst(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(1.0F, inst.paramA);
        float pillarH = inst.paramB;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = maxR * (0.12F + 0.88F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.30F);

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 水平扩散星辉双月环
        float ringW = Math.max(0.18F, maxR * 0.09F * (1.0F - t * 0.45F));
        drawRing(baseM, vc, 0.12F, Math.max(0.05F, r - ringW), r, 40, accent, alpha * 0.82F);
        drawRing(baseM, vc, 0.16F, Math.max(0.04F, r * 0.86F - ringW * 0.42F), r * 0.86F, 36,
                primary, alpha * 0.92F);

        // 双柔和倾斜星轨光环（轻盈舒展的梦幻轨道）
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            float tilt = (i == 0 ? 28.0F : -28.0F);
            ps.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1.0F : -1.0F) * t * 110.0F + i * 75.0F));
            ps.mulPose(Axis.XP.rotationDegrees(tilt));
            Matrix4f om = ps.last().pose();
            float orbR = r * (0.78F - i * 0.12F);
            drawRing(om, vc, 0.0F, Math.max(0.05F, orbR - ringW * 0.45F), orbR, 32,
                    i == 0 ? primary : accent, alpha * 0.68F);
            ps.popPose();
        }

        // 中央升腾的立体柔光弯月徽记
        ps.pushPose();
        float moonY = 0.75F + Math.min(4.5F, maxR * 0.34F) * ease;
        float moonR = Mth.clamp(maxR * 0.28F, 0.55F, 2.8F) * (0.65F + 0.45F * ease);
        ps.translate(0.0F, moonY, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(t * 95.0F));
        Matrix4f mm = ps.last().pose();
        drawCrescentXY(mm, vc, 0.0F, 0.0F, 0.0F, moonR * 1.08F, moonR * 0.42F, 0.35F, 20, accent, alpha * 0.50F);
        drawCrescentXY(mm, vc, 0.0F, 0.0F, 0.0F, moonR, moonR * 0.32F, 0.35F, 20, primary, alpha * 0.95F);
        ps.popPose();

        // 8 颗向外螺旋绽放的四芒星
        float starScale = Mth.clamp(maxR * 0.11F, 0.18F, 0.78F) * (1.0F - t * 0.35F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + t * 1.4F;
            float dist = r * (0.55F + 0.38F * (i % 2));
            float sy = 0.45F + (0.9F + (i % 3) * 0.55F) * ease * Math.min(2.6F, maxR * 0.35F);
            int col = (i % 2 == 0) ? primary : accent;
            drawStar3D(baseM, vc, Mth.cos(ang) * dist, sy, Mth.sin(ang) * dist,
                    starScale, starScale * 0.25F, col, alpha * 0.92F);
        }

        // 可选：如月华倾泻的柔光光柱
        if (pillarH > 0.2F) {
            float env = t < 0.16F ? (t / 0.16F) : (1.0F - (t - 0.16F) / 0.84F);
            float easeEnv = env * env;
            float baseR = Mth.clamp(maxR * 0.22F, 0.35F, 2.2F) * (1.0F - 0.45F * t);
            drawCylinder(baseM, vc, 0.0F, pillarH, baseR * 1.45F, 14, accent, 0.42F * easeEnv, 0.04F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, pillarH * 1.06F, baseR * 0.65F, 10, primary, 0.88F * easeEnv, 0.14F * easeEnv);
        }
    }

    // ------------------------------------------------------------------ 10. 3D 月光射线

    /**
     * paramA/B/C = (endX - startX, endY - startY, endZ - startZ)
     */
    private static void renderMoonbeamRay(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA;
        float dy = inst.paramB;
        float dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.05F) {
            return;
        }
        float alpha = (1.0F - t * 0.82F);
        int coreCol = inst.primaryColor;
        int outerCol = inst.secondaryColor;

        // 将 +Y 轴对齐至光束方向向量
        float nx = dx / len;
        float ny = dy / len;
        float nz = dz / len;
        ps.pushPose();
        Quaternionf rot;
        if (ny < -0.9995F) {
            rot = new Quaternionf().rotationX(Mth.PI);
        } else {
            rot = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(nx, ny, nz));
        }
        ps.mulPose(rot);
        Matrix4f m = ps.last().pose();

        // 炽白细核 + 淡蓝梦幻外晕 + 柔和雾气外罩
        float coreR = 0.13F * (1.0F - 0.30F * t);
        float outerR = 0.34F * (1.0F - 0.22F * t);
        float mistR = 0.56F * (1.0F - 0.15F * t);
        drawCylinder(m, vc, 0.0F, len, mistR, 10, outerCol, alpha * 0.18F, alpha * 0.12F);
        drawCylinder(m, vc, 0.0F, len, outerR, 10, outerCol, alpha * 0.52F, alpha * 0.40F);
        drawCylinder(m, vc, 0.0F, len, coreR, 8, coreCol, alpha * 0.94F, alpha * 0.86F);

        // 沿光束滑行的细密星环
        int ringCount = Mth.clamp((int) (len / 4.5F), 2, 7);
        for (int i = 0; i < ringCount; i++) {
            float frac = ((i + 0.35F + t * 0.7F) / ringCount) % 1.0F;
            float ry = frac * len;
            float ringR = 0.42F + 0.16F * Mth.sin(frac * Mth.PI);
            drawRing(m, vc, ry, ringR - 0.06F, ringR, 16, coreCol, alpha * 0.65F);
        }

        // 起点与命中终点的立体四芒星芒
        drawStar3D(m, vc, 0.0F, 0.1F, 0.0F, 0.72F * (1.0F - 0.25F * t), 0.18F, coreCol, alpha * 0.95F);
        drawStar3D(m, vc, 0.0F, len, 0.0F, 1.05F * (1.0F - 0.20F * t), 0.26F, outerCol, alpha * 0.80F);
        drawStar3D(m, vc, 0.0F, len, 0.0F, 0.68F * (1.0F - 0.20F * t), 0.17F, coreCol, alpha * 0.95F);
        ps.popPose();
    }

    // ------------------------------------------------------------------ 公共星月几何绘制原语（可供实体渲染层复用）

    /** 在局部空间绘制一颗立体三轴四芒星（任意视角均呈锐利星芒）。 */
    public static void drawStar3D(Matrix4f m, VertexConsumer vc,
                                  float cx, float cy, float cz,
                                  float outerR, float innerR, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= 0.005F) {
            return;
        }
        // XY 平面双菱形
        putQuad(m, vc,
                cx, cy + outerR, cz,
                cx + innerR, cy, cz,
                cx, cy - outerR, cz,
                cx - innerR, cy, cz,
                rgb, alpha);
        putQuad(m, vc,
                cx + outerR, cy, cz,
                cx, cy + innerR, cz,
                cx - outerR, cy, cz,
                cx, cy - innerR, cz,
                rgb, alpha);
        // ZY 平面双菱形
        putQuad(m, vc,
                cx, cy + outerR, cz,
                cx, cy, cz + innerR,
                cx, cy - outerR, cz,
                cx, cy, cz - innerR,
                rgb, alpha);
        putQuad(m, vc,
                cx, cy, cz + outerR,
                cx, cy + innerR, cz,
                cx, cy, cz - outerR,
                cx, cy - innerR, cz,
                rgb, alpha);
        // XZ 水平平面双菱形
        putQuad(m, vc,
                cx + outerR, cy, cz,
                cx, cy, cz + innerR,
                cx - outerR, cy, cz,
                cx, cy, cz - innerR,
                rgb, alpha * 0.85F);
        putQuad(m, vc,
                cx, cy, cz + outerR,
                cx + innerR, cy, cz,
                cx, cy, cz - outerR,
                cx - innerR, cy, cz,
                rgb, alpha * 0.85F);
    }

    /** 在水平 XZ 平面绘制一轮优雅的弯月（两端自然收尖）。 */
    public static void drawCrescentXZ(Matrix4f m, VertexConsumer vc, float y,
                                      float outerR, float maxThickness, float rotOffset,
                                      int segs, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= 0.01F || maxThickness <= 0.005F) {
            return;
        }
        float halfArc = Mth.PI * 0.72F; // 约 260° 的优雅月弧
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float a0 = rotOffset + Mth.lerp(u0, -halfArc, halfArc);
            float a1 = rotOffset + Mth.lerp(u1, -halfArc, halfArc);
            float t0 = Mth.sin(u0 * Mth.PI);
            float t1 = Mth.sin(u1 * Mth.PI);
            float inR0 = Math.max(0.01F, outerR - maxThickness * t0 * (0.45F + 0.55F * t0));
            float inR1 = Math.max(0.01F, outerR - maxThickness * t1 * (0.45F + 0.55F * t1));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * inR0, y, s0 * inR0,
                    c0 * outerR, y, s0 * outerR,
                    c1 * outerR, y, s1 * outerR,
                    c1 * inR1, y, s1 * inR1,
                    rgb, alpha);
        }
    }

    /** 在垂直 XY 平面绘制一轮立体的弯月（两端自然收尖，可叠加旋转）。 */
    public static void drawCrescentXY(Matrix4f m, VertexConsumer vc,
                                      float cx, float cy, float cz,
                                      float outerR, float maxThickness, float rotZ,
                                      int segs, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= 0.01F || maxThickness <= 0.005F) {
            return;
        }
        float halfArc = Mth.PI * 0.72F;
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float a0 = rotZ + Mth.lerp(u0, -halfArc, halfArc);
            float a1 = rotZ + Mth.lerp(u1, -halfArc, halfArc);
            float t0 = Mth.sin(u0 * Mth.PI);
            float t1 = Mth.sin(u1 * Mth.PI);
            float inR0 = Math.max(0.01F, outerR - maxThickness * t0 * (0.45F + 0.55F * t0));
            float inR1 = Math.max(0.01F, outerR - maxThickness * t1 * (0.45F + 0.55F * t1));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx + c0 * inR0, cy + s0 * inR0, cz,
                    cx + c0 * outerR, cy + s0 * outerR, cz,
                    cx + c1 * outerR, cy + s1 * outerR, cz,
                    cx + c1 * inR1, cy + s1 * inR1, cz,
                    rgb, alpha);
        }
    }

    /** 在垂直 XY 平面绘制一轮柔光满月光环（可用于满月/月蚀冠冕）。 */
    public static void drawRingXY(Matrix4f m, VertexConsumer vc,
                                  float cx, float cy, float cz,
                                  float innerR, float outerR, int segs, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR) {
            return;
        }
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx + c0 * innerR, cy + s0 * innerR, cz,
                    cx + c0 * outerR, cy + s0 * outerR, cz,
                    cx + c1 * outerR, cy + s1 * outerR, cz,
                    cx + c1 * innerR, cy + s1 * innerR, cz,
                    rgb, alpha);
        }
    }

    // ------------------------------------------------------------------ 基础几何绘制工具

    private static void drawRing(Matrix4f m, VertexConsumer vc, float y,
                                 float innerR, float outerR, int segs, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR) {
            return;
        }
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * innerR, y, s0 * innerR,
                    c0 * outerR, y, s0 * outerR,
                    c1 * outerR, y, s1 * outerR,
                    c1 * innerR, y, s1 * innerR,
                    rgb, alpha);
        }
    }

    private static void drawSegmentedRing(Matrix4f m, VertexConsumer vc, float y,
                                          float innerR, float outerR, int segments, float fillRatio,
                                          float rotOffset, int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR) {
            return;
        }
        float step = Mth.TWO_PI / segments;
        float arc = step * fillRatio;
        int subSteps = 3;
        for (int i = 0; i < segments; i++) {
            float start = rotOffset + i * step;
            for (int s = 0; s < subSteps; s++) {
                float a0 = start + arc * (s / (float) subSteps);
                float a1 = start + arc * ((s + 1) / (float) subSteps);
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                putQuad(m, vc,
                        c0 * innerR, y, s0 * innerR,
                        c0 * outerR, y, s0 * outerR,
                        c1 * outerR, y, s1 * outerR,
                        c1 * innerR, y, s1 * innerR,
                        rgb, alpha);
            }
        }
    }

    private static void drawPolygonFrame(Matrix4f m, VertexConsumer vc, float y,
                                         float radius, float width, int sides, float rot,
                                         int rgb, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        float innerR = Math.max(0.02F, radius - width);
        for (int i = 0; i < sides; i++) {
            float a0 = rot + i * Mth.TWO_PI / sides;
            float a1 = rot + (i + 1) * Mth.TWO_PI / sides;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * innerR, y, s0 * innerR,
                    c0 * radius, y, s0 * radius,
                    c1 * radius, y, s1 * radius,
                    c1 * innerR, y, s1 * innerR,
                    rgb, alpha);
        }
    }

    private static void drawRadialBar(Matrix4f m, VertexConsumer vc, float y,
                                      float r0, float r1, float halfWidth, float angle,
                                      int rgb, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        float dx = Mth.cos(angle);
        float dz = Mth.sin(angle);
        float px = -dz * halfWidth;
        float pz = dx * halfWidth;
        putQuad(m, vc,
                dx * r0 - px, y, dz * r0 - pz,
                dx * r1 - px, y, dz * r1 - pz,
                dx * r1 + px, y, dz * r1 + pz,
                dx * r0 + px, y, dz * r0 + pz,
                rgb, alpha);
    }

    private static void drawCylinder(Matrix4f m, VertexConsumer vc, float yBottom, float height,
                                     float radius, int sides, int rgb, float alphaBottom, float alphaTop) {
        if ((alphaBottom <= 0.01F && alphaTop <= 0.01F) || radius <= 0.005F) {
            return;
        }
        float yTop = yBottom + height;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int aBot = Mth.clamp(Math.round(alphaBottom * 255.0F), 0, 255);
        int aTop = Mth.clamp(Math.round(alphaTop * 255.0F), 0, 255);

        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides;
            float a1 = (i + 1) * Mth.TWO_PI / sides;
            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;
            vc.addVertex(m, x0, yBottom, z0).setColor(r, g, b, aBot);
            vc.addVertex(m, x1, yBottom, z1).setColor(r, g, b, aBot);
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
}
