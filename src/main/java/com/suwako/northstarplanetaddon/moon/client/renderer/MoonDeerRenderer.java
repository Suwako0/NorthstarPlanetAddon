package com.suwako.northstarplanetaddon.moon.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.client.MoonDeerClientFx;
import com.suwako.northstarplanetaddon.moon.client.model.MoonDeerModel;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 梦眠月鹿渲染器：结合动态月华自发光层、骨骼坐标追踪层与鹿角星月冠冕层。
 *
 * <ul>
 *   <li>{@link BoneTrackerLayer}：每帧捕获左右鹿角尖端、眉心冠冕与胸口月纹的实时世界坐标，
 *       驱动 {@link MoonDeerClientFx} 精确发射星尘与弯月粒子；</li>
 *   <li>{@link LunarEmissiveLayer}：替代静态眼睛层，让眼眸、眉心宝石、胸口符文与鹿角花簇随月相、
 *       呼吸节律与施法状态柔和脉动（隐身时自动隐藏）；</li>
 *   <li>{@link CelestialCrownLayer}：在双角之间悬停一轮随月相变化的白蓝光月，周围环绕缓旋闪烁的四芒星。</li>
 * </ul>
 */
public class MoonDeerRenderer extends MobRenderer<MoonDeerEntity, MoonDeerModel> {

    /** 256x256 本体贴图。 */
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            MoonModule.NAMESPACE, "textures/entity/moon_deer.png");
    /** 同布局自发光贴图（眼眸、眉心宝石、胸口月纹与角花）。 */
    public static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(
            MoonModule.NAMESPACE, "textures/entity/moon_deer_glow.png");

    public MoonDeerRenderer(EntityRendererProvider.Context context) {
        super(context, new MoonDeerModel(context.bakeLayer(MoonDeerModel.LAYER_LOCATION)), 1.1F);
        this.addLayer(new BoneTrackerLayer(this));
        this.addLayer(new LunarEmissiveLayer(this));
        this.addLayer(new CelestialCrownLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(MoonDeerEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(MoonDeerEntity entity, PoseStack poseStack, float partialTick) {
        if (entity.isBaby()) {
            poseStack.scale(0.6F, 0.6F, 0.6F);
        }
    }

    /**
     * 骨骼实时世界坐标追踪层：不输出顶点，仅计算鹿角尖端、冠冕中心与胸口月纹的当前帧世界坐标。
     */
    private static final class BoneTrackerLayer extends RenderLayer<MoonDeerEntity, MoonDeerModel> {

        BoneTrackerLayer(RenderLayerParent<MoonDeerEntity, MoonDeerModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           MoonDeerEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible() || !entity.isAlive()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            MoonDeerModel model = this.getParentModel();

            // 眉心冠冕（双角之间上方）
            poseStack.pushPose();
            model.transformToHead(poseStack);
            poseStack.translate(0.0F, -10.5F / 16.0F, -2.2F / 16.0F);
            recordBone(entity, "crown", poseStack, cam);
            poseStack.popPose();

            // 左鹿角尖端
            poseStack.pushPose();
            model.transformToLeftAntlerTip(poseStack);
            poseStack.translate(0.0F, -5.0F / 16.0F, 0.0F);
            recordBone(entity, "antler_l", poseStack, cam);
            poseStack.popPose();

            // 右鹿角尖端
            poseStack.pushPose();
            model.transformToRightAntlerTip(poseStack);
            poseStack.translate(0.0F, -5.0F / 16.0F, 0.0F);
            recordBone(entity, "antler_r", poseStack, cam);
            poseStack.popPose();

            // 胸口月纹符文
            poseStack.pushPose();
            model.transformToChestRune(poseStack);
            poseStack.translate(0.0F, -1.5F / 16.0F, -1.8F / 16.0F);
            recordBone(entity, "rune", poseStack, cam);
            poseStack.popPose();
        }

        private static void recordBone(MoonDeerEntity entity, String name, PoseStack poseStack, Vec3 cam) {
            Vector4f origin = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(poseStack.last().pose());
            MoonDeerClientFx.updateBone(entity, name,
                    new Vec3(cam.x + origin.x(), cam.y + origin.y(), cam.z + origin.z()));
        }
    }

    /**
     * 动态月华自发光层：眼眸、眉心宝石、胸口符文与鹿角花簇随月相呼吸明灭，
     * 施法时转为明亮星辉白，眩晕/虚弱时闪烁黯淡，影袭隐身时彻底隐去。
     */
    private static final class LunarEmissiveLayer extends RenderLayer<MoonDeerEntity, MoonDeerModel> {

        private static final RenderType EMISSIVE_TYPE = RenderType.entityTranslucentEmissive(GLOW);

        LunarEmissiveLayer(RenderLayerParent<MoonDeerEntity, MoonDeerModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           MoonDeerEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible()) {
                return;
            }
            float time = entity.tickCount + partialTick;
            int phase = entity.getSyncedPhase();
            boolean casting = entity.getCombatAnimation() != NMACombatAnimation.IDLE;

            float pulse;
            int r, g, b;
            if (entity.isStunned() || entity.isWeakened()) {
                pulse = 0.35F + 0.25F * Math.max(0.0F, Mth.sin(time * 0.75F));
                r = 0x9C;
                g = 0xD4;
                b = 0xFF;
            } else if (casting || entity.isPhaseInvulnerable()) {
                pulse = 0.86F + 0.14F * Mth.sin(time * 0.45F);
                r = 0xFF;
                g = 0xFF;
                b = 0xFF;
            } else {
                float baseGlow = 0.72F + phase * 0.06F;
                pulse = Mth.clamp(baseGlow + 0.18F * Mth.sin(time * 0.12F), 0.45F, 1.0F);
                // 随月相由清冷淡蓝渐变至高洁星辉白
                r = Mth.clamp(Math.round(Mth.lerp(phase / 3.0F, 214.0F, 255.0F)), 0, 255);
                g = Mth.clamp(Math.round(Mth.lerp(phase / 3.0F, 240.0F, 252.0F)), 0, 255);
                b = 255;
            }

            int alpha = Mth.clamp(Math.round(pulse * 255.0F), 0, 255);
            int argb = (alpha << 24) | (r << 16) | (g << 8) | b;
            VertexConsumer vc = buffer.getBuffer(EMISSIVE_TYPE);
            this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, argb);
        }
    }

    /**
     * 鹿角星月冠冕渲染层：在双角环抱处浮现一轮随月相演变的洁白/淡蓝光月与环绕闪烁的四芒星。
     * 复用 {@link TechVfxRenderer} 的 {@code RenderType.lightning()} 几何原语，兼容光影与 Embeddium。
     */
    private static final class CelestialCrownLayer extends RenderLayer<MoonDeerEntity, MoonDeerModel> {

        CelestialCrownLayer(RenderLayerParent<MoonDeerEntity, MoonDeerModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           MoonDeerEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible() || !entity.isAlive()) {
                return;
            }

            float time = entity.tickCount + partialTick;
            int phase = entity.getSyncedPhase(); // 0=新月, 1=上弦, 2=满月, 3=月蚀
            NMACombatAnimation anim = entity.getCombatAnimation();
            boolean casting = anim != NMACombatAnimation.IDLE;
            float alphaScale = (entity.isStunned() || entity.isWeakened()) ? 0.45F : (casting ? 1.0F : 0.85F);
            float breath = 0.86F + 0.14F * Mth.sin(time * 0.11F);

            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            this.getParentModel().transformToHead(poseStack);

            // 模型空间 -Y 为上方；置于双角正中上方并随呼吸轻微上下浮动
            float bob = Mth.sin(time * 0.09F) * 0.045F;
            poseStack.translate(0.0F, -12.0F / 16.0F + bob, -2.0F / 16.0F);
            // 还原至常规 +Y 向上的局部坐标方便绘制星月
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));

            // 1. 中央月相徽记（新月纤细弯月 -> 上弦亮弯月 -> 满月辉轮 -> 月蚀双环星月）
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(time * 0.05F) * 22.0F));
            Matrix4f moonMat = poseStack.last().pose();
            float moonR = casting ? 0.34F : 0.28F;

            if (phase == 0) {
                // 新月：纤细灵动的银白弯月 + 淡蓝外晕
                TechVfxRenderer.drawCrescentXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 1.08F, moonR * 0.34F, 0.45F, 18,
                        MoonDeerClientFx.COLOR_PALE_BLUE, 0.45F * alphaScale * breath);
                TechVfxRenderer.drawCrescentXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR, moonR * 0.24F, 0.45F, 18,
                        MoonDeerClientFx.COLOR_PURE_WHITE, 0.90F * alphaScale * breath);
            } else if (phase == 1) {
                // 上弦月：更饱满的弯月 + 外圈星辉细环
                TechVfxRenderer.drawCrescentXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 1.10F, moonR * 0.44F, 0.40F, 18,
                        MoonDeerClientFx.COLOR_MOON_BLUE, 0.50F * alphaScale * breath);
                TechVfxRenderer.drawCrescentXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR, moonR * 0.34F, 0.40F, 18,
                        MoonDeerClientFx.COLOR_PURE_WHITE, 0.94F * alphaScale * breath);
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 1.24F, moonR * 1.32F, 24,
                        MoonDeerClientFx.COLOR_PALE_BLUE, 0.42F * alphaScale);
            } else if (phase == 2) {
                // 满月：柔和满月银晕 + 叠加清亮弯月轮廓 + 外环
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        0.0F, moonR * 0.92F, 24,
                        MoonDeerClientFx.COLOR_PALE_BLUE, 0.38F * alphaScale * breath);
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 0.80F, moonR * 1.02F, 24,
                        MoonDeerClientFx.COLOR_PURE_WHITE, 0.92F * alphaScale * breath);
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 1.26F, moonR * 1.35F, 28,
                        MoonDeerClientFx.COLOR_MOON_BLUE, 0.52F * alphaScale);
            } else {
                // 月蚀：炽白日珥般的银白蚀环 + 梦境淡蓝双轨光环 + 内悬弯月
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 0.84F, moonR * 1.08F, 28,
                        MoonDeerClientFx.COLOR_PURE_WHITE, 0.96F * alphaScale * breath);
                TechVfxRenderer.drawRingXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 1.22F, moonR * 1.36F, 28,
                        MoonDeerClientFx.COLOR_DREAM_AZURE, 0.72F * alphaScale * breath);
                TechVfxRenderer.drawCrescentXY(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        moonR * 0.74F, moonR * 0.24F, time * 0.05F, 18,
                        MoonDeerClientFx.COLOR_STAR_WHITE, 0.88F * alphaScale);
            }

            // 施法时在月轮中心闪耀一颗明亮的四芒星核
            if (casting) {
                float flare = 0.20F + 0.07F * Mth.sin(time * 0.55F);
                TechVfxRenderer.drawStar3D(moonMat, vc, 0.0F, 0.0F, 0.0F,
                        flare, flare * 0.24F, MoonDeerClientFx.COLOR_PURE_WHITE, 0.95F * alphaScale);
            }
            poseStack.popPose();

            // 2. 围绕鹿角冠冕缓旋闪烁的 5 颗立体四芒星
            Matrix4f orbitMat = poseStack.last().pose();
            int starCount = phase >= 2 ? 6 : 4;
            float orbitR = casting ? 0.68F : 0.56F;
            for (int i = 0; i < starCount; i++) {
                float ang = time * (casting ? 0.075F : 0.042F) + i * (Mth.TWO_PI / starCount);
                float sx = Mth.cos(ang) * orbitR;
                float sz = Mth.sin(ang) * orbitR * 0.65F;
                float sy = Mth.sin(ang * 2.0F + i) * 0.14F;
                float twinkle = 0.62F + 0.38F * Mth.sin(time * 0.28F + i * 1.6F);
                float size = (i % 2 == 0 ? 0.105F : 0.078F) * twinkle;
                int col = (i % 2 == 0) ? MoonDeerClientFx.COLOR_PURE_WHITE : MoonDeerClientFx.COLOR_PALE_BLUE;
                TechVfxRenderer.drawStar3D(orbitMat, vc, sx, sy, sz, size, size * 0.25F,
                        col, 0.90F * alphaScale * twinkle);
            }

            poseStack.popPose();
        }
    }
}
