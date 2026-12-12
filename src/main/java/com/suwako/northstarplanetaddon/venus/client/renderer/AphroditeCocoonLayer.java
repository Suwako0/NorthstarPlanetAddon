package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * 阿佛洛狄忒 P2「结茧」的茧壳与紫绿毒酸力场渲染层 —— 做法对照火星 Boss 阿瑞斯的 {@code ShieldLayer}。
 *
 * <h2>渲染层次</h2>
 * <ol>
 *   <li>底层半透明茧壳（{@code aphrodite_cocoon.png}）：顶点色随护壁从酸绿 → 硫黄 → 橙红渐变，
 *       alpha 固定 0xB4（≈70%），从壳外仍可看见茧内女王；</li>
 *   <li>外层滚动紫绿腐蚀脉动膜（{@link RenderType#energySwirl}）：沿对角持续流动的生物酸液脉络；</li>
 *   <li>3D 环绕紫绿酸蚀拘束环与悬浮沸腾酸泡：使用 {@link TechVfxRenderer} 公共几何原语绘制。</li>
 * </ol>
 */
public class AphroditeCocoonLayer extends GeoRenderLayer<AphroditeEntity> {

    /** 茧壳骨骼名，必须与 {@code geo/entity/aphrodite.geo.json} 一致。 */
    private static final String COCOON_BONE = "cocoon";

    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/aphrodite_cocoon.png");

    /** 半透明双面渲染：从壳外能看到内部的 Boss。 */
    private static final RenderType COCOON_RENDER_TYPE = RenderType.entityTranslucent(TEXTURE);

    /** 顶点透明度（0xB4 ≈ 70%）。 */
    private static final int ALPHA = 0xB4;

    public AphroditeCocoonLayer(GeoRenderer<AphroditeEntity> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        // 没结茧 → 一个顶点都不产生；不是茧壳骨骼 → 留给本体通道
        if (!animatable.isCocooned() || !COCOON_BONE.equals(bone.getName())) {
            return;
        }
        float ratio = animatable.getCocoonHealthRatio();
        float time = animatable.tickCount + partialTick;

        // 1. 底层半透明茧壳（颜色随护壁从酸绿 → 硫黄 → 橙红）
        VertexConsumer cocoonBuffer = bufferSource.getBuffer(COCOON_RENDER_TYPE);
        this.renderer.renderCubesOfBone(poseStack, bone, cocoonBuffer, packedLight, packedOverlay, tintFor(ratio));

        // 2. 外层滚动紫绿酸液脉络膜（energySwirl）
        float uOff = (time * 0.008F) % 1.0F;
        float vOff = (-time * 0.016F) % 1.0F;
        RenderType swirlType = RenderType.energySwirl(TEXTURE, uOff, vOff);
        float pulse = 0.34F + 0.18F * Mth.sin(time * 0.22F);
        int sr = ratio > 0.35F ? 0xA6 : 0xFF;
        int sg = ratio > 0.35F ? 0xFF : 0x5A;
        int sb = ratio > 0.35F ? 0x62 : 0xB8;
        int sa = Mth.clamp(Math.round(pulse * 255.0F), 0, 255);
        int swirlColor = (sa << 24) | (sr << 16) | (sg << 8) | sb;

        poseStack.pushPose();
        poseStack.scale(1.018F, 1.012F, 1.018F);
        VertexConsumer swirlBuf = bufferSource.getBuffer(swirlType);
        this.renderer.renderCubesOfBone(poseStack, bone, swirlBuf,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, swirlColor);
        poseStack.popPose();

        // 3. 3D 环绕茧壳的紫绿酸蚀拘束环 + 升腾 3D 沸腾酸泡
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        // 茧壳中心约在 cocoon 枢轴 (0, 4, 0) 上方 +34 单位
        poseStack.translate(0.0F, 34.0F / 16.0F, 0.0F);
        Matrix4f m = poseStack.last().pose();

        int ringPrimary = ratio > 0.45F ? AphroditeEntity.COLOR_ACID_LIME : 0xFF5CE0;
        int ringAccent = AphroditeEntity.COLOR_VENOM_VIOLET;
        float ringAlpha = 0.58F + 0.18F * Mth.sin(time * 0.20F);
        float flow = time * 0.08F;

        // 上下双层倾斜旋转酸蚀拘束环
        for (int i = 0; i < 2; i++) {
            poseStack.pushPose();
            poseStack.translate(0.0F, i == 0 ? 0.65F : -0.75F, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(i == 0 ? 16.0F : -18.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees((i == 0 ? 1.0F : -1.0F) * time * 1.4F));
            TechVfxRenderer.drawAcidCausticRingXZ(poseStack.last().pose(), vc, 0.0F,
                    2.28F, 0.14F, 7, 0.15F, (i == 0 ? flow : -flow * 1.2F),
                    i == 0 ? ringPrimary : ringAccent, ringAlpha);
            poseStack.popPose();
        }

        // 4 枚沿茧壳周身缓缓上升的立体 3D 发光酸泡
        for (int i = 0; i < 4; i++) {
            float cycle = ((time * 0.022F) + i * 0.25F) % 1.0F;
            float ang = time * 0.035F + i * Mth.HALF_PI;
            float r = 2.15F + 0.22F * Mth.sin(cycle * Mth.PI);
            float by = Mth.lerp(cycle, -1.85F, 2.05F);
            float bAlpha = Mth.sin(cycle * Mth.PI) * 0.82F;
            TechVfxRenderer.drawAcidBubble3D(m, vc,
                    Mth.cos(ang) * r, by, Mth.sin(ang) * r,
                    0.22F * (0.75F + 0.35F * Mth.sin(cycle * Mth.PI)),
                    (i % 2 == 0) ? ringPrimary : ringAccent,
                    AphroditeEntity.COLOR_SULFUR_WHITE, bAlpha);
        }

        poseStack.popPose();
    }

    /**
     * 护壁比例 → 顶点色。
     *
     * <p>1.0 酸绿 {@code #7BE82B} → 0.5 黄 {@code #E8D22B} → 0.0 橙红 {@code #E83B2B}，
     * 中间线性插值，alpha 固定 {@link #ALPHA}。</p>
     */
    private static int tintFor(float ratio) {
        float t = Math.max(0.0F, Math.min(1.0F, ratio));
        int r;
        int g;
        int b;
        if (t > 0.5F) {
            // 黄 → 绿
            float k = (t - 0.5F) / 0.5F;
            r = lerp(0xE8, 0x7B, k);
            g = lerp(0xD2, 0xE8, k);
            b = lerp(0x2B, 0x2B, k);
        } else {
            // 橙红 → 黄
            float k = t / 0.5F;
            r = lerp(0xE8, 0xE8, k);
            g = lerp(0x3B, 0xD2, k);
            b = lerp(0x2B, 0x2B, k);
        }
        return (ALPHA << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp(int from, int to, float k) {
        return Math.round(from + (to - from) * k);
    }
}
