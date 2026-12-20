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
                case CLOCKWORK_SIGIL -> renderClockworkSigil(poseStack, vc, inst, progress);
                case CLOCKWORK_BURST -> renderClockworkBurst(poseStack, vc, inst, progress);
                case DASH_TRAIL -> renderDashTrail(poseStack, vc, inst, progress);
                case FROST_SIGIL -> renderFrostSigil(poseStack, vc, inst, progress);
                case SOLAR_SIGIL -> renderSolarSigil(poseStack, vc, inst, progress);
                case ICE_SPIKE -> renderIceSpike(poseStack, vc, inst, progress);
                case DUAL_CONVERGENCE -> renderDualConvergence(poseStack, vc, inst, progress);
                case STEAM_GEYSER -> renderSteamGeyser(poseStack, vc, inst, progress);
                case FORGE_CRATER -> renderForgeCrater(poseStack, vc, inst, progress);
                case CLOUD_SIGIL -> renderCloudSigil(poseStack, vc, inst, progress);
                case CLOUD_BURST -> renderCloudBurst(poseStack, vc, inst, progress);
                case CLOUD_WAKE -> renderCloudWake(poseStack, vc, inst, progress);
                case CLOUD_GALE_ARC -> renderCloudGaleArc(poseStack, vc, inst, progress);
                case ACID_SIGIL -> renderAcidSigil(poseStack, vc, inst, progress);
                case ACID_WAVE_ARC -> renderAcidWaveArc(poseStack, vc, inst, progress);
                case ACID_NEEDLE_RAY -> renderAcidNeedleRay(poseStack, vc, inst, progress);
                case ACID_BURST -> renderAcidBurst(poseStack, vc, inst, progress);
                case PHOSPHOROS_CONE_TELEGRAPH -> renderPhosphorosConeTelegraph(poseStack, vc, inst, progress);
                case PHOSPHOROS_BEAM_TELEGRAPH -> renderPhosphorosBeamTelegraph(poseStack, vc, inst, progress);
                case PHOSPHOROS_STAR_LANCE -> renderPhosphorosStarLance(poseStack, vc, inst, progress);
                case PHOSPHOROS_ACID_POOL -> renderPhosphorosAcidPool(poseStack, vc, inst, progress);
                case PHOSPHOROS_ASTROLABE_DOMAIN -> renderPhosphorosAstrolabeDomain(poseStack, vc, inst, progress);
                case PHOSPHOROS_NOVA_FLARE -> renderPhosphorosNovaFlare(poseStack, vc, inst, progress);
                case THERMOBARIC_BLAST -> renderThermobaricBlast(poseStack, vc, inst, progress);
                case CLUSTER_SUBMUNITION -> renderClusterSubmunition(poseStack, vc, inst, progress);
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

    // ------------------------------------------------------------------ 11. 机械齿轮奇幻法阵

    /**
     * paramA = 法阵半径, paramB = 升腾齿轮光柱高度（<= 0.15 则只画地面齿轮钟盘）
     */
    private static void renderClockworkSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.75F, inst.paramA);
        float columnHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.80F ? Mth.clamp((1.0F - t) / 0.20F, 0.0F, 1.0F) : 1.0F;
        float pulse = 0.80F + 0.20F * Mth.sin(t * Mth.TWO_PI * 3.0F);
        float alpha = fadeIn * fadeOut;

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 地面温润鎏金底盘 + 外圈钟盘刻度环
        float dialW = Mth.clamp(radius * 0.045F, 0.05F, 0.14F);
        drawRing(m, vc, 0.03F, 0.0F, radius * 0.96F, 36, primary, alpha * (0.08F + 0.12F * t));
        drawRing(m, vc, 0.06F, Math.max(0.05F, radius - dialW), radius, 40, primary, alpha * 0.88F * pulse);
        drawRing(m, vc, 0.07F, Math.max(0.04F, radius * 0.88F - dialW * 0.65F), radius * 0.88F, 36,
                accent, alpha * 0.68F);

        // 12 方向钟表刻度线（3/6/9/12 点位加长高亮）
        for (int i = 0; i < 12; i++) {
            float ang = i * (Mth.TWO_PI / 12.0F);
            boolean major = (i % 3 == 0);
            float r0 = major ? radius * 0.78F : radius * 0.84F;
            float r1 = radius * 1.04F;
            drawRadialBar(m, vc, 0.08F, r0, r1, major ? 0.045F : 0.024F, ang,
                    major ? accent : primary, alpha * (major ? 0.92F : 0.68F));
        }

        // 2. 主大齿轮（顺时针加速旋转，模拟发条蓄能）
        float spin = (t + 0.55F * t * t) * Mth.TWO_PI * 0.65F;
        drawGearXZ(m, vc, 0.09F, radius * 0.56F, radius * 0.72F, radius * 0.12F,
                12, 6, spin, primary, alpha * 0.90F * pulse);

        // 3. 中心逆向啮合奥术齿轮
        drawGearXZ(m, vc, 0.11F, radius * 0.22F, radius * 0.36F, radius * 0.085F,
                8, 4, -spin * 1.5F, accent, alpha * 0.92F);

        // 4. 三枚外沿卫星小齿轮（围绕外圈啮合共转）
        float satOrbitR = radius * 0.62F;
        float satOuterR = radius * 0.18F;
        float satInnerR = radius * 0.10F;
        float satTooth = radius * 0.055F;
        for (int i = 0; i < 3; i++) {
            float orbitAng = spin * 0.45F + i * (Mth.TWO_PI / 3.0F);
            ps.pushPose();
            ps.translate(Mth.cos(orbitAng) * satOrbitR, 0.12F, Mth.sin(orbitAng) * satOrbitR);
            drawGearXZ(ps.last().pose(), vc, 0.0F, satInnerR, satOuterR, satTooth,
                    6, 3, -spin * 2.2F + i, (i == 0 ? accent : primary), alpha * 0.80F);
            ps.popPose();
        }

        // 5. 阵心白金光核
        drawStar3D(m, vc, 0.0F, 0.18F, 0.0F, radius * 0.18F * pulse, radius * 0.045F,
                0xFFF7D6, alpha * 0.88F);

        // 6. 可选：升腾的机械齿轮能量柱与扫描齿轮环
        if (columnHeight > 0.15F) {
            drawCylinder(m, vc, 0.04F, columnHeight, radius * 0.36F, 12, primary,
                    alpha * (0.20F + 0.25F * t), 0.0F);
            drawCylinder(m, vc, 0.04F, columnHeight * 1.05F, radius * 0.14F, 8, accent,
                    alpha * (0.30F + 0.35F * t), 0.0F);
            for (int k = 0; k < 2; k++) {
                float liftT = (t * 2.0F + k * 0.5F) % 1.0F;
                float ly = 0.25F + liftT * columnHeight * 0.82F;
                float lr = radius * (0.68F - liftT * 0.26F);
                drawGearXZ(m, vc, ly, lr * 0.78F, lr, lr * 0.15F, 10, 0,
                        (k == 0 ? 1.0F : -1.0F) * spin * 1.8F,
                        k == 0 ? primary : accent, alpha * (1.0F - liftT) * 0.72F);
            }
        }
    }

    // ------------------------------------------------------------------ 12. 机械齿轮爆发（冲刺起跳 / 崩齿撞墙 / 转阶段）

    /**
     * paramA = 爆发半径, paramB = 垂直释放光柱高度（<= 0.15 则无光柱）
     */
    private static void renderClockworkBurst(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(0.9F, inst.paramA);
        float pillarH = inst.paramB;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = maxR * (0.18F + 0.86F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.30F);

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 1. 贴地高速扩散的齿轮冲击环
        drawGearXZ(baseM, vc, 0.12F, r * 0.74F, r * 0.90F, r * 0.14F,
                12, 0, t * Mth.TWO_PI * 1.1F, primary, alpha * 0.88F);
        drawRing(baseM, vc, 0.15F, Math.max(0.05F, r * 0.92F - 0.16F), r * 0.98F, 36,
                accent, alpha * 0.92F);

        // 2. 双倾斜立体交叉齿轮（向四周炸开的钟表核心感）
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(0.0F, Math.min(1.4F, maxR * 0.28F), 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees(i * 90.0F + t * 110.0F));
            ps.mulPose(Axis.XP.rotationDegrees(i == 0 ? 34.0F : -34.0F));
            float gr = r * (0.66F - i * 0.10F);
            drawGearXY(ps.last().pose(), vc, 0.0F, 0.0F, 0.0F,
                    gr * 0.64F, gr * 0.84F, gr * 0.16F, 10, 5,
                    (i == 0 ? 1.0F : -1.0F) * t * Mth.TWO_PI * 1.4F,
                    i == 0 ? primary : accent, alpha * 0.82F);
            ps.popPose();
        }

        // 3. 6 道放射状钟针锐利光束
        float rayInner = r * 0.25F;
        float rayOuter = r * 1.18F;
        for (int i = 0; i < 6; i++) {
            float ang = i * (Mth.TWO_PI / 6.0F) + t * 0.55F;
            drawRadialBar(baseM, vc, 0.18F, rayInner, rayOuter, 0.06F * (1.0F - t * 0.5F),
                    ang, (i % 2 == 0) ? 0xFFF7D6 : accent, alpha * 0.85F);
        }

        // 4. 可选：过载垂直光柱
        if (pillarH > 0.15F) {
            float env = t < 0.18F ? (t / 0.18F) : (1.0F - (t - 0.18F) / 0.82F);
            float easeEnv = env * env;
            float beamR = Mth.clamp(maxR * 0.18F, 0.24F, 1.5F) * (1.0F - 0.5F * t);
            drawCylinder(baseM, vc, 0.0F, pillarH, beamR * 1.45F, 10, primary, 0.58F * easeEnv, 0.04F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, pillarH * 1.06F, beamR * 0.62F, 8, accent, 0.90F * easeEnv, 0.14F * easeEnv);
        }
    }

    // ------------------------------------------------------------------ 13. 3D 机械奇幻冲刺拖尾段

    /**
     * paramA/B/C = (endX - startX, endY - startY, endZ - startZ)
     *
     * <p>沿冲刺位移向量生成三层复合拖尾：白金流光十字核心带、双螺旋奥术飘带（呼应双蛇杖）
     * 与垂直于冲刺方向的自旋 3D 齿轮光环。</p>
     */
    private static void renderDashTrail(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA;
        float dy = inst.paramB;
        float dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.05F) {
            return;
        }
        float alpha = (1.0F - t) * (1.0F - t * 0.35F);
        if (alpha <= 0.015F) {
            return;
        }
        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;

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

        // 1. 十字交叉流光核心带（任意视角下均有饱满体积感，尾部渐窄）
        float outerW = (0.58F + 0.18F * t) * (1.0F - t * 0.55F);
        float coreW = outerW * 0.36F;
        float tailScale = 0.68F;
        // XY 平面
        putQuad(m, vc,
                -outerW * tailScale, 0.0F, 0.0F,
                outerW * tailScale, 0.0F, 0.0F,
                outerW, len, 0.0F,
                -outerW, len, 0.0F,
                primary, alpha * 0.44F);
        putQuad(m, vc,
                -coreW * tailScale, 0.0F, 0.0F,
                coreW * tailScale, 0.0F, 0.0F,
                coreW, len, 0.0F,
                -coreW, len, 0.0F,
                0xFFF7D6, alpha * 0.82F);
        // ZY 平面
        putQuad(m, vc,
                0.0F, 0.0F, -outerW * tailScale,
                0.0F, 0.0F, outerW * tailScale,
                0.0F, len, outerW,
                0.0F, len, -outerW,
                accent, alpha * 0.38F);
        putQuad(m, vc,
                0.0F, 0.0F, -coreW * tailScale,
                0.0F, 0.0F, coreW * tailScale,
                0.0F, len, coreW,
                0.0F, len, -coreW,
                0xFFF7D6, alpha * 0.78F);

        // 2. 双螺旋奥术拖尾飘带（鎏金 + 水银青双链缠绕冲刺轴）
        int helixSegs = 8;
        float helixR = (0.48F + 0.24F * t) * (1.0F - t * 0.32F);
        float ribbonHalfW = 0.13F * (1.0F - t * 0.45F);
        for (int strand = 0; strand < 2; strand++) {
            int col = (strand == 0) ? primary : accent;
            float basePhase = strand * Mth.PI + t * 5.2F;
            for (int i = 0; i < helixSegs; i++) {
                float u0 = i / (float) helixSegs;
                float u1 = (i + 1) / (float) helixSegs;
                float y0 = u0 * len;
                float y1 = u1 * len;
                float a0 = basePhase + u0 * Mth.PI * 1.45F;
                float a1 = basePhase + u1 * Mth.PI * 1.45F;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                float rIn = Math.max(0.05F, helixR - ribbonHalfW);
                float rOut = helixR + ribbonHalfW;
                putQuad(m, vc,
                        c0 * rIn, y0, s0 * rIn,
                        c0 * rOut, y0, s0 * rOut,
                        c1 * rOut, y1, s1 * rOut,
                        c1 * rIn, y1, s1 * rIn,
                        col, alpha * 0.72F);
            }
        }

        // 3. 沿冲刺路径绽放并旋转的垂直 3D 齿轮光环（XZ 平面即垂直于冲刺方向 +Y）
        int gearCount = len >= 1.1F ? 2 : 1;
        for (int g = 0; g < gearCount; g++) {
            float gy = (gearCount == 1) ? len * 0.5F : len * (0.28F + g * 0.48F);
            float expand = 0.62F + 0.72F * (1.0F - (1.0F - t) * (1.0F - t));
            float outerR = (g == 0 ? 0.82F : 0.64F) * expand;
            float innerR = outerR * 0.74F;
            float tooth = outerR * 0.19F;
            float spin = (g == 0 ? 1.0F : -1.0F) * (t * Mth.TWO_PI * 1.25F + g * 0.8F);
            int col = (g == 0) ? primary : accent;
            drawGearXZ(m, vc, gy, innerR, outerR, tooth, 8, 0, spin, col, alpha * 0.78F);
        }

        ps.popPose();
    }

    // ------------------------------------------------------------------ 14. 六角雪花冰阵（夜形态冻结领域 / 预警）

    /**
     * paramA = 冰阵半径, paramB = 寒雾冰幕高度（<= 0.15 则仅画地面雪花阵）
     */
    private static void renderFrostSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.75F, inst.paramA);
        float veilHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.80F ? Mth.clamp((1.0F - t) / 0.20F, 0.0F, 1.0F) : 1.0F;
        float pulse = 0.80F + 0.20F * Mth.sin(t * Mth.TWO_PI * 2.5F);
        float alpha = fadeIn * fadeOut;

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 地面霜寒底盘 + 双层冰晶外环
        float ringW = Mth.clamp(radius * 0.042F, 0.05F, 0.16F);
        drawRing(m, vc, 0.03F, 0.0F, radius * 0.96F, 36, primary, alpha * (0.07F + 0.10F * t));
        drawRing(m, vc, 0.06F, Math.max(0.05F, radius - ringW), radius, 42, primary, alpha * 0.86F * pulse);
        drawRing(m, vc, 0.07F, Math.max(0.04F, radius * 0.91F - ringW * 0.65F), radius * 0.91F, 36,
                accent, alpha * 0.72F);

        // 2. 外圈旋转六边形冰晶结界框
        float rotOuter = t * Mth.TWO_PI * 0.22F;
        float hexW = Mth.clamp(radius * 0.035F, 0.04F, 0.13F);
        drawPolygonFrame(m, vc, 0.08F, radius * 0.89F, hexW, 6, rotOuter, primary, alpha * 0.76F);

        // 3. 主六角树枝状晶雪（缓旋）+ 阵心反向精巧雪花核
        drawSnowflakeXZ(m, vc, 0.095F, radius * 0.86F, rotOuter, primary, alpha * 0.88F * pulse);
        drawSnowflakeXZ(m, vc, 0.115F, radius * 0.44F, -rotOuter * 1.65F + Mth.PI / 6.0F,
                accent, alpha * 0.92F);

        // 4. 六枚雪花尖端漂浮的冰晶四芒星
        float starSize = Mth.clamp(radius * 0.095F, 0.14F, 0.58F);
        for (int i = 0; i < 6; i++) {
            float ang = rotOuter + i * (Mth.TWO_PI / 6.0F);
            float sx = Mth.cos(ang) * radius * 0.87F;
            float sz = Mth.sin(ang) * radius * 0.87F;
            float sy = 0.24F + 0.22F * (0.5F + 0.5F * Mth.sin(t * Mth.TWO_PI * 2.0F + i * 1.05F));
            float twinkle = 0.65F + 0.35F * Mth.sin(t * Mth.TWO_PI * 4.0F + i * 1.6F);
            drawStar3D(m, vc, sx, sy, sz, starSize * twinkle, starSize * 0.24F * twinkle,
                    (i % 2 == 0) ? accent : primary, alpha * 0.88F * twinkle);
        }

        // 5. 可选：寒雾冰幕与升腾雪环
        if (veilHeight > 0.15F) {
            float curtainR = Mth.lerp(t, radius * 0.96F, radius * 0.86F);
            drawCylinder(m, vc, 0.04F, veilHeight, curtainR, 24, primary,
                    alpha * (0.14F + 0.12F * t), 0.0F);
            for (int k = 0; k < 2; k++) {
                float liftT = (t * 1.8F + k * 0.5F) % 1.0F;
                float ly = 0.25F + liftT * veilHeight * 0.78F;
                float lr = radius * (0.72F - liftT * 0.24F);
                drawPolygonFrame(m, vc, ly, lr, hexW * 0.85F, 6,
                        (k == 0 ? 1.0F : -1.0F) * rotOuter * 2.2F,
                        k == 0 ? accent : primary, alpha * (1.0F - liftT) * 0.68F);
            }
        }
    }

    // ------------------------------------------------------------------ 15. 烈焰日冕法阵（昼形态日冕光环 / 陨石预警 / 太阳风暴）

    /**
     * paramA = 日冕半径, paramB = 烈焰光柱高度（<= 0.15 则仅画地面日冕火阵）
     */
    private static void renderSolarSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.75F, inst.paramA);
        float flameHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 5.5F, 0.0F, 1.0F);
        float fadeOut = t > 0.82F ? Mth.clamp((1.0F - t) / 0.18F, 0.0F, 1.0F) : 1.0F;
        float flicker = 0.82F + 0.18F * Mth.sin(t * Mth.TWO_PI * 5.0F);
        float alpha = fadeIn * fadeOut;

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 地面炽热熔金底盘 + 烈焰双外环
        float ringW = Mth.clamp(radius * 0.048F, 0.06F, 0.18F);
        drawRing(m, vc, 0.03F, 0.0F, radius * 0.94F, 36, primary, alpha * (0.10F + 0.16F * t * t));
        drawRing(m, vc, 0.06F, Math.max(0.05F, radius - ringW), radius, 40, primary, alpha * 0.90F * flicker);
        drawRing(m, vc, 0.075F, Math.max(0.04F, radius * 0.86F - ringW * 0.65F), radius * 0.86F, 36,
                accent, alpha * 0.82F);

        // 2. 旋转十二芒日冕火焰轮（外延日珥火舌）
        float spin = t * Mth.TWO_PI * 0.36F;
        drawSolarCoronaXZ(m, vc, 0.095F, radius * 0.78F, radius * 1.12F, 12, spin,
                primary, accent, alpha * 0.90F * flicker);

        // 3. 阵心逆向旋转八芒日轮印（双交错正方形）
        float innerW = Mth.clamp(radius * 0.038F, 0.045F, 0.14F);
        drawPolygonFrame(m, vc, 0.11F, radius * 0.56F, innerW, 4, -spin * 1.4F, accent, alpha * 0.85F);
        drawPolygonFrame(m, vc, 0.11F, radius * 0.56F, innerW, 4, -spin * 1.4F + Mth.PI * 0.25F,
                primary, alpha * 0.82F);

        // 4. 沿日冕外环跃动的 6 簇立体 3D 烈焰火舌
        float tongueH = Mth.clamp(radius * 0.38F, 0.55F, 2.2F);
        float tongueW = Mth.clamp(radius * 0.11F, 0.16F, 0.62F);
        for (int i = 0; i < 6; i++) {
            float ang = spin * 0.85F + i * (Mth.TWO_PI / 6.0F);
            float fx = Mth.cos(ang) * radius * 0.88F;
            float fz = Mth.sin(ang) * radius * 0.88F;
            float wave = 0.72F + 0.34F * Mth.sin(t * Mth.TWO_PI * 4.0F + i * 1.25F);
            drawVerticalFlameTongue(m, vc, fx, 0.06F, fz, tongueW, tongueH * wave,
                    primary, accent, alpha * 0.78F);
        }

        // 5. 可选：冲天日冕烈焰柱与升腾火环
        if (flameHeight > 0.15F) {
            float beamR = Mth.lerp(t, radius * 0.26F, radius * 0.12F);
            drawCylinder(m, vc, 0.05F, flameHeight, beamR * 1.35F, 12, primary,
                    alpha * (0.28F + 0.44F * t), alpha * 0.04F);
            drawCylinder(m, vc, 0.05F, flameHeight * 0.92F, beamR * 0.58F, 8, accent,
                    alpha * (0.42F + 0.48F * t), 0.0F);
            for (int k = 0; k < 2; k++) {
                float liftT = (t * 2.2F + k * 0.5F) % 1.0F;
                float ly = 0.20F + liftT * Math.min(flameHeight * 0.65F, 7.5F);
                float lr = radius * (0.85F - liftT * 0.42F);
                drawSegmentedRing(m, vc, ly, Math.max(0.05F, lr - 0.12F), lr, 10, 0.68F,
                        spin * 2.0F + k * 1.4F, k == 0 ? accent : primary, alpha * (1.0F - liftT) * 0.75F);
            }
        }
    }

    // ------------------------------------------------------------------ 16. 3D 冰晶尖刺破土（夜形态冰刺突袭）

    /**
     * paramA = 底座半径（如 0.78）, paramB = 冰刺高度（如 2.4）
     */
    private static void renderIceSpike(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float baseR = Math.max(0.32F, inst.paramA);
        float maxH = inst.paramB > 0.2F ? inst.paramB : 2.4F;
        // 前 18% 急速破土刺出，随后晶莹定格并碎裂消散
        float thrust = Mth.clamp(t / 0.18F, 0.0F, 1.0F);
        float easeThrust = 1.0F - (1.0F - thrust) * (1.0F - thrust) * (1.0F - thrust);
        float fadeOut = t > 0.58F ? Mth.clamp((1.0F - t) / 0.42F, 0.0F, 1.0F) : 1.0F;
        float alpha = (0.35F + 0.65F * thrust) * fadeOut;

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        float curH = maxH * easeThrust;
        float curR = baseR * (0.65F + 0.35F * easeThrust) * (1.0F - 0.22F * Math.max(0.0F, t - 0.5F));

        // 1. 地面爆发雪花裂环
        float snowR = baseR * (1.15F + 0.95F * easeThrust);
        drawSnowflakeXZ(m, vc, 0.06F, snowR, t * 0.9F, primary, alpha * 0.82F);
        drawRing(m, vc, 0.09F, Math.max(0.04F, snowR * 0.85F - 0.12F), snowR * 0.95F, 24,
                accent, alpha * 0.72F);

        // 2. 主体六棱冰晶尖刺（外层冰青晶壳 + 内层霜白晶核）
        drawCrystalSpire(m, vc, 0.0F, curH, curR * 0.56F, 6, 0.25F, primary, alpha * 0.84F, alpha * 0.95F);
        drawCrystalSpire(m, vc, 0.0F, curH * 1.04F, curR * 0.28F, 6, 0.25F + Mth.PI / 6.0F,
                accent, alpha * 0.95F, alpha);

        // 3. 三根斜向破土的侧翼碎冰晶簇
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            float yaw = i * 120.0F + 22.0F;
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.translate(baseR * 0.32F, 0.0F, 0.0F);
            ps.mulPose(Axis.ZP.rotationDegrees(-26.0F));
            Matrix4f sm = ps.last().pose();
            float sideH = curH * (0.48F + 0.08F * (i % 2));
            float sideR = curR * 0.28F;
            drawCrystalSpire(sm, vc, 0.0F, sideH, sideR, 5, i * 0.6F, primary, alpha * 0.76F, alpha * 0.90F);
            drawCrystalSpire(sm, vc, 0.0F, sideH * 0.96F, sideR * 0.45F, 5, i * 0.6F, accent, alpha * 0.88F, alpha * 0.95F);
            ps.popPose();
        }

        // 4. 冰刺尖端寒芒星闪
        drawStar3D(m, vc, 0.0F, curH, 0.0F, baseR * 0.55F * easeThrust, baseR * 0.14F,
                accent, alpha * 0.95F);
    }

    // ------------------------------------------------------------------ 17. 冰火交织双面共鸣爆发（形态切换 / 破防 / 闪现 / 死亡）

    /**
     * paramA = 爆发半径, paramB = 垂直双螺旋光柱高度（<= 0.15 则不画光柱）
     * primaryColor = 烈焰色（昼）, secondaryColor = 霜雪色（夜）
     */
    private static void renderDualConvergence(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(1.2F, inst.paramA);
        float pillarH = inst.paramB;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = maxR * (0.16F + 0.88F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.28F);

        int fireCol = inst.primaryColor;
        int frostCol = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 1. 地面双向交织阵：顺时针烈焰日冕 × 逆时针六角雪花
        float rot = t * Mth.TWO_PI * 0.72F;
        drawSolarCoronaXZ(baseM, vc, 0.10F, r * 0.72F, r * 1.06F, 12, rot,
                fireCol, 0xFFF3C4, alpha * 0.86F);
        drawSnowflakeXZ(baseM, vc, 0.13F, r * 0.92F, -rot * 1.15F, frostCol, alpha * 0.90F);

        // 2. 双倾斜交叉立体环（火之日冕环 × 冰之晶雪环，如浑天仪般冰火缠绕）
        ps.pushPose();
        ps.translate(0.0F, Math.min(2.2F, maxR * 0.32F), 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(t * 135.0F));
        ps.mulPose(Axis.XP.rotationDegrees(42.0F));
        drawSolarCoronaXY(ps.last().pose(), vc, 0.0F, 0.0F, 0.0F,
                r * 0.56F, r * 0.76F, 12, t * 2.4F, fireCol, 0xFFF3C4, alpha * 0.84F);
        ps.popPose();

        ps.pushPose();
        ps.translate(0.0F, Math.min(2.2F, maxR * 0.32F), 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(-t * 135.0F + 90.0F));
        ps.mulPose(Axis.XP.rotationDegrees(-42.0F));
        drawSnowflakeXY(ps.last().pose(), vc, 0.0F, 0.0F, 0.0F,
                r * 0.72F, -t * 2.2F, frostCol, alpha * 0.86F);
        ps.popPose();

        // 3. 冰火双螺旋升腾光带（火链与冰链交缠直冲天际）
        float helixH = pillarH > 0.15F ? Math.min(pillarH * 0.85F, 12.0F) : Math.max(3.2F, maxR * 0.85F);
        float helixR = Mth.clamp(maxR * 0.24F, 0.55F, 2.2F) * (1.0F - 0.35F * t);
        float ribbonW = Mth.clamp(maxR * 0.055F, 0.10F, 0.32F) * (1.0F - 0.40F * t);
        int segs = 14;
        for (int strand = 0; strand < 2; strand++) {
            int col = (strand == 0) ? fireCol : frostCol;
            float basePhase = strand * Mth.PI + t * Mth.TWO_PI * 1.4F;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float y0 = 0.15F + u0 * helixH * ease;
                float y1 = 0.15F + u1 * helixH * ease;
                float a0 = basePhase + u0 * Mth.TWO_PI * 1.6F;
                float a1 = basePhase + u1 * Mth.TWO_PI * 1.6F;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                float rIn = Math.max(0.08F, helixR - ribbonW);
                float rOut = helixR + ribbonW;
                putQuad(baseM, vc,
                        c0 * rIn, y0, s0 * rIn,
                        c0 * rOut, y0, s0 * rOut,
                        c1 * rOut, y1, s1 * rOut,
                        c1 * rIn, y1, s1 * rIn,
                        col, alpha * (1.0F - u0 * 0.55F) * 0.82F);
            }
        }

        // 4. 可选：中央冰火共鸣能量柱
        if (pillarH > 0.15F) {
            float env = t < 0.16F ? (t / 0.16F) : (1.0F - (t - 0.16F) / 0.84F);
            float easeEnv = env * env;
            float beamR = Mth.clamp(maxR * 0.16F, 0.24F, 1.4F) * (1.0F - 0.48F * t);
            drawCylinder(baseM, vc, 0.0F, pillarH, beamR * 1.48F, 12, fireCol, 0.52F * easeEnv, 0.04F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, pillarH * 1.05F, beamR * 0.86F, 10, frostCol, 0.72F * easeEnv, 0.10F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, pillarH * 1.08F, beamR * 0.36F, 8, 0xFFFFFF, 0.92F * easeEnv, 0.16F * easeEnv);
        }
    }

    // ------------------------------------------------------------------ 18. 3D 高压蒸汽喷柱（蒸汽喷发 / 锅炉泄压）

    /**
     * paramA = 喷口半径（如 1.35）, paramB = 蒸汽柱高度（如 9.5）
     * primaryColor = 蒸汽主色, secondaryColor = 机械阀口/压力环辅助色
     */
    private static void renderSteamGeyser(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float baseR = Math.max(0.45F, inst.paramA);
        float maxH = inst.paramB > 0.5F ? inst.paramB : 8.5F;
        // 前 15% 高压急喷冲顶，中段稳态狂喷，末段 32% 平滑泄压消散
        float thrust = Mth.clamp(t / 0.15F, 0.0F, 1.0F);
        float easeThrust = 1.0F - (1.0F - thrust) * (1.0F - thrust) * (1.0F - thrust);
        float fadeOut = t > 0.68F ? Mth.clamp((1.0F - t) / 0.32F, 0.0F, 1.0F) : 1.0F;
        float alpha = (0.35F + 0.65F * thrust) * fadeOut;
        if (alpha <= 0.015F) {
            return;
        }

        int steamCol = inst.primaryColor;
        int valveCol = inst.secondaryColor;
        Matrix4f m = ps.last().pose();
        float curH = maxH * easeThrust;

        // 1. 地面高压机械喷口齿轮阀环（高速旋转 + 喷口底晕）
        float valveSpin = t * Mth.TWO_PI * 1.6F;
        drawGearXZ(m, vc, 0.08F, baseR * 0.64F, baseR * 0.88F, baseR * 0.18F,
                8, 0, valveSpin, valveCol, alpha * 0.85F);
        drawRing(m, vc, 0.05F, 0.0F, baseR * 0.84F, 24, steamCol, alpha * 0.32F);

        // 2. 双层垂直高压蒸汽柱（外层翻涌雾罩 + 内层白热核心射流）
        float flutter = 1.0F + 0.08F * Mth.sin(t * Mth.TWO_PI * 7.0F);
        float outerR = baseR * (0.58F + 0.24F * t) * flutter;
        float coreR = baseR * (0.28F - 0.08F * t) * flutter;
        drawCylinder(m, vc, 0.05F, curH, outerR, 14, steamCol, alpha * 0.42F, alpha * 0.06F);
        drawCylinder(m, vc, 0.05F, curH * 1.04F, Math.max(0.12F, coreR), 10, 0xFFFFFF, alpha * 0.72F, alpha * 0.12F);

        // 3. 双螺旋上升紊流蒸汽带（视觉上强化向上猛冲的高压流体感）
        int segs = 12;
        float helixR = baseR * (0.48F + 0.28F * t);
        float ribbonW = Math.max(0.10F, baseR * 0.16F) * (1.0F - t * 0.35F);
        for (int strand = 0; strand < 2; strand++) {
            int col = (strand == 0) ? steamCol : valveCol;
            float phase = strand * Mth.PI - t * Mth.TWO_PI * 2.4F;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float y0 = 0.12F + u0 * curH;
                float y1 = 0.12F + u1 * curH;
                float r0 = helixR * (0.72F + 0.55F * u0);
                float r1 = helixR * (0.72F + 0.55F * u1);
                float a0 = phase + u0 * Mth.TWO_PI * 1.5F;
                float a1 = phase + u1 * Mth.TWO_PI * 1.5F;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                putQuad(m, vc,
                        c0 * Math.max(0.05F, r0 - ribbonW), y0, s0 * Math.max(0.05F, r0 - ribbonW),
                        c0 * (r0 + ribbonW), y0, s0 * (r0 + ribbonW),
                        c1 * (r1 + ribbonW), y1, s1 * (r1 + ribbonW),
                        c1 * Math.max(0.05F, r1 - ribbonW), y1, s1 * Math.max(0.05F, r1 - ribbonW),
                        col, alpha * (1.0F - u0 * 0.65F) * 0.55F);
            }
        }

        // 4. 三道沿气柱疾升的高压马赫冲击环
        for (int k = 0; k < 3; k++) {
            float ringT = (t * 2.6F + k / 3.0F) % 1.0F;
            float ry = 0.25F + ringT * curH * 0.92F;
            float rr = baseR * (0.62F + 0.72F * ringT);
            float rw = Math.max(0.08F, baseR * 0.16F * (1.0F - ringT * 0.45F));
            drawRing(m, vc, ry, Math.max(0.05F, rr - rw), rr, 24,
                    k == 0 ? 0xFFFFFF : steamCol, alpha * (1.0F - ringT) * 0.80F);
        }

        // 5. 顶冠翻卷扩张蒸汽云环
        if (curH > 1.0F) {
            float capR = baseR * (0.85F + 1.05F * easeThrust * (0.55F + 0.45F * t));
            drawSegmentedRing(m, vc, curH * 0.94F, Math.max(0.10F, capR - baseR * 0.34F), capR,
                    10, 0.72F, -valveSpin * 0.6F, steamCol, alpha * 0.58F);
        }
    }

    // ------------------------------------------------------------------ 19. 3D 熔炉锻锤裂地火环（熔岩拳 / 熔渣 / 地震踏 / 过载）

    /**
     * paramA = 冲击裂地半径, paramB = 烈焰火舌高度
     * primaryColor = 熔岩烈焰色, secondaryColor = 锻造黄铜/机械齿环色
     */
    private static void renderForgeCrater(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(1.2F, inst.paramA);
        float flameH = inst.paramB > 0.2F ? inst.paramB : 2.6F;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float curR = maxR * (0.22F + 0.80F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.28F);
        if (alpha <= 0.015F) {
            return;
        }

        int magmaCol = inst.primaryColor;
        int brassCol = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 地面炽热熔岩核心池 + 外缘熔渣热环
        drawRing(m, vc, 0.04F, 0.0F, curR * 0.72F, 28, magmaCol, alpha * 0.28F);
        drawRing(m, vc, 0.07F, Math.max(0.06F, curR - Math.max(0.20F, maxR * 0.08F)), curR, 36,
                magmaCol, alpha * 0.86F);

        // 2. 重型锻造黄铜机械齿环贴地扩散（体现工业巨像重击质感）
        drawGearXZ(m, vc, 0.11F, curR * 0.76F, curR * 0.90F, curR * 0.11F,
                12, 0, t * Mth.TWO_PI * 0.45F, brassCol, alpha * 0.88F);

        // 3. 8 道放射状锯齿熔岩地裂纹（由中心急速撕裂至边缘，带白热芯线）
        float crackW = Mth.clamp(maxR * 0.032F, 0.05F, 0.16F) * (1.0F - t * 0.35F);
        for (int i = 0; i < 8; i++) {
            float baseAng = i * (Mth.TWO_PI / 8.0F) + 0.18F;
            float bendAng = baseAng + ((i % 2 == 0) ? 0.14F : -0.14F);
            float midR = curR * 0.52F;
            float tipR = curR * (i % 2 == 0 ? 1.06F : 0.88F);
            float mx = Mth.cos(bendAng) * midR;
            float mz = Mth.sin(bendAng) * midR;
            float tx = Mth.cos(baseAng) * tipR;
            float tz = Mth.sin(baseAng) * tipR;
            drawLineBarXZ(m, vc, 0.09F, 0.0F, 0.0F, mx, mz, crackW * 1.25F, magmaCol, alpha * 0.92F);
            drawLineBarXZ(m, vc, 0.09F, mx, mz, tx, tz, crackW * 0.85F, magmaCol, alpha * 0.85F);
            drawLineBarXZ(m, vc, 0.12F, 0.0F, 0.0F, mx, mz, crackW * 0.48F, 0xFFF4D2, alpha * 0.95F);
        }

        // 4. 沿裂地外缘冲起的 8 簇立体 3D 熔火火舌（先冲高后回落）
        float flameEnv = t < 0.25F ? (t / 0.25F) : (1.0F - (t - 0.25F) / 0.75F);
        float tongueH = flameH * (0.35F + 0.65F * flameEnv);
        float tongueW = Mth.clamp(maxR * 0.085F, 0.18F, 0.68F) * (1.0F - t * 0.30F);
        if (tongueH > 0.12F) {
            for (int i = 0; i < 8; i++) {
                float ang = i * (Mth.TWO_PI / 8.0F) + t * 0.35F;
                float fr = curR * ((i % 2 == 0) ? 0.86F : 0.62F);
                float wave = 0.75F + 0.25F * Mth.sin(t * Mth.TWO_PI * 3.5F + i * 1.1F);
                drawVerticalFlameTongue(m, vc, Mth.cos(ang) * fr, 0.06F, Mth.sin(ang) * fr,
                        tongueW, tongueH * wave, magmaCol, 0xFFF4D2, alpha * 0.85F);
            }
        }

        // 5. 升腾的高压热浪蒸汽分段环
        float steamY = 0.18F + ease * Math.min(2.6F, flameH * 0.78F);
        float steamR = curR * 0.94F;
        drawSegmentedRing(m, vc, steamY, Math.max(0.08F, steamR - Math.max(0.16F, maxR * 0.06F)), steamR,
                12, 0.66F, -t * Mth.TWO_PI * 0.65F, 0xEEF6FA, alpha * 0.56F);
    }

    // ------------------------------------------------------------------ 20. 3D 奇幻云环法阵（云爆弹预警 / 唤鳐云门 / 俯冲信标）

    /**
     * paramA = 云阵半径, paramB = 天幕云帘高度（<= 0.15 则仅画水平云瓣花环与漂浮云朵）
     */
    private static void renderCloudSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.75F, inst.paramA);
        float veilHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.84F ? Mth.clamp((1.0F - t) / 0.16F, 0.0F, 1.0F) : 1.0F;
        float pulse = 0.82F + 0.18F * Mth.sin(t * Mth.TWO_PI * 2.5F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 柔和云雾底盘（临近引爆微微亮起）
        drawRing(m, vc, 0.04F, 0.0F, radius * 0.94F, 36, primary, alpha * (0.09F + 0.14F * t * t));

        // 2. 外层蓬松云瓣花环（10 瓣柔滑积云轮廓缓慢旋转）
        float outerRot = t * Mth.TWO_PI * 0.28F;
        float lobeAmp = Mth.clamp(radius * 0.14F, 0.16F, 0.72F);
        float bandW = Mth.clamp(radius * 0.11F, 0.12F, 0.48F);
        drawCloudWreathXZ(m, vc, 0.08F, radius * 0.90F, lobeAmp, 10, bandW, outerRot, primary, alpha * 0.78F * pulse);
        drawCloudWreathXZ(m, vc, 0.10F, radius * 0.86F, lobeAmp * 0.65F, 10, bandW * 0.45F,
                outerRot + 0.12F, 0xFFFFFF, alpha * 0.62F);

        // 3. 倒计时向内收缩的虹彩云丝环
        float innerR = Mth.lerp(t, radius * 0.88F, Math.max(0.22F, radius * 0.14F));
        drawCloudWreathXZ(m, vc, 0.12F, innerR, lobeAmp * 0.45F, 8, Math.max(0.08F, bandW * 0.42F),
                -t * Mth.TWO_PI * 0.55F, accent, alpha * 0.86F);

        // 4. 环绕外缘轻盈起伏的 6 朵立体奇幻小云团 + 闪烁四芒星
        float puffR = Mth.clamp(radius * 0.16F, 0.22F, 0.76F) * (0.78F + 0.22F * pulse);
        float starR = Mth.clamp(radius * 0.09F, 0.14F, 0.42F);
        for (int i = 0; i < 6; i++) {
            float ang = outerRot * 0.85F + i * (Mth.TWO_PI / 6.0F);
            float dist = radius * 0.92F;
            float cx = Mth.cos(ang) * dist;
            float cz = Mth.sin(ang) * dist;
            float bobY = 0.28F + 0.26F * (0.5F + 0.5F * Mth.sin(t * Mth.TWO_PI * 2.0F + i * 1.05F));
            drawCloudPuff3D(m, vc, cx, bobY, cz, puffR, (i % 2 == 0) ? primary : accent, 0xFFFFFF, alpha * 0.66F);

            float starAng = ang + (Mth.PI / 6.0F);
            float starY = 0.36F + 0.30F * (0.5F + 0.5F * Mth.cos(t * Mth.TWO_PI * 2.5F + i * 1.4F));
            float twinkle = 0.65F + 0.35F * Mth.sin(t * Mth.TWO_PI * 4.0F + i * 1.7F);
            drawStar3D(m, vc, Mth.cos(starAng) * radius * 0.72F, starY, Mth.sin(starAng) * radius * 0.72F,
                    starR * twinkle, starR * 0.24F * twinkle, (i % 2 == 0) ? 0xFFF7D6 : accent, alpha * 0.88F * twinkle);
        }

        // 5. 可选：柔光天幕云柱与双股螺旋上升风带
        if (veilHeight > 0.15F) {
            float curtainR = Mth.lerp(t, radius * 0.86F, radius * 0.52F);
            drawCylinder(m, vc, 0.05F, veilHeight, curtainR, 20, primary,
                    alpha * (0.14F + 0.14F * t), 0.0F);
            drawCylinder(m, vc, 0.05F, veilHeight * 1.08F, Math.max(0.18F, curtainR * 0.32F), 10, accent,
                    alpha * (0.18F + 0.22F * t), 0.0F);

            int helixSegs = 12;
            float ribbonHalfW = Mth.clamp(radius * 0.06F, 0.08F, 0.24F);
            for (int strand = 0; strand < 2; strand++) {
                int col = (strand == 0) ? 0xFFFFFF : accent;
                float phase = strand * Mth.PI + t * Mth.TWO_PI * 1.2F;
                for (int i = 0; i < helixSegs; i++) {
                    float u0 = i / (float) helixSegs;
                    float u1 = (i + 1) / (float) helixSegs;
                    float y0 = 0.12F + u0 * veilHeight;
                    float y1 = 0.12F + u1 * veilHeight;
                    float r0 = curtainR * (0.95F - 0.38F * u0);
                    float r1 = curtainR * (0.95F - 0.38F * u1);
                    float a0 = phase + u0 * Mth.TWO_PI * 1.15F;
                    float a1 = phase + u1 * Mth.TWO_PI * 1.15F;
                    float segAlpha = alpha * (1.0F - u0 * 0.82F) * 0.52F;
                    putQuad(m, vc,
                            Mth.cos(a0) * r0, y0 - ribbonHalfW, Mth.sin(a0) * r0,
                            Mth.cos(a0) * r0, y0 + ribbonHalfW, Mth.sin(a0) * r0,
                            Mth.cos(a1) * r1, y1 + ribbonHalfW, Mth.sin(a1) * r1,
                            Mth.cos(a1) * r1, y1 - ribbonHalfW, Mth.sin(a1) * r1,
                            col, segAlpha);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 21. 3D 奇幻云瀑绽放（云爆弹 / 转阶段 / 俯冲落地 / 碎甲）

    /**
     * paramA = 爆发半径, paramB = 升腾云冠高度（<= 0.15 则不绘制中央云柱）
     */
    private static void renderCloudBurst(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(1.0F, inst.paramA);
        float plumeH = inst.paramB;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = maxR * (0.16F + 0.88F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.26F);
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 1. 双层蓬松扩散云浪花环（主云白 + 虹彩内环）
        float lobeAmp = Math.max(0.24F, maxR * 0.13F * (1.0F - t * 0.30F));
        float bandW = Math.max(0.22F, maxR * 0.12F * (1.0F - t * 0.42F));
        drawCloudWreathXZ(baseM, vc, 0.10F, r * 0.90F, lobeAmp, 12, bandW,
                t * 1.15F, primary, alpha * 0.78F);
        drawCloudWreathXZ(baseM, vc, 0.15F, r * 0.74F, lobeAmp * 0.75F, 10, bandW * 0.65F,
                -t * 1.55F, accent, alpha * 0.82F);

        // 2. 双倾斜柔光虹彩云轨光环（天空鲸梦幻光晕）
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(0.0F, Math.min(1.6F, maxR * 0.24F) * ease, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1.0F : -1.0F) * t * 90.0F + i * 65.0F));
            ps.mulPose(Axis.XP.rotationDegrees(i == 0 ? 24.0F : -24.0F));
            float orbR = r * (0.82F - i * 0.14F);
            drawCloudWreathXZ(ps.last().pose(), vc, 0.0F, orbR, lobeAmp * 0.45F, 8, bandW * 0.40F,
                    t * 0.8F, (i == 0) ? 0xFFFFFF : accent, alpha * 0.56F);
            ps.popPose();
        }

        // 3. 双层立体翻涌积云朵（底层向外翻滚 + 顶层轻盈升腾成云冠）
        float puffScale = Mth.clamp(maxR * 0.22F, 0.32F, 1.35F) * (0.55F + 0.65F * ease) * (1.0F - t * 0.22F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + t * 0.45F;
            float dist = r * (0.56F + 0.26F * (i % 2));
            float cy = 0.35F + (0.55F + (i % 2) * 0.48F) * ease * Math.min(2.8F, maxR * 0.42F);
            int col = (i % 2 == 0) ? primary : accent;
            drawCloudPuff3D(baseM, vc, Mth.cos(ang) * dist, cy, Mth.sin(ang) * dist,
                    puffScale * (i % 2 == 0 ? 1.0F : 0.82F), col, 0xFFFFFF, alpha * 0.70F);
        }
        // 中央升腾的主云团花冠
        float crownY = 0.55F + ease * Math.min(3.8F, Math.max(1.5F, plumeH * 0.55F));
        drawCloudPuff3D(baseM, vc, 0.0F, crownY, 0.0F, puffScale * 1.25F, primary, 0xFFFFFF, alpha * 0.76F);

        // 4. 8 颗向外轻盈绽放的四芒星辉
        float starScale = Mth.clamp(maxR * 0.10F, 0.18F, 0.68F) * (1.0F - t * 0.32F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + 0.39F + t * 1.1F;
            float dist = r * (0.68F + 0.32F * (i % 2));
            float sy = 0.60F + (1.0F + (i % 3) * 0.55F) * ease * Math.min(3.0F, maxR * 0.40F);
            drawStar3D(baseM, vc, Mth.cos(ang) * dist, sy, Mth.sin(ang) * dist,
                    starScale, starScale * 0.25F, (i % 2 == 0) ? 0xFFF7D6 : accent, alpha * 0.90F);
        }

        // 5. 可选：柔光上升积云柱（用于云爆弹/转阶段升天云柱）
        if (plumeH > 0.15F) {
            float env = t < 0.20F ? (t / 0.20F) : (1.0F - (t - 0.20F) / 0.80F);
            float easeEnv = env * env;
            float colR = Mth.clamp(maxR * 0.28F, 0.45F, 2.4F) * (0.75F + 0.45F * ease) * (1.0F - 0.35F * t);
            drawCylinder(baseM, vc, 0.0F, plumeH * (0.45F + 0.55F * ease), colR * 1.25F, 16, primary,
                    0.34F * easeEnv, 0.04F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, plumeH * (0.50F + 0.55F * ease), colR * 0.55F, 12, accent,
                    0.62F * easeEnv, 0.10F * easeEnv);
        }
    }

    // ------------------------------------------------------------------ 22. 3D 穿云流光云轨（云鲸俯冲滑翔尾流）

    /**
     * paramA/B/C = (endX - startX, endY - startY, endZ - startZ)
     */
    private static void renderCloudWake(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA;
        float dy = inst.paramB;
        float dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.08F) {
            return;
        }
        float alpha = (1.0F - t) * (1.0F - t * 0.30F);
        if (alpha <= 0.015F) {
            return;
        }
        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;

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

        // 1. 十字交叉柔光穿云风带（宽阔优雅的鲸影流光）
        float outerW = (1.15F + 0.45F * t) * (1.0F - t * 0.45F);
        float coreW = outerW * 0.38F;
        putQuad(m, vc,
                -outerW * 0.72F, 0.0F, 0.0F, outerW * 0.72F, 0.0F, 0.0F,
                outerW, len, 0.0F, -outerW, len, 0.0F, primary, alpha * 0.30F);
        putQuad(m, vc,
                -coreW * 0.72F, 0.0F, 0.0F, coreW * 0.72F, 0.0F, 0.0F,
                coreW, len, 0.0F, -coreW, len, 0.0F, 0xFFFFFF, alpha * 0.66F);
        putQuad(m, vc,
                0.0F, 0.0F, -outerW * 0.72F, 0.0F, 0.0F, outerW * 0.72F,
                0.0F, len, outerW, 0.0F, len, -outerW, accent, alpha * 0.28F);
        putQuad(m, vc,
                0.0F, 0.0F, -coreW * 0.72F, 0.0F, 0.0F, coreW * 0.72F,
                0.0F, len, coreW, 0.0F, len, -coreW, 0xFFFFFF, alpha * 0.62F);

        // 2. 双螺旋虹彩云丝（沿滑翔方向盘旋绽放）
        int helixSegs = 8;
        float helixR = (1.15F + 0.85F * t) * (1.0F - t * 0.15F);
        float ribbonHalfW = 0.22F * (1.0F - t * 0.40F);
        for (int strand = 0; strand < 2; strand++) {
            int col = (strand == 0) ? primary : accent;
            float basePhase = strand * Mth.PI + t * 3.8F;
            for (int i = 0; i < helixSegs; i++) {
                float u0 = i / (float) helixSegs;
                float u1 = (i + 1) / (float) helixSegs;
                float y0 = u0 * len;
                float y1 = u1 * len;
                float a0 = basePhase + u0 * Mth.PI * 1.25F;
                float a1 = basePhase + u1 * Mth.PI * 1.25F;
                float rIn = Math.max(0.10F, helixR - ribbonHalfW);
                float rOut = helixR + ribbonHalfW;
                putQuad(m, vc,
                        Mth.cos(a0) * rIn, y0, Mth.sin(a0) * rIn,
                        Mth.cos(a0) * rOut, y0, Mth.sin(a0) * rOut,
                        Mth.cos(a1) * rOut, y1, Mth.sin(a1) * rOut,
                        Mth.cos(a1) * rIn, y1, Mth.sin(a1) * rIn,
                        col, alpha * 0.58F);
            }
        }

        // 3. 垂直于飞行方向的蓬松穿云音爆云环（XZ 平面即垂直于 +Y 滑翔轴）
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        int ringCount = len >= 2.2F ? 2 : 1;
        for (int k = 0; k < ringCount; k++) {
            float ry = (ringCount == 1) ? len * 0.5F : len * (0.28F + k * 0.46F);
            float baseR = (1.35F + 1.55F * ease) * (k == 0 ? 1.0F : 0.82F);
            float spin = (k == 0 ? 1.0F : -1.0F) * (t * Mth.TWO_PI * 0.55F + k * 0.9F);
            drawCloudWreathXZ(m, vc, ry, baseR, 0.34F * (1.0F - t * 0.3F), 9, 0.30F * (1.0F - t * 0.4F),
                    spin, (k == 0) ? primary : accent, alpha * 0.72F);
        }

        ps.popPose();
    }

    // ------------------------------------------------------------------ 23. 3D 奇幻云浪尾扫弧光

    /**
     * paramA = 扫击朝向 Yaw（度，MC 体系 0 朝 +Z）, paramB = 弧光半径, paramC = 张角（度）
     */
    private static void renderCloudGaleArc(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float yawDeg = inst.paramA;
        float radius = Math.max(1.8F, inst.paramB);
        float arcDeg = inst.paramC > 15.0F ? inst.paramC : 165.0F;
        float alpha = (1.0F - t) * (1.0F - t * 0.28F);
        if (alpha <= 0.015F) {
            return;
        }

        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        ps.mulPose(Axis.ZP.rotationDegrees(9.0F)); // 优雅微倾的鲸尾甩动平面

        Matrix4f m = ps.last().pose();
        int segs = 28;
        float halfSpan = (float) Math.toRadians(arcDeg * 0.5F);
        float sweepHead = Mth.lerp(Mth.clamp(t * 2.1F, 0.0F, 1.0F), -halfSpan, halfSpan);
        float sweepTail = Mth.lerp(Mth.clamp((t - 0.14F) / 0.86F, 0.0F, 1.0F), -halfSpan, halfSpan * 0.65F);
        float curR = radius * (0.86F + 0.36F * (1.0F - (1.0F - t) * (1.0F - t)));

        if (sweepHead <= sweepTail + 0.02F) {
            return;
        }

        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(f0, sweepTail, sweepHead);
            float a1 = Mth.lerp(f1, sweepTail, sweepHead);
            // 云瓣波浪外缘：用 abs(sin) 在新月主弧外雕出蓬松云浪起伏
            float env0 = Mth.sin(f0 * Mth.PI);
            float env1 = Mth.sin(f1 * Mth.PI);
            float scall0 = 0.28F * Math.abs(Mth.sin(f0 * Mth.PI * 7.0F)) * env0;
            float scall1 = 0.28F * Math.abs(Mth.sin(f1 * Mth.PI * 7.0F)) * env1;
            float w0 = env0 * (1.35F + 0.45F * t) * (1.0F - t * 0.30F);
            float w1 = env1 * (1.35F + 0.45F * t) * (1.0F - t * 0.30F);
            float rOut0 = curR + scall0;
            float rOut1 = curR + scall1;
            float rIn0 = Math.max(0.25F, curR - w0);
            float rIn1 = Math.max(0.25F, curR - w1);

            float s0 = Mth.sin(a0), c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1), c1 = Mth.cos(a1);
            float midEnv = Mth.sin(((f0 + f1) * 0.5F) * Mth.PI);

            // 主体蓬松云浪带
            putQuad(m, vc,
                    s0 * rIn0, 0.0F, c0 * rIn0,
                    s0 * rOut0, 0.0F, c0 * rOut0,
                    s1 * rOut1, 0.0F, c1 * rOut1,
                    s1 * rIn1, 0.0F, c1 * rIn1,
                    inst.primaryColor, alpha * 0.72F * midEnv);

            // 前缘虹彩风刃高亮线
            float cw0 = w0 * 0.34F;
            float cw1 = w1 * 0.34F;
            putQuad(m, vc,
                    s0 * (rOut0 - cw0), 0.06F, c0 * (rOut0 - cw0),
                    s0 * (rOut0 + 0.08F), 0.06F, c0 * (rOut0 + 0.08F),
                    s1 * (rOut1 + 0.08F), 0.06F, c1 * (rOut1 + 0.08F),
                    s1 * (rOut1 - cw1), 0.06F, c1 * (rOut1 - cw1),
                    inst.secondaryColor, alpha * 0.90F * midEnv);
        }

        // 沿弧线尾流翻涌的 5 朵立体奇幻云团 + 闪烁星芒
        float puffR = Mth.clamp(radius * 0.14F, 0.34F, 0.85F) * (1.0F - t * 0.25F);
        for (int k = 0; k < 5; k++) {
            float u = (k + 0.5F) / 5.0F;
            float ang = Mth.lerp(u, sweepTail, sweepHead);
            float pr = curR * (0.86F + 0.10F * (k % 2));
            float px = Mth.sin(ang) * pr;
            float pz = Mth.cos(ang) * pr;
            float py = 0.18F * Mth.sin(u * Mth.PI) + t * 0.45F;
            drawCloudPuff3D(m, vc, px, py, pz, puffR * (0.75F + 0.35F * Mth.sin(u * Mth.PI)),
                    (k % 2 == 0) ? inst.primaryColor : inst.secondaryColor, 0xFFFFFF, alpha * 0.68F);
            drawStar3D(m, vc, Mth.sin(ang) * (curR + 0.28F), py + 0.22F, Mth.cos(ang) * (curR + 0.28F),
                    0.34F * (1.0F - t * 0.4F), 0.09F, 0xFFF7D6, alpha * 0.88F);
        }
    }

    // ------------------------------------------------------------------ 24. 3D 毒酸蚀阵（预警 / 结茧 / 酸位 / 召唤）

    /**
     * paramA = 蚀阵半径, paramB = 毒雾垂幕高度（<= 0.15 则仅画地面酸液蚀阵）
     */
    private static void renderAcidSigil(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(0.75F, inst.paramA);
        float veilHeight = inst.paramB;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.82F ? Mth.clamp((1.0F - t) / 0.18F, 0.0F, 1.0F) : 1.0F;
        float pulse = 0.78F + 0.22F * Mth.sin(t * Mth.TWO_PI * 3.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        // 1. 地面半透明腐蚀液底盘（随前摇蓄能逐渐明亮）
        drawRing(m, vc, 0.03F, 0.0F, radius * 0.96F, 36, primary, alpha * (0.08F + 0.15F * t));

        // 2. 外圈波浪液态酸蚀环（双层紫绿交错流动）
        float waveAmp = Mth.clamp(radius * 0.055F, 0.06F, 0.38F);
        float bandW = Mth.clamp(radius * 0.055F, 0.06F, 0.30F);
        float flow = t * Mth.TWO_PI * 1.1F;
        drawAcidCausticRingXZ(m, vc, 0.06F, radius * 0.94F, waveAmp, 8, bandW, flow, primary, alpha * 0.88F * pulse);
        drawAcidCausticRingXZ(m, vc, 0.08F, radius * 0.85F, waveAmp * 0.75F, 6, bandW * 0.72F, -flow * 1.35F,
                accent, alpha * 0.78F);

        // 3. 随前摇向阵心收紧的倒计时蚀环（清晰提示触发时机）
        float innerR = Mth.lerp(t, radius * 0.82F, Math.max(0.20F, radius * 0.16F));
        drawAcidCausticRingXZ(m, vc, 0.10F, innerR, waveAmp * 0.50F, 6, bandW * 0.58F, flow * 1.7F,
                accent, alpha * 0.90F);

        // 4. 六瓣毒莲几何印记（反向双六边形 + 6 片锐利毒莲瓣尖）
        float lotusRot = t * Mth.TWO_PI * 0.38F;
        float frameW = Mth.clamp(radius * 0.036F, 0.04F, 0.16F);
        drawPolygonFrame(m, vc, 0.09F, radius * 0.74F, frameW, 6, lotusRot, primary, alpha * 0.76F);
        drawPolygonFrame(m, vc, 0.09F, radius * 0.54F, frameW * 0.85F, 6, -lotusRot * 1.4F + Mth.PI / 6.0F,
                accent, alpha * 0.74F);

        for (int i = 0; i < 6; i++) {
            float ang = lotusRot + i * (Mth.TWO_PI / 6.0F);
            float baseR = radius * 0.52F;
            float tipR = radius * 0.96F;
            float midR = radius * 0.76F;
            float halfW = Mth.PI / 16.0F;
            int col = (i % 2 == 0) ? primary : accent;
            putQuad(m, vc,
                    Mth.cos(ang) * baseR, 0.095F, Mth.sin(ang) * baseR,
                    Mth.cos(ang - halfW) * midR, 0.095F, Mth.sin(ang - halfW) * midR,
                    Mth.cos(ang) * tipR, 0.095F, Mth.sin(ang) * tipR,
                    Mth.cos(ang + halfW) * midR, 0.095F, Mth.sin(ang + halfW) * midR,
                    col, alpha * 0.72F * pulse);
        }

        // 5. 沿外圈持续咕嘟升腾的 6 枚 3D 沸腾酸泡
        float bubbleBaseR = Mth.clamp(radius * 0.065F, 0.12F, 0.42F);
        for (int i = 0; i < 6; i++) {
            float cycle = (t * 2.1F + i / 6.0F) % 1.0F;
            float ang = -lotusRot * 0.65F + i * (Mth.TWO_PI / 6.0F);
            float dist = radius * (0.48F + 0.38F * (i % 2 == 0 ? 1.0F : 0.65F));
            float by = 0.18F + cycle * Math.max(1.4F, veilHeight > 0.15F ? veilHeight * 0.62F : radius * 0.45F);
            float br = bubbleBaseR * (0.55F + 0.65F * Mth.sin(cycle * Mth.PI));
            float ba = alpha * Mth.sin(cycle * Mth.PI) * 0.90F;
            int bCol = (i % 2 == 0) ? primary : accent;
            drawAcidBubble3D(m, vc, Mth.cos(ang) * dist, by, Mth.sin(ang) * dist,
                    br, bCol, 0xF4FFD6, ba);
        }

        // 6. 可选：毒酸蒸腾光幕 + 双螺旋上升酸液丝带
        if (veilHeight > 0.15F) {
            float curtainR = Mth.lerp(t, radius * 0.88F, radius * 0.62F);
            drawCylinder(m, vc, 0.05F, veilHeight, curtainR, 20, accent,
                    alpha * (0.14F + 0.16F * t), 0.0F);
            drawCylinder(m, vc, 0.05F, veilHeight * 1.05F, Math.max(0.22F, curtainR * 0.34F), 12, primary,
                    alpha * (0.20F + 0.24F * t), 0.0F);

            int helixSegs = 12;
            float ribbonHalfW = Mth.clamp(radius * 0.055F, 0.08F, 0.26F);
            for (int strand = 0; strand < 2; strand++) {
                int col = (strand == 0) ? primary : accent;
                float phase = strand * Mth.PI + t * Mth.TWO_PI * 1.35F;
                for (int i = 0; i < helixSegs; i++) {
                    float u0 = i / (float) helixSegs;
                    float u1 = (i + 1) / (float) helixSegs;
                    float y0 = 0.14F + u0 * veilHeight;
                    float y1 = 0.14F + u1 * veilHeight;
                    float r0 = curtainR * (0.94F - 0.34F * u0);
                    float r1 = curtainR * (0.94F - 0.34F * u1);
                    float a0 = phase + u0 * Mth.TWO_PI * 1.25F;
                    float a1 = phase + u1 * Mth.TWO_PI * 1.25F;
                    float segAlpha = alpha * (1.0F - u0 * 0.80F) * 0.60F;
                    putQuad(m, vc,
                            Mth.cos(a0) * r0, y0 - ribbonHalfW, Mth.sin(a0) * r0,
                            Mth.cos(a0) * r0, y0 + ribbonHalfW, Mth.sin(a0) * r0,
                            Mth.cos(a1) * r1, y1 + ribbonHalfW, Mth.sin(a1) * r1,
                            Mth.cos(a1) * r1, y1 - ribbonHalfW, Mth.sin(a1) * r1,
                            col, segAlpha);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 25. 3D 剧毒酸潮浪弧（前方推进波浪酸墙）

    /**
     * paramA = 朝向 Yaw（度，MC 体系 0 朝 +Z）, paramB = 酸浪推进半径, paramC = 张角（度）
     */
    private static void renderAcidWaveArc(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float yawDeg = inst.paramA;
        float maxR = Math.max(2.0F, inst.paramB);
        float arcDeg = inst.paramC > 15.0F ? inst.paramC : 110.0F;
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float alpha = (1.0F - t) * (1.0F - t * 0.22F);
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;

        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        Matrix4f m = ps.last().pose();

        float curR = Mth.lerp(ease, maxR * 0.16F, maxR * 1.06F);
        float bandDepth = Mth.clamp(maxR * 0.28F, 0.9F, 2.6F) * (1.0F - t * 0.25F);
        float waveHeight = Mth.clamp(maxR * 0.26F, 1.0F, 2.4F) * Mth.sin(Mth.clamp(t * 1.15F, 0.0F, 1.0F) * Mth.PI * 0.85F + 0.25F);
        float halfSpan = (float) Math.toRadians(arcDeg * 0.5F);
        int segs = 24;

        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(f0, -halfSpan, halfSpan);
            float a1 = Mth.lerp(f1, -halfSpan, halfSpan);

            float env0 = Mth.sin(f0 * Mth.PI);
            float env1 = Mth.sin(f1 * Mth.PI);
            float midEnv = Mth.sin(((f0 + f1) * 0.5F) * Mth.PI);

            // 有机波浪起伏（液态酸潮前缘参差翻涌）
            float surge0 = 0.36F * Mth.sin(f0 * Mth.TWO_PI * 3.5F + t * 9.0F) * env0;
            float surge1 = 0.36F * Mth.sin(f1 * Mth.TWO_PI * 3.5F + t * 9.0F) * env1;

            float rOut0 = curR + surge0;
            float rOut1 = curR + surge1;
            float rIn0 = Math.max(0.25F, rOut0 - bandDepth * (0.45F + 0.55F * env0));
            float rIn1 = Math.max(0.25F, rOut1 - bandDepth * (0.45F + 0.55F * env1));

            float s0 = Mth.sin(a0), c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1), c1 = Mth.cos(a1);

            // 1. 贴地推进的紫绿腐蚀酸液滩带
            putQuad(m, vc,
                    s0 * rIn0, 0.08F, c0 * rIn0,
                    s0 * rOut0, 0.08F, c0 * rOut0,
                    s1 * rOut1, 0.08F, c1 * rOut1,
                    s1 * rIn1, 0.08F, c1 * rIn1,
                    accent, alpha * 0.72F * midEnv);

            // 2. 卷曲抬升的 3D 液态酸墙（底部紫韵、浪尖卷向前的荧光酸绿）
            float h0 = waveHeight * (0.35F + 0.65F * env0) + 0.22F * Math.abs(Mth.sin(f0 * Mth.PI * 5.0F - t * 8.0F));
            float h1 = waveHeight * (0.35F + 0.65F * env1) + 0.22F * Math.abs(Mth.sin(f1 * Mth.PI * 5.0F - t * 8.0F));
            float rCrest0 = rOut0 + 0.38F * env0;
            float rCrest1 = rOut1 + 0.38F * env1;

            // 下半段：紫罗兰液态浪身
            putQuad(m, vc,
                    s0 * rOut0, 0.06F, c0 * rOut0,
                    s1 * rOut1, 0.06F, c1 * rOut1,
                    s1 * Mth.lerp(0.55F, rOut1, rCrest1), h1 * 0.58F, c1 * Mth.lerp(0.55F, rOut1, rCrest1),
                    s0 * Mth.lerp(0.55F, rOut0, rCrest0), h0 * 0.58F, c0 * Mth.lerp(0.55F, rOut0, rCrest0),
                    accent, alpha * 0.78F * midEnv);

            // 上半段：荧光酸绿翻涌浪冠
            putQuad(m, vc,
                    s0 * Mth.lerp(0.55F, rOut0, rCrest0), h0 * 0.58F, c0 * Mth.lerp(0.55F, rOut0, rCrest0),
                    s1 * Mth.lerp(0.55F, rOut1, rCrest1), h1 * 0.58F, c1 * Mth.lerp(0.55F, rOut1, rCrest1),
                    s1 * rCrest1, h1, c1 * rCrest1,
                    s0 * rCrest0, h0, c0 * rCrest0,
                    primary, alpha * 0.90F * midEnv);

            // 浪尖白绿亮沫高光线
            putQuad(m, vc,
                    s0 * (rCrest0 - 0.14F), h0 - 0.10F, c0 * (rCrest0 - 0.14F),
                    s0 * (rCrest0 + 0.12F), h0 + 0.06F, c0 * (rCrest0 + 0.12F),
                    s1 * (rCrest1 + 0.12F), h1 + 0.06F, c1 * (rCrest1 + 0.12F),
                    s1 * (rCrest1 - 0.14F), h1 - 0.10F, c1 * (rCrest1 - 0.14F),
                    0xF4FFD6, alpha * 0.88F * midEnv);
        }

        // 3. 沿酸浪前缘飞溅跃起的 7 枚立体酸滴与沸腾毒泡
        for (int k = 0; k < 7; k++) {
            float u = (k + 0.5F) / 7.0F;
            float ang = Mth.lerp(u, -halfSpan * 0.86F, halfSpan * 0.86F);
            float env = Mth.sin(u * Mth.PI);
            float dist = curR + 0.35F + 0.30F * (k % 2);
            float px = Mth.sin(ang) * dist;
            float pz = Mth.cos(ang) * dist;
            float py = waveHeight * (0.55F + 0.45F * env) + 0.65F * Mth.sin(t * Mth.PI);
            if (k % 2 == 0) {
                drawAcidDroplet3D(m, vc, px, py, pz, 0.24F * (1.0F - t * 0.25F), 0.58F * (1.0F - t * 0.25F),
                        primary, 0xF4FFD6, alpha * 0.90F);
            } else {
                drawAcidBubble3D(m, vc, px, py + 0.22F, pz, 0.28F * (0.75F + 0.40F * t),
                        accent, primary, alpha * 0.84F);
            }
        }
    }

    // ------------------------------------------------------------------ 26. 3D 剧毒酸针穿刺射线

    /**
     * paramA/B/C = (endX - startX, endY - startY, endZ - startZ)
     */
    private static void renderAcidNeedleRay(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA;
        float dy = inst.paramB;
        float dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.08F) {
            return;
        }
        float alpha = (1.0F - t) * (1.0F - t * 0.25F);
        if (alpha <= 0.015F) {
            return;
        }

        int coreCol = inst.primaryColor;
        int outerCol = inst.secondaryColor;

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

        // 1. 锐利酸晶针束（细亮硫白内核 + 荧光酸绿中层 + 剧毒紫光外鞘）
        float outerR = 0.26F * (1.0F - 0.35F * t);
        float midR = 0.14F * (1.0F - 0.30F * t);
        float coreR = 0.065F * (1.0F - 0.25F * t);
        drawCylinder(m, vc, 0.0F, len, outerR, 8, outerCol, alpha * 0.38F, alpha * 0.52F);
        drawCylinder(m, vc, 0.0F, len, midR, 8, coreCol, alpha * 0.84F, alpha * 0.92F);
        drawCylinder(m, vc, 0.0F, len, coreR, 6, 0xF4FFD6, alpha * 0.96F, alpha * 0.96F);

        // 2. 紫绿双螺旋毒液丝带缠绕穿刺路径
        int helixSegs = Mth.clamp((int) (len * 1.4F), 8, 20);
        float helixR = (0.28F + 0.18F * t) * (1.0F - t * 0.25F);
        float ribbonW = 0.075F * (1.0F - t * 0.35F);
        for (int strand = 0; strand < 2; strand++) {
            int col = (strand == 0) ? coreCol : outerCol;
            float basePhase = strand * Mth.PI + t * 8.0F;
            for (int i = 0; i < helixSegs; i++) {
                float u0 = i / (float) helixSegs;
                float u1 = (i + 1) / (float) helixSegs;
                float y0 = u0 * len;
                float y1 = u1 * len;
                float a0 = basePhase + u0 * Mth.TWO_PI * 2.2F;
                float a1 = basePhase + u1 * Mth.TWO_PI * 2.2F;
                float rIn = Math.max(0.03F, helixR - ribbonW);
                float rOut = helixR + ribbonW;
                putQuad(m, vc,
                        Mth.cos(a0) * rIn, y0, Mth.sin(a0) * rIn,
                        Mth.cos(a0) * rOut, y0, Mth.sin(a0) * rOut,
                        Mth.cos(a1) * rOut, y1, Mth.sin(a1) * rOut,
                        Mth.cos(a1) * rIn, y1, Mth.sin(a1) * rIn,
                        col, alpha * 0.78F);
            }
        }

        // 3. 沿针迹扩张的 3 道腐蚀环纹
        int ringCount = Mth.clamp((int) (len / 4.0F), 2, 4);
        for (int i = 0; i < ringCount; i++) {
            float frac = (i + 0.5F) / ringCount;
            float ry = frac * len;
            float rr = (0.32F + 0.45F * t) * (1.0F - 0.15F * i);
            drawAcidCausticRingXZ(m, vc, ry, rr, 0.08F, 6, 0.09F, t * 5.0F + i,
                    (i % 2 == 0) ? coreCol : outerCol, alpha * 0.74F);
        }

        // 4. 命中终点的酸液溅爆星芒与飞溅环
        float impactR = 0.55F + 1.15F * (1.0F - (1.0F - t) * (1.0F - t));
        drawAcidCausticRingXZ(m, vc, len, impactR, 0.16F, 7, 0.16F * (1.0F - t * 0.4F), -t * 4.0F,
                outerCol, alpha * 0.85F);
        drawStar3D(m, vc, 0.0F, len, 0.0F, 0.85F * (1.0F - 0.25F * t), 0.20F, coreCol, alpha * 0.94F);
        drawStar3D(m, vc, 0.0F, 0.12F, 0.0F, 0.55F * (1.0F - 0.30F * t), 0.14F, outerCol, alpha * 0.86F);

        ps.popPose();
    }

    // ------------------------------------------------------------------ 27. 3D 剧毒酸爆绽放（破茧 / 冲击波 / 硫火环 / 转阶段）

    /**
     * paramA = 爆发半径, paramB = 升腾酸柱高度（<= 0.15 则不画中央酸柱）
     */
    private static void renderAcidBurst(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(1.0F, inst.paramA);
        float pillarH = inst.paramB;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float r = maxR * (0.14F + 0.90F * ease);
        float alpha = (1.0F - t) * (1.0F - t * 0.24F);
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 1. 双层高速扩张的波浪液态酸蚀冲击环
        float waveAmp = Math.max(0.18F, maxR * 0.095F * (1.0F - t * 0.35F));
        float bandW = Math.max(0.20F, maxR * 0.11F * (1.0F - t * 0.45F));
        drawAcidCausticRingXZ(baseM, vc, 0.10F, r * 0.94F, waveAmp, 10, bandW, t * 2.2F,
                primary, alpha * 0.88F);
        drawAcidCausticRingXZ(baseM, vc, 0.15F, r * 0.76F, waveAmp * 0.8F, 8, bandW * 0.72F, -t * 2.8F,
                accent, alpha * 0.84F);

        // 2. 飞溅酸液王冠（10 片向外上方弧形爆溅的液态酸瓣，宛如沸腾酸海皇冠）
        int petals = 10;
        float crownInnerR = r * 0.36F;
        float crownOuterR = r * 0.78F;
        float crownH = Mth.clamp(maxR * 0.42F, 1.4F, 6.2F) * Mth.sin(Mth.clamp(t * 1.12F, 0.0F, 1.0F) * Mth.PI * 0.82F + 0.22F);
        float petalStep = Mth.TWO_PI / petals;
        for (int i = 0; i < petals; i++) {
            float ang = i * petalStep + t * 0.45F;
            float aL = ang - petalStep * 0.30F;
            float aR = ang + petalStep * 0.30F;
            float tipH = crownH * (i % 2 == 0 ? 1.0F : 0.76F);
            float midH = tipH * 0.52F;
            float midR = Mth.lerp(0.55F, crownInnerR, crownOuterR);
            int pCol = (i % 2 == 0) ? primary : accent;
            // 下段冠身
            putQuad(baseM, vc,
                    Mth.cos(aL) * crownInnerR, 0.08F, Mth.sin(aL) * crownInnerR,
                    Mth.cos(aR) * crownInnerR, 0.08F, Mth.sin(aR) * crownInnerR,
                    Mth.cos(ang + petalStep * 0.18F) * midR, midH, Mth.sin(ang + petalStep * 0.18F) * midR,
                    Mth.cos(ang - petalStep * 0.18F) * midR, midH, Mth.sin(ang - petalStep * 0.18F) * midR,
                    accent, alpha * 0.74F);
            // 上段飞溅尖峰
            putQuad(baseM, vc,
                    Mth.cos(ang - petalStep * 0.18F) * midR, midH, Mth.sin(ang - petalStep * 0.18F) * midR,
                    Mth.cos(ang + petalStep * 0.18F) * midR, midH, Mth.sin(ang + petalStep * 0.18F) * midR,
                    Mth.cos(ang) * crownOuterR, tipH, Mth.sin(ang) * crownOuterR,
                    Mth.cos(ang) * crownOuterR, tipH, Mth.sin(ang) * crownOuterR,
                    pCol, alpha * 0.86F);
        }

        // 3. 双倾斜紫绿旋转酸蚀光轨
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(0.0F, Math.min(2.2F, maxR * 0.25F) * ease, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1.0F : -1.0F) * t * 120.0F + i * 70.0F));
            ps.mulPose(Axis.XP.rotationDegrees(i == 0 ? 28.0F : -28.0F));
            float orbR = r * (0.78F - i * 0.14F);
            drawAcidCausticRingXZ(ps.last().pose(), vc, 0.0F, orbR, waveAmp * 0.55F, 8, bandW * 0.45F,
                    t * 1.6F, (i == 0) ? primary : accent, alpha * 0.66F);
            ps.popPose();
        }

        // 4. 8 枚向外上方弹射的 3D 沸腾酸泡与立体酸液滴
        float dropScale = Mth.clamp(maxR * 0.085F, 0.16F, 0.65F) * (1.0F - t * 0.25F);
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + 0.35F + t * 0.85F;
            float dist = r * (0.58F + 0.34F * (i % 2));
            float py = 0.45F + (0.95F + (i % 3) * 0.65F) * ease * Math.min(4.2F, maxR * 0.45F);
            if (i % 2 == 0) {
                drawAcidBubble3D(baseM, vc, Mth.cos(ang) * dist, py, Mth.sin(ang) * dist,
                        dropScale * 1.15F, primary, 0xF4FFD6, alpha * 0.86F);
            } else {
                drawAcidDroplet3D(baseM, vc, Mth.cos(ang) * dist, py, Mth.sin(ang) * dist,
                        dropScale * 0.75F, dropScale * 1.85F, accent, primary, alpha * 0.88F);
            }
        }

        // 5. 可选：剧毒紫绿升腾酸柱 + 双螺旋上升毒丝
        if (pillarH > 0.15F) {
            float env = t < 0.18F ? (t / 0.18F) : (1.0F - (t - 0.18F) / 0.82F);
            float easeEnv = env * env;
            float colR = Mth.clamp(maxR * 0.22F, 0.38F, 2.5F) * (0.72F + 0.48F * ease) * (1.0F - 0.40F * t);
            float curH = pillarH * (0.35F + 0.65F * ease);
            drawCylinder(baseM, vc, 0.0F, curH, colR * 1.35F, 14, accent, 0.46F * easeEnv, 0.04F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, curH * 1.06F, colR * 0.72F, 12, primary, 0.78F * easeEnv, 0.12F * easeEnv);
            drawCylinder(baseM, vc, 0.0F, curH * 1.08F, colR * 0.30F, 8, 0xF4FFD6, 0.88F * easeEnv, 0.08F * easeEnv);

            int helixSegs = 12;
            float ribbonHalfW = Math.max(0.10F, colR * 0.22F);
            for (int strand = 0; strand < 2; strand++) {
                int col = (strand == 0) ? primary : accent;
                float phase = strand * Mth.PI + t * Mth.TWO_PI * 1.8F;
                for (int i = 0; i < helixSegs; i++) {
                    float u0 = i / (float) helixSegs;
                    float u1 = (i + 1) / (float) helixSegs;
                    float y0 = u0 * curH;
                    float y1 = u1 * curH;
                    float hr0 = colR * (1.45F - 0.45F * u0);
                    float hr1 = colR * (1.45F - 0.45F * u1);
                    float a0 = phase + u0 * Mth.TWO_PI * 1.6F;
                    float a1 = phase + u1 * Mth.TWO_PI * 1.6F;
                    putQuad(baseM, vc,
                            Mth.cos(a0) * hr0, y0 - ribbonHalfW, Mth.sin(a0) * hr0,
                            Mth.cos(a0) * hr0, y0 + ribbonHalfW, Mth.sin(a0) * hr0,
                            Mth.cos(a1) * hr1, y1 + ribbonHalfW, Mth.sin(a1) * hr1,
                            Mth.cos(a1) * hr1, y1 - ribbonHalfW, Mth.sin(a1) * hr1,
                            col, 0.68F * easeEnv * (1.0F - u0 * 0.75F));
                }
            }
        }
    }

    // ------------------------------------------------------------------ 28. 启明星圣骸 · 精准扇形/多向通道预警星幕

    /**
     * paramA = 中心朝向 Yaw（度，0 朝 +Z）, paramB = 精确伤害半径, paramC = 扇形张角（度）
     */
    private static void renderPhosphorosConeTelegraph(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float yawDeg = inst.paramA;
        float radius = Math.max(1.5F, inst.paramB);
        float arcDeg = Mth.clamp(inst.paramC > 5.0F ? inst.paramC : 90.0F, 12.0F, 350.0F);
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float urgency = t > 0.72F ? (0.85F + 0.15F * Mth.sin(t * Mth.TWO_PI * 10.0F)) : (0.78F + 0.22F * Mth.sin(t * Mth.TWO_PI * 4.0F));
        float alpha = fadeIn * urgency;
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        float halfRad = (float) Math.toRadians(arcDeg * 0.5F);
        int segs = Mth.clamp((int) (arcDeg / 4.5F), 10, 44);

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        Matrix4f m = ps.last().pose();

        // 1. 静态外轮廓精确伤害范围底面（清晰半透明警戒区）
        float fillAlpha = fadeIn * (0.14F + 0.18F * t);
        for (int i = 0; i < segs; i++) {
            float a0 = Mth.lerp(i / (float) segs, -halfRad, halfRad);
            float a1 = Mth.lerp((i + 1) / (float) segs, -halfRad, halfRad);
            putQuad(m, vc,
                    0.0F, 0.05F, 0.0F,
                    Mth.sin(a0) * radius, 0.05F, Mth.cos(a0) * radius,
                    Mth.sin(a1) * radius, 0.05F, Mth.cos(a1) * radius,
                    0.0F, 0.05F, 0.0F,
                    primary, fillAlpha);
        }

        // 2. 随前摇进度 0→1 从圆心推进到外缘的充能波浪填充（直观读取出手瞬间）
        float fillR = radius * Mth.clamp(t * 1.04F, 0.05F, 1.0F);
        float waveBand = Math.max(0.55F, radius * 0.12F);
        float waveIn = Math.max(0.08F, fillR - waveBand);
        for (int i = 0; i < segs; i++) {
            float a0 = Mth.lerp(i / (float) segs, -halfRad, halfRad);
            float a1 = Mth.lerp((i + 1) / (float) segs, -halfRad, halfRad);
            float s0 = Mth.sin(a0), c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1), c1 = Mth.cos(a1);
            // 已充能高亮底面
            putQuad(m, vc,
                    0.0F, 0.07F, 0.0F,
                    s0 * fillR, 0.07F, c0 * fillR,
                    s1 * fillR, 0.07F, c1 * fillR,
                    0.0F, 0.07F, 0.0F,
                    accent, fadeIn * (0.16F + 0.22F * t));
            // 推进前缘炽白亮弧
            putQuad(m, vc,
                    s0 * waveIn, 0.11F, c0 * waveIn,
                    s0 * fillR, 0.11F, c0 * fillR,
                    s1 * fillR, 0.11F, c1 * fillR,
                    s1 * waveIn, 0.11F, c1 * waveIn,
                    0xF8FFFF, alpha * 0.90F);
        }

        // 3. 外缘精确伤害边界双光带 + 立体透明边界光幕（起伏地形也能一眼看清）
        float borderW = Mth.clamp(radius * 0.042F, 0.18F, 0.45F);
        float wallH = Mth.clamp(radius * 0.08F, 0.55F, 1.15F) * (0.65F + 0.35F * t);
        for (int i = 0; i < segs; i++) {
            float a0 = Mth.lerp(i / (float) segs, -halfRad, halfRad);
            float a1 = Mth.lerp((i + 1) / (float) segs, -halfRad, halfRad);
            float s0 = Mth.sin(a0), c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1), c1 = Mth.cos(a1);
            putQuad(m, vc,
                    s0 * (radius - borderW), 0.13F, c0 * (radius - borderW),
                    s0 * (radius + 0.05F), 0.13F, c0 * (radius + 0.05F),
                    s1 * (radius + 0.05F), 0.13F, c1 * (radius + 0.05F),
                    s1 * (radius - borderW), 0.13F, c1 * (radius - borderW),
                    accent, alpha * 0.96F);
            // 竖直半透明边界幕
            int pr = (primary >> 16) & 0xFF, pg = (primary >> 8) & 0xFF, pb = primary & 0xFF;
            int aBot = Mth.clamp(Math.round(alpha * 0.48F * 255.0F), 0, 255);
            vc.addVertex(m, s0 * radius, 0.08F, c0 * radius).setColor(pr, pg, pb, aBot);
            vc.addVertex(m, s1 * radius, 0.08F, c1 * radius).setColor(pr, pg, pb, aBot);
            vc.addVertex(m, s1 * radius, 0.08F + wallH, c1 * radius).setColor(pr, pg, pb, 0);
            vc.addVertex(m, s0 * radius, 0.08F + wallH, c0 * radius).setColor(pr, pg, pb, 0);
        }

        // 4. 双侧精确夹角激光边界轨 + 端角菱形标柱
        float railHalfW = Mth.clamp(radius * 0.016F, 0.09F, 0.22F);
        for (int side = -1; side <= 1; side += 2) {
            float ang = side * halfRad;
            float ex = Mth.sin(ang) * radius;
            float ez = Mth.cos(ang) * radius;
            drawLineBarXZ(m, vc, 0.14F, 0.0F, 0.0F, ex, ez, railHalfW, accent, alpha * 0.95F);
            drawLineBarXZ(m, vc, 0.16F, 0.0F, 0.0F, ex, ez, railHalfW * 0.42F, 0xF8FFFF, alpha * 0.92F);
            drawDiamondPrism3D(m, vc, ex, 0.55F, ez, 0.24F, 0.65F, accent, 0xF8FFFF, alpha * 0.90F);
        }

        // 5. 沿中心轴向前流动的 3 道圣殿推进箭头（>>>）
        float chevHalfW = Math.min(radius * 0.16F, 1.35F);
        for (int k = 0; k < 3; k++) {
            float f = ((k / 3.0F) + t * 1.15F) % 1.0F;
            float dist = Mth.lerp(f, radius * 0.16F, radius * 0.92F);
            float back = Math.max(0.45F, dist - chevHalfW * 0.85F);
            float chevAlpha = alpha * Mth.sin(f * Mth.PI) * 0.88F;
            drawLineBarXZ(m, vc, 0.15F, -chevHalfW, back, 0.0F, dist, 0.09F, primary, chevAlpha);
            drawLineBarXZ(m, vc, 0.15F, chevHalfW, back, 0.0F, dist, 0.09F, primary, chevAlpha);
        }

        ps.popPose();
    }

    // ------------------------------------------------------------------ 29. 启明星圣骸 · 3D 射线精准通道预警

    /**
     * paramA = dx, paramB = dy, paramC = dz（起点至终点向量）
     */
    private static void renderPhosphorosBeamTelegraph(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA, dy = inst.paramB, dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.1F) {
            return;
        }
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float flash = t > 0.72F ? (0.85F + 0.15F * Mth.sin(t * Mth.TWO_PI * 12.0F)) : 0.85F;
        float alpha = fadeIn * flash;
        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;

        float nx = dx / len, ny = dy / len, nz = dz / len;
        ps.pushPose();
        Quaternionf rot = ny < -0.9995F
                ? new Quaternionf().rotationX(Mth.PI)
                : new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(nx, ny, nz));
        ps.mulPose(rot);
        Matrix4f m = ps.last().pose();

        // 射线命中半宽视觉通道（宽 26 格激光按 1.35 格半宽，较短酸晶针按 0.55 格）
        float laneHalfW = len > 18.0F ? 1.35F : 0.55F;

        // 1. 中心锁定瞄准光束（随蓄力由宽淡收紧为炽亮准星线）
        float coreR = Mth.lerp(t, laneHalfW * 0.26F, 0.085F);
        drawCylinder(m, vc, 0.0F, len, coreR * 1.9F, 8, primary, alpha * (0.28F + 0.42F * t), alpha * (0.24F + 0.36F * t));
        drawCylinder(m, vc, 0.0F, len, coreR, 6, 0xF8FFFF, alpha * (0.45F + 0.50F * t), alpha * (0.40F + 0.45F * t));

        // 2. 双侧精确命中宽度边界光轨 + 十字警戒带
        float railR = 0.055F;
        for (int side = -1; side <= 1; side += 2) {
            float ox = side * laneHalfW;
            putQuad(m, vc,
                    ox - railR, 0.0F, 0.0F,
                    ox + railR, 0.0F, 0.0F,
                    ox + railR, len, 0.0F,
                    ox - railR, len, 0.0F,
                    accent, alpha * 0.86F);
            putQuad(m, vc,
                    0.0F, 0.0F, ox - railR,
                    0.0F, 0.0F, ox + railR,
                    0.0F, len, ox + railR,
                    0.0F, len, ox - railR,
                    accent, alpha * 0.55F);
        }
        // 半透明通道填充片
        putQuad(m, vc,
                -laneHalfW, 0.0F, 0.0F,
                laneHalfW, 0.0F, 0.0F,
                laneHalfW, len, 0.0F,
                -laneHalfW, len, 0.0F,
                primary, alpha * (0.09F + 0.12F * t));

        // 3. 沿程旋转菱形锁定门（随前摇向中心收紧）
        int gates = Mth.clamp((int) (len / 4.2F), 3, 7);
        for (int i = 0; i < gates; i++) {
            float gy = ((i + 0.5F) / gates) * len;
            float gateR = Mth.lerp(t, laneHalfW * 1.12F, laneHalfW * 0.58F);
            float spin = (i % 2 == 0 ? 1.0F : -1.0F) * t * Mth.TWO_PI * 0.85F + i * 0.6F;
            drawPolygonFrame(m, vc, gy, gateR, 0.085F, 4, spin, (i % 2 == 0) ? accent : primary, alpha * 0.82F);
        }

        // 4. 发射端星盘准星
        drawPhosphorosStarXZ(m, vc, 0.15F, laneHalfW * (1.25F - 0.35F * t), t * 4.5F, accent, 0xF8FFFF, alpha * 0.92F);
        ps.popPose();
    }

    // ------------------------------------------------------------------ 30. 启明星圣骸 · P3 启明星环圣枪光束

    /**
     * paramA = dx, paramB = dy, paramC = dz（起点至终点向量）
     */
    private static void renderPhosphorosStarLance(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float dx = inst.paramA, dy = inst.paramB, dz = inst.paramC;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.1F) {
            return;
        }
        // 爆发瞬亮 + 强劲持续 + 干脆收束
        float env = t < 0.12F ? (0.45F + 0.55F * (t / 0.12F)) : (1.0F - (t - 0.12F) / 0.88F);
        float alpha = Mth.clamp(env * (1.15F - 0.25F * t), 0.0F, 1.0F);
        if (alpha <= 0.015F) {
            return;
        }

        int coreCol = inst.primaryColor;
        int goldCol = inst.secondaryColor;
        float nx = dx / len, ny = dy / len, nz = dz / len;
        ps.pushPose();
        Quaternionf rot = ny < -0.9995F
                ? new Quaternionf().rotationX(Mth.PI)
                : new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(nx, ny, nz));
        ps.mulPose(rot);
        Matrix4f m = ps.last().pose();

        // 1. 三层圣枪棱晶光束（外层耀金护鞘 + 中层青白高能棱柱 + 内核炽白星芯）
        float swell = 1.0F + 0.28F * Mth.sin(Mth.clamp(t * 2.5F, 0.0F, 1.0F) * Mth.PI);
        float shrink = 1.0F - 0.42F * t;
        drawCylinder(m, vc, 0.0F, len, 0.72F * swell * shrink, 8, goldCol, alpha * 0.34F, alpha * 0.42F);
        drawCylinder(m, vc, 0.0F, len, 0.40F * swell * shrink, 8, coreCol, alpha * 0.86F, alpha * 0.90F);
        drawCylinder(m, vc, 0.0F, len, 0.18F * swell * shrink, 6, 0xF8FFFF, alpha * 0.98F, alpha * 0.98F);

        // 2. 双螺旋耀金流光缎带
        int segs = Mth.clamp((int) (len * 1.3F), 10, 24);
        float helixR = (0.68F + 0.35F * t) * shrink;
        float ribW = 0.12F * shrink;
        for (int s = 0; s < 2; s++) {
            int col = (s == 0) ? goldCol : coreCol;
            float phase = s * Mth.PI + t * 11.0F;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs, u1 = (i + 1) / (float) segs;
                float y0 = u0 * len, y1 = u1 * len;
                float a0 = phase + u0 * Mth.TWO_PI * 2.6F;
                float a1 = phase + u1 * Mth.TWO_PI * 2.6F;
                putQuad(m, vc,
                        Mth.cos(a0) * (helixR - ribW), y0, Mth.sin(a0) * (helixR - ribW),
                        Mth.cos(a0) * (helixR + ribW), y0, Mth.sin(a0) * (helixR + ribW),
                        Mth.cos(a1) * (helixR + ribW), y1, Mth.sin(a1) * (helixR + ribW),
                        Mth.cos(a1) * (helixR - ribW), y1, Mth.sin(a1) * (helixR - ribW),
                        col, alpha * 0.84F);
            }
        }

        // 3. 沿枪身高速膨胀的 5 枚八芒启明星环
        for (int i = 0; i < 5; i++) {
            float frac = 0.10F + i * 0.20F;
            float ry = frac * len;
            float rr = (0.85F + 1.15F * t) * (1.05F - 0.08F * i);
            float spin = (i % 2 == 0 ? 1.0F : -1.0F) * (t * 6.5F + i);
            drawPhosphorosStarXZ(m, vc, ry, rr, spin, (i % 2 == 0) ? goldCol : coreCol, 0xF8FFFF, alpha * 0.88F);
            drawRing(m, vc, ry, Math.max(0.05F, rr * 0.86F - 0.10F), rr * 0.86F, 24, goldCol, alpha * 0.72F);
        }

        // 4. 发射口与命中终点双圣殿星爆
        float burstR = (1.15F + 1.45F * t) * alpha;
        drawStar3D(m, vc, 0.0F, 0.15F, 0.0F, burstR * 1.15F, burstR * 0.26F, goldCol, alpha * 0.96F);
        drawStar3D(m, vc, 0.0F, 0.15F, 0.0F, burstR * 0.72F, burstR * 0.18F, 0xF8FFFF, alpha * 0.98F);
        drawStar3D(m, vc, 0.0F, len, 0.0F, burstR * 1.45F, burstR * 0.30F, coreCol, alpha * 0.96F);
        drawStar3D(m, vc, 0.0F, len, 0.0F, burstR * 0.85F, burstR * 0.22F, 0xF8FFFF, alpha * 0.98F);

        ps.popPose();
    }

    // ------------------------------------------------------------------ 31. 启明星圣骸 · P2 沸腾炼金反应酸池

    /**
     * paramA = 精确酸池半径（3.5）, paramB = 模式（<0.5 预警倒计时；>=0.5 沸腾激活期）, paramC = 雾幕高度
     */
    private static void renderPhosphorosAcidPool(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(1.0F, inst.paramA);
        boolean active = inst.paramB >= 0.5F;
        float height = inst.paramC > 0.1F ? inst.paramC : 1.6F;
        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f m = ps.last().pose();

        if (!active) {
            // 预警模式：清晰八角古铜酸液边界 + 收缩倒计时环 + 警戒柱
            float fadeIn = Mth.clamp(t * 4.5F, 0.0F, 1.0F);
            float pulse = 0.76F + 0.24F * Mth.sin(t * Mth.TWO_PI * 6.0F);
            float alpha = fadeIn * pulse;
            // 外边界精确八角炼金框 + 圆形警戒边界
            drawRing(m, vc, 0.08F, Math.max(0.05F, radius - 0.22F), radius, 32, primary, alpha * 0.96F);
            drawPolygonFrame(m, vc, 0.11F, radius * 1.03F, 0.14F, 8, t * 0.8F, accent, alpha * 0.92F);
            // 随前摇填充的底盘警戒区
            drawRing(m, vc, 0.05F, 0.0F, radius * 0.96F, 28, primary, fadeIn * (0.14F + 0.26F * t * t));
            // 向圆心收缩的倒计时亮环
            float shrinkR = Mth.lerp(t, radius * 0.96F, 0.18F);
            drawRing(m, vc, 0.13F, Math.max(0.02F, shrinkR - 0.16F), shrinkR, 28, 0xF4FFD6, fadeIn * 0.92F);
            // 四方位警戒竖柱与星标
            for (int i = 0; i < 4; i++) {
                float ang = i * Mth.HALF_PI + t * 0.6F;
                float px = Mth.cos(ang) * radius;
                float pz = Mth.sin(ang) * radius;
                drawDiamondPrism3D(m, vc, px, 0.65F + 0.25F * t, pz, 0.18F, 0.55F, accent, 0xF4FFD6, alpha * 0.90F);
            }
            return;
        }

        // 沸腾激活模式：持续 5 秒明确展示 3.5 格危险边界 + 沸腾酸液池 + 上升酸泡
        float fadeIn = Mth.clamp(t * 10.0F, 0.0F, 1.0F);
        float fadeOut = t > 0.88F ? Mth.clamp((1.0F - t) / 0.12F, 0.0F, 1.0F) : 1.0F;
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.015F) {
            return;
        }
        float phase = t * Mth.TWO_PI * 7.5F;

        // 1. 精确 3.5 格伤害外边界：外侧古铜机械警戒圈 + 内侧起伏腐蚀酸环
        drawRing(m, vc, 0.10F, Math.max(0.05F, radius - 0.18F), radius + 0.04F, 36, accent, alpha * 0.95F);
        drawAcidCausticRingXZ(m, vc, 0.12F, radius - 0.16F, 0.14F, 10, 0.24F, phase, primary, alpha * 0.92F);

        // 2. 沸腾酸液半透明底池 + 缓慢旋转的炼金六芒反应符文
        drawRing(m, vc, 0.06F, 0.0F, radius * 0.95F, 32, primary, alpha * (0.24F + 0.06F * Mth.sin(phase)));
        drawPolygonFrame(m, vc, 0.09F, radius * 0.68F, 0.11F, 6, phase * 0.12F, accent, alpha * 0.72F);
        drawPolygonFrame(m, vc, 0.09F, radius * 0.68F, 0.11F, 6, -phase * 0.12F + Mth.PI / 6.0F, 0xF4FFD6, alpha * 0.60F);

        // 3. 周边升腾半透明酸雾围栏（0.8 格高，明确标识池边）
        drawCylinder(m, vc, 0.06F, height * 0.52F, radius, 24, primary, alpha * 0.34F, 0.0F);

        // 4. 池内循环上浮破裂的 6 枚 3D 沸腾酸泡
        for (int i = 0; i < 6; i++) {
            float cycle = (t * 4.5F + i / 6.0F) % 1.0F;
            float ang = i * (Mth.TWO_PI / 6.0F) + (float) Math.floor(t * 4.5F + i / 6.0F) * 1.1F;
            float dist = radius * (0.22F + 0.56F * ((i * 37 % 10) / 10.0F));
            float by = 0.15F + cycle * height * 0.85F;
            float br = (0.18F + 0.24F * Mth.sin(cycle * Mth.PI));
            drawAcidBubble3D(m, vc, Mth.cos(ang) * dist, by, Mth.sin(ang) * dist,
                    br, primary, 0xF4FFD6, alpha * (1.0F - cycle * 0.65F) * 0.88F);
        }
    }

    // ------------------------------------------------------------------ 32. 启明星圣骸 · 圣殿星盘领域与全向大招范围预警

    /**
     * paramA = 精确伤害/领域半径, paramB = 中央圣殿光柱高度, paramC = 风格（0=蚀金星盘, 1=启明圣环, 2=NOVA_CAST全向大招精准边界）
     */
    private static void renderPhosphorosAstrolabeDomain(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float radius = Math.max(1.5F, inst.paramA);
        float columnH = inst.paramB;
        boolean isNova = inst.paramC >= 1.5F;
        float fadeIn = Mth.clamp(t * 5.0F, 0.0F, 1.0F);
        float fadeOut = isNova ? 1.0F : (t > 0.82F ? Mth.clamp((1.0F - t) / 0.18F, 0.0F, 1.0F) : 1.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        float spin = t * Mth.TWO_PI * (isNova ? 1.4F : 0.75F);
        Matrix4f m = ps.last().pose();

        // 1. 精确外边界双光环 + 16 刻度星盘标尺 + 外边界半透明光幕（NOVA_CAST 让 36 格内玩家清晰看见危险边界）
        float outerBand = Mth.clamp(radius * 0.032F, 0.18F, 0.85F);
        float outerPulse = isNova ? (0.80F + 0.20F * Mth.sin(t * Mth.TWO_PI * 10.0F)) : 0.90F;
        drawRing(m, vc, 0.10F, Math.max(0.05F, radius - outerBand), radius, 56, accent, alpha * 0.94F * outerPulse);
        drawSegmentedRing(m, vc, 0.14F, Math.max(0.05F, radius - outerBand * 1.9F), radius - outerBand * 1.15F,
                16, 0.62F, spin * 0.4F, primary, alpha * 0.88F);
        for (int i = 0; i < 16; i++) {
            float ang = spin * 0.25F + i * (Mth.TWO_PI / 16.0F);
            boolean major = (i % 2 == 0);
            drawRadialBar(m, vc, 0.13F, radius * (major ? 0.88F : 0.93F), radius * 1.03F,
                    major ? 0.12F : 0.07F, ang, major ? 0xF8FFFF : accent, alpha * 0.86F);
        }
        if (isNova) {
            // 外边界垂直透明警戒光墙（高 2.8 格，让远处一眼识别是否在大招覆盖区）
            drawCylinder(m, vc, 0.06F, 2.8F * (0.55F + 0.45F * t), radius, 48, primary,
                    alpha * (0.22F + 0.22F * t), 0.0F);
            // 随 3s 蓄力进度 0→1 从中心向外扩散至精确外边界的倒计时毁灭环！
            float progR = Mth.lerp(t, 1.2F, radius);
            float progBand = Math.max(0.55F, radius * 0.045F);
            drawRing(m, vc, 0.16F, Math.max(0.05F, progR - progBand), progR, 48, 0xF8FFFF, alpha * 0.92F);
            drawRing(m, vc, 0.06F, 0.0F, progR, 40, primary, alpha * (0.07F + 0.11F * t));
        }

        // 2. Boss 脚下中心八芒启明星星盘（即使大招半径 36 格，中心星盘也保持 5.5~8.5 格的精致圣殿比例）
        float coreAstrolabeR = Math.min(radius * 0.86F, isNova ? 8.8F : radius * 0.86F);
        drawPhosphorosStarXZ(m, vc, 0.15F, coreAstrolabeR, spin, accent, 0xF8FFFF, alpha * 0.94F);
        drawPhosphorosStarXZ(m, vc, 0.12F, coreAstrolabeR * 0.72F, -spin * 1.35F + Mth.PI / 8.0F, primary, accent, alpha * 0.82F);
        drawPolygonFrame(m, vc, 0.13F, coreAstrolabeR * 0.96F, 0.16F, 8, -spin * 0.7F, accent, alpha * 0.88F);

        // 3. 三轴立体旋转浑天仪光环（环绕 Boss 蓄力）
        float armillaryR = Math.min(radius * 0.58F, isNova ? 6.2F : radius * 0.65F);
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(0.0F, 2.8F + (isNova ? t * 1.6F : 0.35F * Mth.sin(spin)), 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1.0F : -1.0F) * t * (isNova ? 260.0F : 110.0F)));
            ps.mulPose(Axis.XP.rotationDegrees(i == 0 ? 34.0F : -34.0F));
            drawRing(ps.last().pose(), vc, 0.0F, armillaryR - 0.16F, armillaryR, 32,
                    (i == 0) ? accent : primary, alpha * 0.78F);
            ps.popPose();
        }

        // 4. 中央圣殿光柱与 8 枚升腾棱晶碎片
        if (columnH > 0.2F) {
            float colR = Mth.clamp(coreAstrolabeR * 0.22F, 0.55F, 2.2F) * (isNova ? (0.65F + 0.55F * t) : 1.0F);
            drawCylinder(m, vc, 0.05F, columnH, colR * 1.45F, 12, primary, alpha * (isNova ? (0.24F + 0.32F * t) : 0.26F), 0.02F);
            drawCylinder(m, vc, 0.05F, columnH * 1.08F, colR * 0.58F, 8, 0xF8FFFF, alpha * (isNova ? (0.36F + 0.45F * t) : 0.34F), 0.04F);
            for (int i = 0; i < 8; i++) {
                float cycle = (t * 1.6F + i / 8.0F) % 1.0F;
                float ang = i * (Mth.TWO_PI / 8.0F) + spin * 0.6F;
                float pr = coreAstrolabeR * (0.85F - 0.35F * cycle);
                float py = 0.4F + cycle * Math.min(columnH * 0.75F, 7.5F);
                drawDiamondPrism3D(m, vc, Mth.cos(ang) * pr, py, Mth.sin(ang) * pr,
                        0.20F, 0.62F, (i % 2 == 0) ? accent : primary, 0xF8FFFF, alpha * Mth.sin(cycle * Mth.PI) * 0.90F);
            }
        }
    }

    // ------------------------------------------------------------------ 33. 启明星圣骸 · 全向终极耀斑绽放

    /**
     * paramA = 最大冲击波半径（大招 36.0）, paramB = 贯天圣殿光柱高度, paramC = 阶段（1/2/3）
     */
    private static void renderPhosphorosNovaFlare(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(4.0F, inst.paramA);
        float pillarH = inst.paramB > 0.5F ? inst.paramB : 24.0F;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float curR = Mth.lerp(ease, 1.4F, maxR);
        float alpha = (1.0F - t) * (1.0F - t * 0.22F);
        if (alpha <= 0.015F) {
            return;
        }

        int primary = inst.primaryColor;
        int accent = inst.secondaryColor;
        Matrix4f baseM = ps.last().pose();

        // 1. 高速扫过精确最大半径的双层耀斑冲击墙
        float bandW = Math.max(0.85F, maxR * 0.095F * (1.0F - t * 0.45F));
        float wallH = Mth.clamp(maxR * 0.14F, 1.6F, 4.8F) * (1.0F - t * 0.45F);
        drawRing(baseM, vc, 0.12F, Math.max(0.08F, curR - bandW), curR, 56, primary, alpha * 0.88F);
        drawRing(baseM, vc, 0.18F, Math.max(0.08F, curR - bandW * 0.32F), curR + 0.12F, 56, 0xF8FFFF, alpha * 0.96F);
        drawCylinder(baseM, vc, 0.08F, wallH, curR, 44, accent, alpha * 0.52F, 0.0F);
        drawCylinder(baseM, vc, 0.08F, wallH * 0.62F, curR * 0.84F, 36, primary, alpha * 0.40F, 0.0F);

        // 2. 地面八芒启明圣殿大星芒（沿冲击波一同扩张旋转）
        drawPhosphorosStarXZ(baseM, vc, 0.20F, curR * 0.88F, t * 1.6F, accent, 0xF8FFFF, alpha * 0.92F);
        drawPhosphorosStarXZ(baseM, vc, 0.16F, curR * 0.62F, -t * 2.2F + Mth.PI / 8.0F, primary, accent, alpha * 0.84F);

        // 3. 三轴立体浑天仪爆裂光环（极具辨识度的圣骸标志！）
        float armR = Math.min(curR * 0.65F, 16.0F);
        float[][] tilts = {{28.0F, 0.0F}, {-32.0F, 45.0F}, {62.0F, -35.0F}};
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            ps.translate(0.0F, 2.6F + ease * 2.8F, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees((i % 2 == 0 ? 1.0F : -1.0F) * t * 180.0F + i * 55.0F));
            ps.mulPose(Axis.XP.rotationDegrees(tilts[i][0]));
            ps.mulPose(Axis.ZP.rotationDegrees(tilts[i][1]));
            float rRing = armR * (1.0F - i * 0.16F);
            drawRing(ps.last().pose(), vc, 0.0F, Math.max(0.1F, rRing - 0.34F), rRing, 36,
                    (i == 0) ? 0xF8FFFF : ((i == 1) ? accent : primary), alpha * 0.82F);
            ps.popPose();
        }

        // 4. 贯天圣殿光柱 + 双螺旋耀金光带
        float env = t < 0.15F ? (t / 0.15F) : (1.0F - (t - 0.15F) / 0.85F);
        float easeEnv = env * env;
        float colR = Mth.clamp(maxR * 0.10F, 0.9F, 3.4F) * (0.75F + 0.55F * ease) * (1.0F - 0.45F * t);
        float curH = pillarH * (0.45F + 0.55F * ease);
        drawCylinder(baseM, vc, 0.0F, curH, colR * 1.45F, 16, primary, 0.44F * easeEnv, 0.04F * easeEnv);
        drawCylinder(baseM, vc, 0.0F, curH * 1.06F, colR * 0.78F, 12, accent, 0.80F * easeEnv, 0.14F * easeEnv);
        drawCylinder(baseM, vc, 0.0F, curH * 1.10F, colR * 0.36F, 8, 0xF8FFFF, 0.96F * easeEnv, 0.16F * easeEnv);

        int helixSegs = 14;
        float ribW = Math.max(0.16F, colR * 0.24F);
        for (int s = 0; s < 2; s++) {
            int col = (s == 0) ? accent : primary;
            float phase = s * Mth.PI + t * Mth.TWO_PI * 2.2F;
            for (int i = 0; i < helixSegs; i++) {
                float u0 = i / (float) helixSegs, u1 = (i + 1) / (float) helixSegs;
                float y0 = u0 * curH, y1 = u1 * curH;
                float hr0 = colR * (1.65F - 0.45F * u0);
                float hr1 = colR * (1.65F - 0.45F * u1);
                float a0 = phase + u0 * Mth.TWO_PI * 1.8F;
                float a1 = phase + u1 * Mth.TWO_PI * 1.8F;
                putQuad(baseM, vc,
                        Mth.cos(a0) * hr0, y0 - ribW, Mth.sin(a0) * hr0,
                        Mth.cos(a0) * hr0, y0 + ribW, Mth.sin(a0) * hr0,
                        Mth.cos(a1) * hr1, y1 + ribW, Mth.sin(a1) * hr1,
                        Mth.cos(a1) * hr1, y1 - ribW, Mth.sin(a1) * hr1,
                        col, 0.76F * easeEnv * (1.0F - u0 * 0.65F));
            }
        }

        // 5. 12 枚向外上方疾飞的 3D 圣瓷棱晶
        for (int i = 0; i < 12; i++) {
            float ang = i * (Mth.TWO_PI / 12.0F) + t * 0.55F;
            float dist = curR * (0.42F + 0.44F * ((i % 3) / 2.0F));
            float py = 0.8F + ease * (2.6F + (i % 4) * 1.6F);
            drawDiamondPrism3D(baseM, vc, Mth.cos(ang) * dist, py, Mth.sin(ang) * dist,
                    0.34F * (1.0F - t * 0.35F), 1.15F * (1.0F - t * 0.30F),
                    (i % 2 == 0) ? primary : accent, 0xF8FFFF, alpha * 0.90F);
        }
    }

    // ------------------------------------------------------------------ 公共启明星圣盘与菱晶原语（供阿佛洛狄忒渲染层复用）

    /**
     * 在水平 XZ 平面绘制一枚锐利的八芒启明星盘（4 主长芒 + 4 副短芒 + 镂空核心环）。
     */
    public static void drawPhosphorosStarXZ(Matrix4f m, VertexConsumer vc, float y,
                                            float outerR, float rotOffset,
                                            int primaryRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || outerR <= 0.04F) {
            return;
        }
        float innerR = outerR * 0.28F;
        drawRing(m, vc, y, innerR * 0.72F, innerR, 20, primaryRgb, alpha * 0.90F);
        for (int i = 0; i < 8; i++) {
            boolean major = (i % 2 == 0);
            float ang = rotOffset + i * (Mth.TWO_PI / 8.0F);
            float tipR = major ? outerR : outerR * 0.66F;
            float halfW = outerR * (major ? 0.085F : 0.062F);
            float dx = Mth.cos(ang), dz = Mth.sin(ang);
            float px = -dz * halfW, pz = dx * halfW;
            float midR = innerR * 1.12F;
            putQuad(m, vc,
                    dx * (innerR * 0.85F), y, dz * (innerR * 0.85F),
                    dx * midR + px, y, dz * midR + pz,
                    dx * tipR, y, dz * tipR,
                    dx * midR - px, y, dz * midR - pz,
                    primaryRgb, alpha * (major ? 0.92F : 0.76F));
            if (major) {
                float cHalf = halfW * 0.45F;
                float cpx = -dz * cHalf, cpz = dx * cHalf;
                putQuad(m, vc,
                        dx * (innerR * 0.90F), y + 0.015F, dz * (innerR * 0.90F),
                        dx * midR + cpx, y + 0.015F, dz * midR + cpz,
                        dx * (tipR * 0.82F), y + 0.015F, dz * (tipR * 0.82F),
                        dx * midR - cpx, y + 0.015F, dz * midR - cpz,
                        coreRgb, alpha * 0.95F);
            }
        }
    }

    /**
     * 在垂直 XY 平面绘制一枚锐利的八芒启明星盘（适用于阿佛洛狄忒冠冕、胸核、掌心施法阵与背部星环）。
     */
    public static void drawPhosphorosStarXY(Matrix4f m, VertexConsumer vc,
                                            float cx, float cy, float cz,
                                            float outerR, float rotZ,
                                            int primaryRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || outerR <= 0.04F) {
            return;
        }
        float innerR = outerR * 0.28F;
        drawRingXY(m, vc, cx, cy, cz, innerR * 0.72F, innerR, 20, primaryRgb, alpha * 0.90F);
        for (int i = 0; i < 8; i++) {
            boolean major = (i % 2 == 0);
            float ang = rotZ + i * (Mth.TWO_PI / 8.0F);
            float tipR = major ? outerR : outerR * 0.66F;
            float halfW = outerR * (major ? 0.088F : 0.064F);
            float dx = Mth.cos(ang), dy = Mth.sin(ang);
            float px = -dy * halfW, py = dx * halfW;
            float midR = innerR * 1.12F;
            putQuad(m, vc,
                    cx + dx * (innerR * 0.85F), cy + dy * (innerR * 0.85F), cz,
                    cx + dx * midR + px, cy + dy * midR + py, cz,
                    cx + dx * tipR, cy + dy * tipR, cz,
                    cx + dx * midR - px, cy + dy * midR - py, cz,
                    primaryRgb, alpha * (major ? 0.92F : 0.76F));
            if (major) {
                float cHalf = halfW * 0.45F;
                float cpx = -dy * cHalf, cpy = dx * cHalf;
                putQuad(m, vc,
                        cx + dx * (innerR * 0.90F), cy + dy * (innerR * 0.90F), cz - 0.01F,
                        cx + dx * midR + cpx, cy + dy * midR + cpy, cz - 0.01F,
                        cx + dx * (tipR * 0.82F), cy + dy * (tipR * 0.82F), cz - 0.01F,
                        cx + dx * midR - cpx, cy + dy * midR - cpy, cz - 0.01F,
                        coreRgb, alpha * 0.96F);
            }
        }
    }

    /**
     * 在局部空间绘制一枚立体 3D 菱形圣瓷棱晶（上下双尖四棱锥 + 内核亮芯，任意视角均锐利发光）。
     */
    public static void drawDiamondPrism3D(Matrix4f m, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float halfW, float halfH,
                                          int outerRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || halfW <= 0.01F || halfH <= 0.02F) {
            return;
        }
        // XY 菱形
        putQuad(m, vc, cx, cy + halfH, cz, cx + halfW, cy, cz, cx, cy - halfH, cz, cx - halfW, cy, cz, outerRgb, alpha * 0.88F);
        // ZY 菱形
        putQuad(m, vc, cx, cy + halfH, cz, cx, cy, cz + halfW, cx, cy - halfH, cz, cx, cy, cz - halfW, outerRgb, alpha * 0.88F);
        // 内核白亮芯
        float cw = halfW * 0.48F, ch = halfH * 0.56F;
        putQuad(m, vc, cx, cy + ch, cz, cx + cw, cy, cz, cx, cy - ch, cz, cx - cw, cy, cz, coreRgb, alpha * 0.96F);
        putQuad(m, vc, cx, cy + ch, cz, cx, cy, cz + cw, cx, cy - ch, cz, cx, cy, cz - cw, coreRgb, alpha * 0.96F);
    }

    // ------------------------------------------------------------------ 公共紫绿酸液几何绘制原语（可供阿佛洛狄忒渲染层复用）

    /**
     * 在水平 XZ 平面绘制一圈流动的波浪酸蚀环（双谐波合成有机液态边缘起伏）。
     */
    public static void drawAcidCausticRingXZ(Matrix4f m, VertexConsumer vc, float y,
                                             float baseR, float waveAmp, int lobes, float bandWidth,
                                             float phase, int rgb, float alpha) {
        if (alpha <= 0.01F || baseR <= 0.04F || lobes < 3) {
            return;
        }
        int segs = Math.max(32, lobes * 5);
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = f0 * Mth.TWO_PI;
            float a1 = f1 * Mth.TWO_PI;
            float w0 = 0.65F * Mth.sin(a0 * lobes + phase) + 0.35F * Mth.sin(a0 * (lobes + 3) - phase * 1.4F);
            float w1 = 0.65F * Mth.sin(a1 * lobes + phase) + 0.35F * Mth.sin(a1 * (lobes + 3) - phase * 1.4F);
            float rOut0 = baseR + waveAmp * w0;
            float rOut1 = baseR + waveAmp * w1;
            float rIn0 = Math.max(0.02F, rOut0 - bandWidth * (0.72F + 0.28F * Mth.cos(a0 * lobes - phase)));
            float rIn1 = Math.max(0.02F, rOut1 - bandWidth * (0.72F + 0.28F * Mth.cos(a1 * lobes - phase)));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * rIn0, y, s0 * rIn0,
                    c0 * rOut0, y, s0 * rOut0,
                    c1 * rOut1, y, s1 * rOut1,
                    c1 * rIn1, y, s1 * rIn1,
                    rgb, alpha);
        }
    }

    /**
     * 在垂直 XY 平面绘制一圈流动的波浪酸蚀环（适用于胸口硫晶核、掌心聚能与法阵竖环）。
     */
    public static void drawAcidCausticRingXY(Matrix4f m, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             float baseR, float waveAmp, int lobes, float bandWidth,
                                             float phase, int rgb, float alpha) {
        if (alpha <= 0.01F || baseR <= 0.04F || lobes < 3) {
            return;
        }
        int segs = Math.max(28, lobes * 5);
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = f0 * Mth.TWO_PI;
            float a1 = f1 * Mth.TWO_PI;
            float w0 = 0.65F * Mth.sin(a0 * lobes + phase) + 0.35F * Mth.sin(a0 * (lobes + 2) - phase * 1.3F);
            float w1 = 0.65F * Mth.sin(a1 * lobes + phase) + 0.35F * Mth.sin(a1 * (lobes + 2) - phase * 1.3F);
            float rOut0 = baseR + waveAmp * w0;
            float rOut1 = baseR + waveAmp * w1;
            float rIn0 = Math.max(0.02F, rOut0 - bandWidth * (0.72F + 0.28F * Mth.cos(a0 * lobes - phase)));
            float rIn1 = Math.max(0.02F, rOut1 - bandWidth * (0.72F + 0.28F * Mth.cos(a1 * lobes - phase)));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx + c0 * rIn0, cy + s0 * rIn0, cz,
                    cx + c0 * rOut0, cy + s0 * rOut0, cz,
                    cx + c1 * rOut1, cy + s1 * rOut1, cz,
                    cx + c1 * rIn1, cy + s1 * rIn1, cz,
                    rgb, alpha);
        }
    }

    /**
     * 在局部空间绘制一枚立体 3D 发光沸腾酸泡（三轴正交中空发光泡环 + 顶光高光星点）。
     */
    public static void drawAcidBubble3D(Matrix4f m, VertexConsumer vc,
                                        float cx, float cy, float cz,
                                        float radius, int rimRgb, int highlightRgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.025F) {
            return;
        }
        float innerR = radius * 0.68F;
        int segs = 12;
        // XY 环
        drawRingXY(m, vc, cx, cy, cz, innerR, radius, segs, rimRgb, alpha * 0.82F);
        // ZY 环 + XZ 环
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx, cy + s0 * innerR, cz + c0 * innerR,
                    cx, cy + s0 * radius, cz + c0 * radius,
                    cx, cy + s1 * radius, cz + c1 * radius,
                    cx, cy + s1 * innerR, cz + c1 * innerR,
                    rimRgb, alpha * 0.78F);
            putQuad(m, vc,
                    cx + c0 * innerR, cy, cz + s0 * innerR,
                    cx + c0 * radius, cy, cz + s0 * radius,
                    cx + c1 * radius, cy, cz + s1 * radius,
                    cx + c1 * innerR, cy, cz + s1 * innerR,
                    rimRgb, alpha * 0.64F);
        }
        // 左上角液体高光反光点
        float glintR = radius * 0.28F;
        drawStar3D(m, vc, cx - radius * 0.30F, cy + radius * 0.32F, cz,
                glintR, glintR * 0.38F, highlightRgb, alpha * 0.92F);
    }

    /**
     * 在局部空间绘制一滴立体 3D 酸液液滴（双正交水滴轮廓 + 液芯高光）。
     */
    public static void drawAcidDroplet3D(Matrix4f m, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float halfW, float height,
                                         int bodyRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || halfW <= 0.01F || height <= 0.02F) {
            return;
        }
        float yBot = cy - height * 0.35F;
        float yMid = cy + height * 0.05F;
        float yTop = cy + height * 0.65F;
        float midW = halfW * 0.86F;
        // XY 平面水滴
        putQuad(m, vc,
                cx, yBot, cz,
                cx + midW, yMid, cz,
                cx, yTop, cz,
                cx - midW, yMid, cz,
                bodyRgb, alpha * 0.88F);
        // ZY 平面水滴
        putQuad(m, vc,
                cx, yBot, cz,
                cx, yMid, cz + midW,
                cx, yTop, cz,
                cx, yMid, cz - midW,
                bodyRgb, alpha * 0.88F);
        // 内核亮芯
        float cw = midW * 0.45F;
        putQuad(m, vc,
                cx, yBot + height * 0.14F, cz,
                cx + cw, yMid, cz,
                cx, yTop - height * 0.20F, cz,
                cx - cw, yMid, cz,
                coreRgb, alpha * 0.92F);
        putQuad(m, vc,
                cx, yBot + height * 0.14F, cz,
                cx, yMid, cz + cw,
                cx, yTop - height * 0.20F, cz,
                cx, yMid, cz - cw,
                coreRgb, alpha * 0.92F);
    }

    // ------------------------------------------------------------------ 公共奇幻云朵几何绘制原语（可供云鲸渲染层复用）

    /**
     * 在水平 XZ 平面绘制一圈蓬松的云瓣花环（使用 {@code |sin|} 雕刻圆润云朵弧凸与柔凹）。
     */
    public static void drawCloudWreathXZ(Matrix4f m, VertexConsumer vc, float y,
                                         float baseR, float lobeAmp, int lobes, float bandWidth,
                                         float rotOffset, int rgb, float alpha) {
        if (alpha <= 0.01F || baseR <= 0.05F || lobes < 3) {
            return;
        }
        int segs = Math.max(36, lobes * 6);
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = rotOffset + f0 * Mth.TWO_PI;
            float a1 = rotOffset + f1 * Mth.TWO_PI;
            float bump0 = Math.abs(Mth.sin(f0 * Mth.PI * lobes));
            float bump1 = Math.abs(Mth.sin(f1 * Mth.PI * lobes));
            float rOut0 = baseR + lobeAmp * (0.25F + 0.75F * bump0);
            float rOut1 = baseR + lobeAmp * (0.25F + 0.75F * bump1);
            float rIn0 = Math.max(0.03F, baseR - bandWidth * (0.65F + 0.35F * bump0));
            float rIn1 = Math.max(0.03F, baseR - bandWidth * (0.65F + 0.35F * bump1));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    c0 * rIn0, y, s0 * rIn0,
                    c0 * rOut0, y, s0 * rOut0,
                    c1 * rOut1, y, s1 * rOut1,
                    c1 * rIn1, y, s1 * rIn1,
                    rgb, alpha);
        }
    }

    /**
     * 在垂直 XY 平面绘制一圈蓬松的奇幻云瓣光环（适用于云鲸冠冕光环、尾部散热口与背气囊光晕）。
     */
    public static void drawCloudWreathXY(Matrix4f m, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float baseR, float lobeAmp, int lobes, float bandWidth,
                                         float rotZ, int rgb, float alpha) {
        if (alpha <= 0.01F || baseR <= 0.04F || lobes < 3) {
            return;
        }
        int segs = Math.max(32, lobes * 6);
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = rotZ + f0 * Mth.TWO_PI;
            float a1 = rotZ + f1 * Mth.TWO_PI;
            float bump0 = Math.abs(Mth.sin(f0 * Mth.PI * lobes));
            float bump1 = Math.abs(Mth.sin(f1 * Mth.PI * lobes));
            float rOut0 = baseR + lobeAmp * (0.25F + 0.75F * bump0);
            float rOut1 = baseR + lobeAmp * (0.25F + 0.75F * bump1);
            float rIn0 = Math.max(0.02F, baseR - bandWidth * (0.65F + 0.35F * bump0));
            float rIn1 = Math.max(0.02F, baseR - bandWidth * (0.65F + 0.35F * bump1));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx + c0 * rIn0, cy + s0 * rIn0, cz,
                    cx + c0 * rOut0, cy + s0 * rOut0, cz,
                    cx + c1 * rOut1, cy + s1 * rOut1, cz,
                    cx + c1 * rIn1, cy + s1 * rIn1, cz,
                    rgb, alpha);
        }
    }

    /**
     * 在局部空间绘制一朵轻盈蓬松的 3D 立体奇幻积云团（三轴正交多瓣云朵 + 顶光白芯，任意视角均立体饱满）。
     */
    public static void drawCloudPuff3D(Matrix4f m, VertexConsumer vc,
                                       float cx, float cy, float cz,
                                       float radius, int primaryRgb, int highlightRgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.03F) {
            return;
        }
        // 用柔和的八边形多瓣轮廓在 XY / ZY / XZ 三个平面叠出立体云团体积感
        drawCloudLobePlane(m, vc, cx, cy, cz, radius, 0, primaryRgb, alpha * 0.72F);
        drawCloudLobePlane(m, vc, cx, cy, cz, radius, 1, primaryRgb, alpha * 0.72F);
        drawCloudLobePlane(m, vc, cx, cy - radius * 0.08F, cz, radius * 0.88F, 2, primaryRgb, alpha * 0.56F);
        // 顶部柔和向阳白芯
        drawCloudLobePlane(m, vc, cx, cy + radius * 0.14F, cz, radius * 0.56F, 0, highlightRgb, alpha * 0.82F);
        drawCloudLobePlane(m, vc, cx, cy + radius * 0.14F, cz, radius * 0.56F, 1, highlightRgb, alpha * 0.82F);
    }

    /** planeAxis: 0 = XY 竖直云朵, 1 = ZY 竖直云朵, 2 = XZ 水平云底 */
    private static void drawCloudLobePlane(Matrix4f m, VertexConsumer vc,
                                           float cx, float cy, float cz,
                                           float radius, int planeAxis, int rgb, float alpha) {
        int segs = 12;
        for (int i = 0; i < segs; i += 2) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float a2 = (i + 2) * Mth.TWO_PI / segs;
            // 顶部圆润隆起、底部微微托平的积云轮廓系数
            float r0 = cloudSilhouetteRadius(a0, radius, planeAxis == 2);
            float r1 = cloudSilhouetteRadius(a1, radius, planeAxis == 2);
            float r2 = cloudSilhouetteRadius(a2, radius, planeAxis == 2);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float c2 = Mth.cos(a2), s2 = Mth.sin(a2);
            if (planeAxis == 0) {
                putQuad(m, vc,
                        cx, cy, cz,
                        cx + c0 * r0 * 1.18F, cy + s0 * r0 * 0.86F, cz,
                        cx + c1 * r1 * 1.18F, cy + s1 * r1 * 0.86F, cz,
                        cx + c2 * r2 * 1.18F, cy + s2 * r2 * 0.86F, cz,
                        rgb, alpha);
            } else if (planeAxis == 1) {
                putQuad(m, vc,
                        cx, cy, cz,
                        cx, cy + s0 * r0 * 0.86F, cz + c0 * r0 * 1.18F,
                        cx, cy + s1 * r1 * 0.86F, cz + c1 * r1 * 1.18F,
                        cx, cy + s2 * r2 * 0.86F, cz + c2 * r2 * 1.18F,
                        rgb, alpha);
            } else {
                putQuad(m, vc,
                        cx, cy, cz,
                        cx + c0 * r0, cy, cz + s0 * r0,
                        cx + c1 * r1, cy, cz + s1 * r1,
                        cx + c2 * r2, cy, cz + s2 * r2,
                        rgb, alpha);
            }
        }
    }

    private static float cloudSilhouetteRadius(float angle, float baseR, boolean horizontal) {
        float lobes = 0.82F + 0.24F * Math.abs(Mth.sin(angle * 2.5F));
        if (!horizontal && Mth.sin(angle) < -0.15F) {
            // 竖直视角云朵底部更平展，像软绵绵的积云
            lobes *= 0.78F;
        }
        return baseR * lobes;
    }

    // ------------------------------------------------------------------ 公共冰火（雪花与日冕）几何绘制原语（可供实体渲染层复用）

    /**
     * 在水平 XZ 平面绘制一枚六角树枝状雪花（6 主枝 + 2 层对称 V 形分枝 + 六角晶核）。
     */
    public static void drawSnowflakeXZ(Matrix4f m, VertexConsumer vc, float y,
                                       float radius, float rotOffset,
                                       int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.04F) {
            return;
        }
        float armHalfW = Mth.clamp(radius * 0.036F, 0.014F, 0.14F);
        float branchHalfW = armHalfW * 0.72F;
        // 中心六角晶核框
        drawPolygonFrame(m, vc, y, radius * 0.28F, armHalfW * 1.4F, 6, rotOffset, rgb, alpha * 0.92F);

        for (int i = 0; i < 6; i++) {
            float ang = rotOffset + i * (Mth.TWO_PI / 6.0F);
            float dx = Mth.cos(ang);
            float dz = Mth.sin(ang);
            // 主晶枝
            drawLineBarXZ(m, vc, y, 0.0F, 0.0F, dx * radius, dz * radius, armHalfW, rgb, alpha);

            // 两层对称 V 形分枝（0.42R 与 0.70R 处，各向两侧 60° 伸展）
            for (int tier = 0; tier < 2; tier++) {
                float startFrac = tier == 0 ? 0.42F : 0.70F;
                float branchLen = radius * (tier == 0 ? 0.32F : 0.22F);
                float bx0 = dx * (radius * startFrac);
                float bz0 = dz * (radius * startFrac);
                for (int side = -1; side <= 1; side += 2) {
                    float bang = ang + side * (Mth.PI / 3.0F);
                    float bx1 = bx0 + Mth.cos(bang) * branchLen;
                    float bz1 = bz0 + Mth.sin(bang) * branchLen;
                    drawLineBarXZ(m, vc, y, bx0, bz0, bx1, bz1, branchHalfW, rgb, alpha * 0.88F);
                }
            }
        }
    }

    /**
     * 在垂直 XY 平面绘制一枚六角树枝状雪花（适合背部悬空霜雪光轮、法杖端饰与立体爆发）。
     */
    public static void drawSnowflakeXY(Matrix4f m, VertexConsumer vc,
                                       float cx, float cy, float cz,
                                       float radius, float rotZ,
                                       int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.04F) {
            return;
        }
        float armHalfW = Mth.clamp(radius * 0.038F, 0.012F, 0.12F);
        float branchHalfW = armHalfW * 0.72F;

        // 中心六角晶核框
        float coreOut = radius * 0.28F;
        float coreIn = Math.max(0.01F, coreOut - armHalfW * 1.5F);
        for (int i = 0; i < 6; i++) {
            float a0 = rotZ + i * (Mth.TWO_PI / 6.0F);
            float a1 = rotZ + (i + 1) * (Mth.TWO_PI / 6.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            putQuad(m, vc,
                    cx + c0 * coreIn, cy + s0 * coreIn, cz,
                    cx + c0 * coreOut, cy + s0 * coreOut, cz,
                    cx + c1 * coreOut, cy + s1 * coreOut, cz,
                    cx + c1 * coreIn, cy + s1 * coreIn, cz,
                    rgb, alpha * 0.92F);
        }

        for (int i = 0; i < 6; i++) {
            float ang = rotZ + i * (Mth.TWO_PI / 6.0F);
            float dx = Mth.cos(ang);
            float dy = Mth.sin(ang);
            drawLineBarXY(m, vc, cz, cx, cy, cx + dx * radius, cy + dy * radius, armHalfW, rgb, alpha);

            for (int tier = 0; tier < 2; tier++) {
                float startFrac = tier == 0 ? 0.42F : 0.70F;
                float branchLen = radius * (tier == 0 ? 0.32F : 0.22F);
                float bx0 = cx + dx * (radius * startFrac);
                float by0 = cy + dy * (radius * startFrac);
                for (int side = -1; side <= 1; side += 2) {
                    float bang = ang + side * (Mth.PI / 3.0F);
                    float bx1 = bx0 + Mth.cos(bang) * branchLen;
                    float by1 = by0 + Mth.sin(bang) * branchLen;
                    drawLineBarXY(m, vc, cz, bx0, by0, bx1, by1, branchHalfW, rgb, alpha * 0.88F);
                }
            }
        }
    }

    /**
     * 在水平 XZ 平面绘制一轮烈焰日冕（内光环 + 长短交替的尖锐日珥火芒）。
     */
    public static void drawSolarCoronaXZ(Matrix4f m, VertexConsumer vc, float y,
                                         float innerR, float outerR, int rays, float rotOffset,
                                         int primaryRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR || rays < 4) {
            return;
        }
        float rimW = Math.max(0.03F, (outerR - innerR) * 0.24F);
        drawRing(m, vc, y, Math.max(0.02F, innerR - rimW), innerR, Math.max(24, rays * 2), primaryRgb, alpha * 0.88F);

        float step = Mth.TWO_PI / rays;
        for (int i = 0; i < rays; i++) {
            boolean major = (i % 2 == 0);
            float ang = rotOffset + i * step;
            float tipR = major ? outerR : Mth.lerp(0.62F, innerR, outerR);
            float halfSpan = step * (major ? 0.34F : 0.24F);
            float aL = ang - halfSpan;
            float aR = ang + halfSpan;
            float tipX = Mth.cos(ang) * tipR;
            float tipZ = Mth.sin(ang) * tipR;
            float midR = Mth.lerp(0.45F, innerR, tipR);
            // 外层烈焰日珥尖瓣（菱形火舌）
            putQuad(m, vc,
                    Mth.cos(aL) * innerR, y, Mth.sin(aL) * innerR,
                    Mth.cos(ang - halfSpan * 0.35F) * midR, y, Mth.sin(ang - halfSpan * 0.35F) * midR,
                    tipX, y, tipZ,
                    Mth.cos(aR) * innerR, y, Mth.sin(aR) * innerR,
                    primaryRgb, alpha * (major ? 0.90F : 0.72F));
            // 内核白金亮焰
            if (major) {
                float coreTipR = Mth.lerp(0.74F, innerR, tipR);
                putQuad(m, vc,
                        Mth.cos(ang - halfSpan * 0.48F) * innerR, y + 0.015F, Mth.sin(ang - halfSpan * 0.48F) * innerR,
                        Mth.cos(ang) * coreTipR, y + 0.015F, Mth.sin(ang) * coreTipR,
                        Mth.cos(ang + halfSpan * 0.48F) * innerR, y + 0.015F, Mth.sin(ang + halfSpan * 0.48F) * innerR,
                        Mth.cos(ang) * (innerR * 0.92F), y + 0.015F, Mth.sin(ang) * (innerR * 0.92F),
                        coreRgb, alpha * 0.94F);
            }
        }
    }

    /**
     * 在垂直 XY 平面绘制一轮烈焰日冕（适合背部悬空日轮、长枪枪尖火环与立体爆发）。
     */
    public static void drawSolarCoronaXY(Matrix4f m, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float innerR, float outerR, int rays, float rotZ,
                                         int primaryRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR || rays < 4) {
            return;
        }
        float rimW = Math.max(0.025F, (outerR - innerR) * 0.24F);
        drawRingXY(m, vc, cx, cy, cz, Math.max(0.02F, innerR - rimW), innerR, Math.max(24, rays * 2),
                primaryRgb, alpha * 0.90F);

        float step = Mth.TWO_PI / rays;
        for (int i = 0; i < rays; i++) {
            boolean major = (i % 2 == 0);
            float ang = rotZ + i * step;
            float tipR = major ? outerR : Mth.lerp(0.60F, innerR, outerR);
            float halfSpan = step * (major ? 0.34F : 0.24F);
            float aL = ang - halfSpan;
            float aR = ang + halfSpan;
            float tipX = cx + Mth.cos(ang) * tipR;
            float tipY = cy + Mth.sin(ang) * tipR;
            float midR = Mth.lerp(0.45F, innerR, tipR);
            putQuad(m, vc,
                    cx + Mth.cos(aL) * innerR, cy + Mth.sin(aL) * innerR, cz,
                    cx + Mth.cos(ang - halfSpan * 0.35F) * midR, cy + Mth.sin(ang - halfSpan * 0.35F) * midR, cz,
                    tipX, tipY, cz,
                    cx + Mth.cos(aR) * innerR, cy + Mth.sin(aR) * innerR, cz,
                    primaryRgb, alpha * (major ? 0.92F : 0.74F));
            if (major) {
                float coreTipR = Mth.lerp(0.74F, innerR, tipR);
                putQuad(m, vc,
                        cx + Mth.cos(ang - halfSpan * 0.45F) * innerR, cy + Mth.sin(ang - halfSpan * 0.45F) * innerR, cz + 0.01F,
                        cx + Mth.cos(ang) * coreTipR, cy + Mth.sin(ang) * coreTipR, cz + 0.01F,
                        cx + Mth.cos(ang + halfSpan * 0.45F) * innerR, cy + Mth.sin(ang + halfSpan * 0.45F) * innerR, cz + 0.01F,
                        cx + Mth.cos(ang) * (innerR * 0.92F), cy + Mth.sin(ang) * (innerR * 0.92F), cz + 0.01F,
                        coreRgb, alpha * 0.95F);
            }
        }
    }

    /** 绘制一根多面锥形 3D 冰晶尖刺（由底部多边形收拢至顶部锐尖）。 */
    private static void drawCrystalSpire(Matrix4f m, VertexConsumer vc, float yBottom, float height,
                                         float baseRadius, int sides, float rotOffset,
                                         int rgb, float alphaBottom, float alphaTip) {
        if ((alphaBottom <= 0.01F && alphaTip <= 0.01F) || baseRadius <= 0.01F || height <= 0.02F) {
            return;
        }
        float yMid = yBottom + height * 0.28F;
        float yTop = yBottom + height;
        float midR = baseRadius * 0.82F;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int aBot = Mth.clamp(Math.round(alphaBottom * 255.0F), 0, 255);
        int aMid = Mth.clamp(Math.round(Mth.lerp(0.35F, alphaBottom, alphaTip) * 255.0F), 0, 255);
        int aTop = Mth.clamp(Math.round(alphaTip * 255.0F), 0, 255);

        for (int i = 0; i < sides; i++) {
            float a0 = rotOffset + i * Mth.TWO_PI / sides;
            float a1 = rotOffset + (i + 1) * Mth.TWO_PI / sides;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            // 下段棱面
            vc.addVertex(m, c0 * baseRadius, yBottom, s0 * baseRadius).setColor(r, g, b, aBot);
            vc.addVertex(m, c1 * baseRadius, yBottom, s1 * baseRadius).setColor(r, g, b, aBot);
            vc.addVertex(m, c1 * midR, yMid, s1 * midR).setColor(r, g, b, aMid);
            vc.addVertex(m, c0 * midR, yMid, s0 * midR).setColor(r, g, b, aMid);
            // 上段锐尖晶面（退化四边形模拟锐利三角面）
            vc.addVertex(m, c0 * midR, yMid, s0 * midR).setColor(r, g, b, aMid);
            vc.addVertex(m, c1 * midR, yMid, s1 * midR).setColor(r, g, b, aMid);
            vc.addVertex(m, 0.0F, yTop, 0.0F).setColor(r, g, b, aTop);
            vc.addVertex(m, 0.0F, yTop, 0.0F).setColor(r, g, b, aTop);
        }
    }

    /** 在世界位置绘制一簇十字交叉的 3D 竖直烈焰火舌（任意视角皆饱满）。 */
    private static void drawVerticalFlameTongue(Matrix4f m, VertexConsumer vc,
                                                float cx, float yBase, float cz,
                                                float halfW, float height,
                                                int outerRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01F || height <= 0.04F) {
            return;
        }
        float yMid = yBase + height * 0.36F;
        float yTop = yBase + height;
        float wMid = halfW * 0.72F;
        // 平面 1 (X)
        putQuad(m, vc, cx - halfW, yBase, cz, cx + halfW, yBase, cz,
                cx + wMid, yMid, cz, cx - wMid, yMid, cz, outerRgb, alpha * 0.85F);
        putQuad(m, vc, cx - wMid, yMid, cz, cx + wMid, yMid, cz,
                cx, yTop, cz, cx, yTop, cz, outerRgb, alpha * 0.72F);
        // 平面 2 (Z)
        putQuad(m, vc, cx, yBase, cz - halfW, cx, yBase, cz + halfW,
                cx, yMid, cz + wMid, cx, yMid, cz - wMid, outerRgb, alpha * 0.85F);
        putQuad(m, vc, cx, yMid, cz - wMid, cx, yMid, cz + wMid,
                cx, yTop, cz, cx, yTop, cz, outerRgb, alpha * 0.72F);
        // 炽亮核心火芯
        float cw = halfW * 0.42F;
        float ch = yBase + height * 0.62F;
        putQuad(m, vc, cx - cw, yBase, cz, cx + cw, yBase, cz, cx, ch, cz, cx, ch, cz, coreRgb, alpha * 0.95F);
        putQuad(m, vc, cx, yBase, cz - cw, cx, yBase, cz + cw, cx, ch, cz, cx, ch, cz, coreRgb, alpha * 0.95F);
    }

    private static void drawLineBarXZ(Matrix4f m, VertexConsumer vc, float y,
                                      float x0, float z0, float x1, float z1,
                                      float halfWidth, int rgb, float alpha) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4F) {
            return;
        }
        float px = (-dz / len) * halfWidth;
        float pz = (dx / len) * halfWidth;
        putQuad(m, vc,
                x0 - px, y, z0 - pz,
                x1 - px, y, z1 - pz,
                x1 + px, y, z1 + pz,
                x0 + px, y, z0 + pz,
                rgb, alpha);
    }

    private static void drawLineBarXY(Matrix4f m, VertexConsumer vc, float z,
                                      float x0, float y0, float x1, float y1,
                                      float halfWidth, int rgb, float alpha) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-4F) {
            return;
        }
        float px = (-dy / len) * halfWidth;
        float py = (dx / len) * halfWidth;
        putQuad(m, vc,
                x0 - px, y0 - py, z,
                x1 - px, y1 - py, z,
                x1 + px, y1 + py, z,
                x0 + px, y0 + py, z,
                rgb, alpha);
    }

    // ------------------------------------------------------------------ 公共星月与机械齿轮几何绘制原语（可供实体渲染层复用）

    /**
     * 在水平 XZ 平面绘制一枚镂空机械齿轮（外齿圈 + 梯形齿牙 + 可选轮辐与轴环）。
     *
     * @param spokes 轮辐数量（<= 0 时只绘制齿圈，适合轻量化光环与冲刺穿环）
     */
    public static void drawGearXZ(Matrix4f m, VertexConsumer vc, float y,
                                  float innerR, float outerR, float toothLen,
                                  int teeth, int spokes, float rotOffset,
                                  int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR || teeth < 3) {
            return;
        }
        int rimSegs = Math.max(16, teeth * 2);
        drawRing(m, vc, y, innerR, outerR, rimSegs, rgb, alpha);

        float step = Mth.TWO_PI / teeth;
        float baseHalf = step * 0.26F;
        float tipHalf = step * 0.17F;
        float tipR = outerR + Math.max(0.01F, toothLen);
        for (int i = 0; i < teeth; i++) {
            float center = rotOffset + i * step;
            float a0 = center - baseHalf;
            float a1 = center - tipHalf;
            float a2 = center + tipHalf;
            float a3 = center + baseHalf;
            putQuad(m, vc,
                    Mth.cos(a0) * outerR, y, Mth.sin(a0) * outerR,
                    Mth.cos(a1) * tipR, y, Mth.sin(a1) * tipR,
                    Mth.cos(a2) * tipR, y, Mth.sin(a2) * tipR,
                    Mth.cos(a3) * outerR, y, Mth.sin(a3) * outerR,
                    rgb, alpha);
        }

        if (spokes > 0 && innerR > 0.08F) {
            float hubOuter = innerR * 0.42F;
            float hubInner = innerR * 0.22F;
            drawRing(m, vc, y, hubInner, hubOuter, 14, rgb, alpha * 0.92F);
            float spokeW = Math.max(0.018F, (outerR - innerR) * 0.36F);
            for (int i = 0; i < spokes; i++) {
                float ang = rotOffset + i * (Mth.TWO_PI / spokes);
                drawRadialBar(m, vc, y, hubOuter * 0.92F, innerR * 1.04F, spokeW, ang, rgb, alpha * 0.85F);
            }
        }
    }

    /**
     * 在垂直 XY 平面绘制一枚镂空机械齿轮（适合背部悬空齿轮光环、法杖端饰与立体爆发）。
     */
    public static void drawGearXY(Matrix4f m, VertexConsumer vc,
                                  float cx, float cy, float cz,
                                  float innerR, float outerR, float toothLen,
                                  int teeth, int spokes, float rotZ,
                                  int rgb, float alpha) {
        if (alpha <= 0.01F || outerR <= innerR || teeth < 3) {
            return;
        }
        int rimSegs = Math.max(16, teeth * 2);
        drawRingXY(m, vc, cx, cy, cz, innerR, outerR, rimSegs, rgb, alpha);

        float step = Mth.TWO_PI / teeth;
        float baseHalf = step * 0.26F;
        float tipHalf = step * 0.17F;
        float tipR = outerR + Math.max(0.01F, toothLen);
        for (int i = 0; i < teeth; i++) {
            float center = rotZ + i * step;
            float a0 = center - baseHalf;
            float a1 = center - tipHalf;
            float a2 = center + tipHalf;
            float a3 = center + baseHalf;
            putQuad(m, vc,
                    cx + Mth.cos(a0) * outerR, cy + Mth.sin(a0) * outerR, cz,
                    cx + Mth.cos(a1) * tipR, cy + Mth.sin(a1) * tipR, cz,
                    cx + Mth.cos(a2) * tipR, cy + Mth.sin(a2) * tipR, cz,
                    cx + Mth.cos(a3) * outerR, cy + Mth.sin(a3) * outerR, cz,
                    rgb, alpha);
        }

        if (spokes > 0 && innerR > 0.06F) {
            float hubOuter = innerR * 0.42F;
            float hubInner = innerR * 0.22F;
            drawRingXY(m, vc, cx, cy, cz, hubInner, hubOuter, 14, rgb, alpha * 0.92F);
            float spokeW = Math.max(0.014F, (outerR - innerR) * 0.36F);
            for (int i = 0; i < spokes; i++) {
                float ang = rotZ + i * (Mth.TWO_PI / spokes);
                float dx = Mth.cos(ang);
                float dy = Mth.sin(ang);
                float px = -dy * spokeW;
                float py = dx * spokeW;
                float r0 = hubOuter * 0.92F;
                float r1 = innerR * 1.04F;
                putQuad(m, vc,
                        cx + dx * r0 - px, cy + dy * r0 - py, cz,
                        cx + dx * r1 - px, cy + dy * r1 - py, cz,
                        cx + dx * r1 + px, cy + dy * r1 + py, cz,
                        cx + dx * r0 + px, cy + dy * r0 + py, cz,
                        rgb, alpha * 0.85F);
            }
        }
    }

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

    // ------------------------------------------------------------------ 34. 轨道集束温压弹 · 主弹温压核爆

    /**
     * paramA = 爆发最大半径, paramB = 温压火柱/蘑菇云高度
     */
    private static void renderThermobaricBlast(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float maxR = Math.max(2.0F, inst.paramA);
        float plumeH = inst.paramB > 0.5F ? inst.paramB : maxR * 1.45F;
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float alpha = (1.0F - t) * (1.0F - t * 0.25F);
        int fireCol = inst.primaryColor;
        int accentCol = inst.secondaryColor;
        int whiteHot = 0xFFF7DC;
        Matrix4f m = ps.last().pose();

        // 1. 瞬时白热闪爆半球穹顶（前 45% 极速膨胀并化为橙焰过压壳）
        if (t < 0.65F) {
            float domeT = Mth.clamp(t / 0.65F, 0.0F, 1.0F);
            float domeEase = 1.0F - (1.0F - domeT) * (1.0F - domeT);
            float domeR = maxR * (0.18F + 0.72F * domeEase);
            float domeAlpha = (1.0F - domeT) * (1.0F - domeT);
            drawHemisphere(m, vc, 0.0F, domeR, domeR * 0.85F, 24, 5, fireCol, domeAlpha * 0.42F);
            drawHemisphere(m, vc, 0.0F, domeR * 0.62F, domeR * 0.56F, 18, 4, whiteHot, domeAlpha * 0.68F);
        }

        // 2. 升腾温压蘑菇云火柱（中柱 + 膨大翻涌的蘑菇火冠）
        float stemH = plumeH * Mth.clamp(t * 2.1F, 0.0F, 1.0F);
        float stemR = maxR * (0.20F + 0.10F * ease) * (1.0F - 0.35F * t);
        drawCylinder(m, vc, 0.0F, stemH, stemR, 14, fireCol, alpha * 0.68F, alpha * 0.45F);
        drawCylinder(m, vc, 0.0F, stemH * 0.96F, stemR * 0.52F, 10, whiteHot, alpha * 0.90F, alpha * 0.28F);

        // 蘑菇火冠（多层叠环 + 半球顶罩）
        float capY = stemH * 0.78F;
        float capR = maxR * (0.24F + 0.48F * ease);
        drawHemisphere(m, vc, capY, capR, capR * 0.52F, 24, 5, fireCol, alpha * 0.50F);
        drawHemisphere(m, vc, capY + 0.1F, capR * 0.68F, capR * 0.38F, 18, 4, accentCol, alpha * 0.55F);
        drawRing(m, vc, capY, Math.max(0.1F, capR * 0.55F), capR * 1.12F, 32, fireCol, alpha * 0.62F);
        drawRing(m, vc, capY + 0.25F, Math.max(0.1F, capR * 0.78F), capR * 1.02F, 28, whiteHot, alpha * 0.75F);

        // 3. 三层沿火柱疾升的马赫冷凝压力环
        for (int k = 0; k < 3; k++) {
            float ringT = (t * 1.9F + k * 0.33F) % 1.0F;
            float ry = 0.4F + ringT * stemH * 0.92F;
            float rr = stemR * (1.55F + 1.15F * ringT);
            drawRing(m, vc, ry, Math.max(0.08F, rr - 0.34F), rr, 28,
                    k == 1 ? accentCol : whiteHot, alpha * (1.0F - ringT) * 0.82F);
        }

        // 4. 贴地双层热浪冲击墙 + 16 向锯齿状等离子裂焰
        float waveR = maxR * (0.14F + 1.02F * ease);
        float bandW = Math.max(0.35F, maxR * 0.16F * (1.0F - t * 0.4F));
        drawRing(m, vc, 0.10F, Math.max(0.05F, waveR - bandW), waveR, 40, fireCol, alpha * 0.85F);
        drawRing(m, vc, 0.15F, Math.max(0.05F, waveR - bandW * 0.30F), waveR + 0.08F, 40, whiteHot, alpha * 0.95F);
        drawCylinder(m, vc, 0.04F, 2.2F * (1.0F - t * 0.55F), waveR, 32, fireCol, alpha * 0.55F, 0.0F);
        // 酸绿/熔金内层二次冲击环
        float innerWaveR = maxR * (0.08F + 0.76F * ease);
        drawSegmentedRing(m, vc, 0.22F, Math.max(0.05F, innerWaveR - 0.35F), innerWaveR, 12, 0.72F,
                t * 2.4F, accentCol, alpha * 0.88F);

        // 16 道放射状地面爆裂焰刺
        for (int i = 0; i < 16; i++) {
            float ang = i * (Mth.TWO_PI / 16.0F) + (i % 2) * 0.05F;
            float r0 = waveR * 0.25F;
            float r1 = waveR * (i % 2 == 0 ? 1.16F : 0.94F);
            drawRadialBar(m, vc, 0.18F, r0, r1, 0.10F * (1.0F - t * 0.5F), ang,
                    i % 2 == 0 ? whiteHot : accentCol, alpha * 0.84F);
        }

        // 5. 双倾斜过压能量环（强化太空科技武器质感）
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(0.0F, 1.4F + ease * 1.6F, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees(i * 90.0F + t * 135.0F));
            ps.mulPose(Axis.XP.rotationDegrees(i == 0 ? 32.0F : -32.0F));
            float or = waveR * (0.72F - i * 0.12F);
            drawSegmentedRing(ps.last().pose(), vc, 0.0F, Math.max(0.08F, or - 0.26F), or, 10, 0.68F,
                    (i == 0 ? 1.0F : -1.0F) * t * 3.2F, i == 0 ? fireCol : accentCol, alpha * 0.78F);
            ps.popPose();
        }
    }

    // ------------------------------------------------------------------ 35. 轨道集束温压弹 · 子母弹抛射弧光 + 二次温压爆裂

    /**
     * (x,y,z) = 子母弹落点, paramA = 伤害半径, paramB = 母弹相对X偏移(originX - bx), paramC = 母弹相对Z偏移(originZ - bz)
     */
    private static void renderClusterSubmunition(PoseStack ps, VertexConsumer vc, TechVfxManager.Instance inst, float t) {
        float hitR = Math.max(1.2F, inst.paramA);
        float srcX = inst.paramB;
        float srcZ = inst.paramC;
        int fireCol = inst.primaryColor;
        int acidCol = inst.secondaryColor;
        int whiteHot = 0xFFF7DC;
        Matrix4f m = ps.last().pose();

        // 1. 前 42%：从母弹体抛射而出的高能弧形等离子迫击轨（清晰看见每颗子母弹的弹道！）
        if (t < 0.45F) {
            float arcAlpha = (1.0F - t / 0.45F);
            int segs = 12;
            float peakH = Math.max(3.2F, Mth.sqrt(srcX * srcX + srcZ * srcZ) * 0.65F + 2.0F);
            float ribbonW = 0.16F * arcAlpha;
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float x0 = Mth.lerp(u0, srcX, 0.0F);
                float z0 = Mth.lerp(u0, srcZ, 0.0F);
                float y0 = Mth.lerp(u0, 2.2F, 0.15F) + 4.0F * peakH * u0 * (1.0F - u0);
                float x1 = Mth.lerp(u1, srcX, 0.0F);
                float z1 = Mth.lerp(u1, srcZ, 0.0F);
                float y1 = Mth.lerp(u1, 2.2F, 0.15F) + 4.0F * peakH * u1 * (1.0F - u1);
                putQuad(m, vc,
                        x0 - ribbonW, y0, z0,
                        x0 + ribbonW, y0, z0,
                        x1 + ribbonW, y1, z1,
                        x1 - ribbonW, y1, z1,
                        acidCol, arcAlpha * 0.85F);
                putQuad(m, vc,
                        x0, y0 - ribbonW, z0,
                        x0, y0 + ribbonW, z0,
                        x1, y1 + ribbonW, z1,
                        x1, y1 - ribbonW, z1,
                        whiteHot, arcAlpha * 0.92F);
            }
        }

        // 2. 聚能温压子母爆裂（球形白热穹顶 + 焰柱 + 双色冲击波 + 8 向爆裂刺）
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float alpha = (1.0F - t) * (1.0F - t * 0.28F);
        float r = hitR * (0.16F + 0.92F * ease);

        // 炽白核心球顶 + 橙焰外罩
        if (t < 0.75F) {
            float dT = t / 0.75F;
            float dAlpha = (1.0F - dT) * (1.0F - dT);
            drawHemisphere(m, vc, 0.0F, r * 0.72F, r * 0.68F, 18, 4, fireCol, dAlpha * 0.48F);
            drawHemisphere(m, vc, 0.0F, r * 0.42F, r * 0.42F, 14, 3, whiteHot, dAlpha * 0.78F);
        }

        // 升腾短焰柱 + 顶部火环
        float pillarH = Math.max(3.0F, hitR * 1.15F) * Mth.clamp(t * 2.4F, 0.0F, 1.0F);
        float pillarR = hitR * 0.24F * (1.0F - 0.55F * t);
        drawCylinder(m, vc, 0.0F, pillarH, pillarR, 10, fireCol, alpha * 0.70F, 0.05F);
        drawCylinder(m, vc, 0.0F, pillarH * 0.92F, pillarR * 0.48F, 8, whiteHot, alpha * 0.92F, 0.0F);
        drawRing(m, vc, pillarH * 0.85F, Math.max(0.06F, r * 0.26F), r * 0.52F, 24, acidCol, alpha * 0.65F);

        // 地面双色冲击波环（橙焰主波 + 酸绿热压前缘）
        float w = Math.max(0.24F, hitR * 0.16F * (1.0F - t * 0.45F));
        drawRing(m, vc, 0.10F, Math.max(0.04F, r - w), r, 32, fireCol, alpha * 0.86F);
        drawRing(m, vc, 0.15F, Math.max(0.04F, r - w * 0.32F), r + 0.05F, 32, acidCol, alpha * 0.95F);
        drawCylinder(m, vc, 0.04F, 1.35F * (1.0F - t * 0.5F), r, 24, fireCol, alpha * 0.48F, 0.0F);

        // 8 道放射爆裂火刺
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0F) + t * 0.4F;
            drawRadialBar(m, vc, 0.16F, r * 0.20F, r * 1.15F, 0.075F * (1.0F - t * 0.45F), ang,
                    i % 2 == 0 ? whiteHot : fireCol, alpha * 0.88F);
        }

        // 倾斜高速扩散过压环
        ps.pushPose();
        ps.translate(0.0F, 0.85F + ease * 0.8F, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(t * 160.0F));
        ps.mulPose(Axis.XP.rotationDegrees(26.0F));
        drawSegmentedRing(ps.last().pose(), vc, 0.0F, Math.max(0.06F, r * 0.65F - 0.18F), r * 0.65F,
                8, 0.72F, -t * 3.0F, acidCol, alpha * 0.82F);
        ps.popPose();
    }

    private static void drawHemisphere(Matrix4f m, VertexConsumer vc, float yBase, float radius, float height,
                                       int segments, int rows, int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.02F) {
            return;
        }
        for (int row = 0; row < rows; row++) {
            float phi0 = (row / (float) rows) * Mth.HALF_PI;
            float phi1 = ((row + 1) / (float) rows) * Mth.HALF_PI;
            float y0 = yBase + height * Mth.sin(phi0);
            float y1 = yBase + height * Mth.sin(phi1);
            float r0 = radius * Mth.cos(phi0);
            float r1 = radius * Mth.cos(phi1);
            for (int i = 0; i < segments; i++) {
                float a0 = i * Mth.TWO_PI / segments;
                float a1 = (i + 1) * Mth.TWO_PI / segments;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                putQuad(m, vc,
                        c0 * r0, y0, s0 * r0,
                        c0 * r1, y1, s0 * r1,
                        c1 * r1, y1, s1 * r1,
                        c1 * r0, y0, s1 * r0,
                        rgb, alpha);
            }
        }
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
