package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.client.AphroditeClientFx;
import com.suwako.northstarplanetaddon.venus.client.model.AphroditeModel;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 阿佛洛狄忒 · 硫之女王渲染器（GeckoLib + 紫绿酸液特效层）。
 *
 * <p>模型本身已是原生比例（总高约 5.9 格、裙底直径约 4.1 格）；P3 女王形态的「体型 ×2」由
 * {@link #preRender} 的矩阵缩放与实体尺寸（8×12）协同驱动，全部特效层自动跟随缩放。</p>
 *
 * <h2>特效渲染层</h2>
 * <ul>
 *   <li>{@link #preRender}：按同步护甲板掩码隐藏已打碎的 {@code plate_1..plate_4}，并在 P3 放大 ×2；</li>
 *   <li>{@link AutoGlowingGeoLayer}：读取 {@code aphrodite_glowmask.png} 点亮面甲、硫晶核、裙摆内胆与酸囊；</li>
 *   <li>{@link BoneTrackerLayer}：每帧捕获皇冠、硫晶核、双酸囊、双手、裙摆与发梢的实时世界坐标，
 *       驱动 {@link AphroditeClientFx} 精确发射紫绿酸液液滴、沸腾酸泡与毒雾；</li>
 *   <li>{@link AcidGlowLayer}：按阶段、施法蓄力、开窗/过载与狂暴状态动态调制关键骨骼自发光脉动；</li>
 *   <li>{@link AcidAuraLayer}：在皇冠、硫晶核、暴露酸囊、施法双手与酸液裙摆处叠加 3D 波浪酸蚀环、
 *       悬浮沸腾酸泡与女王毒冠光环；</li>
 *   <li>{@link AphroditeCocoonLayer}：P2 结茧半透明变色茧壳 + 滚动紫绿腐蚀能量膜 + 3D 拘束酸环。</li>
 * </ul>
 */
public class AphroditeRenderer extends GeoEntityRenderer<AphroditeEntity> {

    /** 判定箱 4×6，投影半径取裙底半径略小。 */
    private static final float SHADOW_RADIUS = 1.7F;

    /** 4 块护甲板骨骼名，顺序与 {@link AphroditeEntity#getPlateMask()} 位掩码一致。 */
    private static final String[] PLATES = {
            "plate_1", "plate_2", "plate_3", "plate_4"
    };

    public AphroditeRenderer(EntityRendererProvider.Context context) {
        super(context, new AphroditeModel());
        this.shadowRadius = SHADOW_RADIUS;
        // 自发光：AutoGlowingGeoLayer 自动查找 textures/entity/aphrodite_glowmask.png
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        // 骨骼世界坐标追踪：驱动 AphroditeClientFx
        this.addRenderLayer(new BoneTrackerLayer(this));
        // 动态紫绿酸液自发光呼吸层
        this.addRenderLayer(new AcidGlowLayer(this));
        // 3D 紫绿酸蚀光环 / 悬浮酸泡 / 女王皇冠与施法掌环层
        this.addRenderLayer(new AcidAuraLayer(this));
        // 结茧（P2）：独立半透明壳层 + 滚动酸脉能量膜 + 3D 拘束环
        this.addRenderLayer(new AphroditeCocoonLayer(this));
    }

    @Override
    public RenderType getRenderType(AphroditeEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        // 贴图里有透明像素（UV 空白区），必须 cutout，否则会渲染出黑边方块
        return RenderType.entityCutoutNoCull(texture);
    }

    /**
     * 隐藏已打碎的护甲板骨骼（在本体与全部发光层之前统一生效），并在 P3「女王降临」时同步放大 2 倍。
     */
    @Override
    public void preRender(PoseStack poseStack, AphroditeEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        int mask = animatable.getPlateMask();
        for (int i = 0; i < PLATES.length; i++) {
            boolean broken = (mask & (1 << i)) != 0;
            model.getBone(PLATES[i]).ifPresent(b -> b.setHidden(broken));
        }
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender && animatable.getPhase() >= 3) {
            poseStack.scale(2.0F, 2.0F, 2.0F);
        }
    }

    /**
     * 骨骼实时世界坐标追踪层：捕获硫之女王关键部位的世界坐标交给 {@link AphroditeClientFx}。
     */
    private static final class BoneTrackerLayer extends GeoRenderLayer<AphroditeEntity> {

        private static final Set<String> TRACKED = Set.of(
                "crown", "sulfur_core",
                "sac_left", "sac_right",
                "hand_left", "hand_right",
                "skirt_3", "hair_left_tip", "hair_right_tip"
        );

        BoneTrackerLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            String name = bone.getName();
            if (!TRACKED.contains(name)) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            Vector4f offset = switch (name) {
                case "crown" -> new Vector4f(0.0F, 12.0F / 16.0F, 0.0F, 1.0F);
                case "sulfur_core" -> new Vector4f(0.0F, 0.0F, -2.5F / 16.0F, 1.0F);
                case "sac_left", "sac_right" -> new Vector4f(0.0F, 4.0F / 16.0F, 4.0F / 16.0F, 1.0F);
                case "hand_left", "hand_right" -> new Vector4f(0.0F, -9.0F / 16.0F, -1.0F / 16.0F, 1.0F);
                case "skirt_3" -> new Vector4f(0.0F, -12.0F / 16.0F, 0.0F, 1.0F);
                default -> new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
            };
            offset.mul(poseStack.last().pose());
            AphroditeClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + offset.x(), cam.y + offset.y(), cam.z + offset.z()));
        }
    }

    /**
     * 紫绿酸液动态自发光脉动层：
     * 按阶段（P1 酸绿微光 → P3 女王紫绿狂燃）、招式施法（双手亮起）与开窗/过载（白绿闪烁）调制关键骨骼发光。
     */
    private static final class AcidGlowLayer extends GeoRenderLayer<AphroditeEntity> {

        private static final Set<String> GLOW_BONES = Set.of(
                "sulfur_core", "sac_left", "sac_right",
                "crown", "visor", "hand_left", "hand_right", "skirt_3"
        );

        AcidGlowLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive() || animatable.isCocooned()) {
                return;
            }
            String name = bone.getName();
            if (!GLOW_BONES.contains(name)) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            int action = animatable.getAction();
            boolean vulnerable = animatable.isWindowOpen() || animatable.isOverloaded();
            boolean casting = action == AphroditeEntity.ACTION_WAVE
                    || action == AphroditeEntity.ACTION_NEEDLE
                    || action == AphroditeEntity.ACTION_RING
                    || action == AphroditeEntity.ACTION_SHOCK
                    || action == AphroditeEntity.ACTION_SUMMON;
            boolean isCore = "sulfur_core".equals(name);
            boolean isSac = "sac_left".equals(name) || "sac_right".equals(name);
            boolean isHand = "hand_left".equals(name) || "hand_right".equals(name);
            boolean isCrown = "crown".equals(name) || "visor".equals(name);

            // 双手平时不额外加亮，只在施法或 P3 狂暴时亮起；双酸囊在 P1 非开窗期保持低调
            if (isHand && !casting && phase < 3) {
                return;
            }
            if (isSac && phase < 3 && !vulnerable && !casting) {
                return;
            }

            int r, g, b, alpha;
            if (vulnerable) {
                // 开窗 / 过载：亮白硫绿高频闪烁，强提示弱点输出窗口
                float shimmer = 0.42F + 0.58F * Math.abs(Mth.sin(time * 0.50F));
                r = 0xE6;
                g = 0xFF;
                b = 0x9E;
                int baseAlpha = (isCore || isSac) ? 185 : (isCrown ? 130 : 88);
                alpha = Math.round(baseAlpha * shimmer);
            } else if (casting) {
                // 施法期间：荧光酸绿与剧毒紫罗兰交错脉冲
                float pulse = 0.65F + 0.35F * Mth.sin(time * 0.48F);
                boolean violetMove = (action == AphroditeEntity.ACTION_SHOCK || action == AphroditeEntity.ACTION_SUMMON);
                r = violetMove ? 0xC6 : 0xA8;
                g = violetMove ? 0x6E : 0xFF;
                b = violetMove ? 0xFF : 0x42;
                int baseAlpha = isHand ? 155 : (isCore ? 165 : (isCrown ? 135 : 90));
                alpha = Math.round(baseAlpha * pulse);
            } else if (phase >= 3) {
                // P3 女王形态：剧毒紫与荧光酸绿强呼吸脉动，背部双酸囊清晰发亮
                float speed = animatable.isEnrageCriticalSynced() ? 0.52F : 0.24F;
                float pulse = 0.60F + 0.40F * Mth.sin(time * speed);
                boolean greenPart = isCore || isSac;
                r = greenPart ? 0xB8 : 0xBC;
                g = greenPart ? 0xFF : 0x62;
                b = greenPart ? 0x3A : 0xFF;
                int baseAlpha = (isCore || isSac) ? 165 : (isCrown ? 135 : 75);
                alpha = Math.round(baseAlpha * pulse);
            } else {
                // P1 酸潮常态：优雅呼吸的荧光酸绿与淡紫微光
                float pulse = 0.56F + 0.44F * Mth.sin(time * 0.14F);
                r = isCrown ? 0xB8 : 0x9C;
                g = isCrown ? 0x66 : 0xFF;
                b = isCrown ? 0xFF : 0x38;
                int baseAlpha = isCore ? 115 : (isCrown ? 95 : 58);
                alpha = Math.round(baseAlpha * pulse);
            }

            if (alpha <= 6) {
                return;
            }
            int argb = (Mth.clamp(alpha, 0, 255) << 24) | (r << 16) | (g << 8) | b;
            ResourceLocation tex = this.getTextureResource(animatable);
            VertexConsumer glowBuf = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(tex));
            this.renderer.renderCubesOfBone(poseStack, bone, glowBuf,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }
    }

    /**
     * 3D 紫绿酸蚀光环与悬浮酸泡层：
     * <ol>
     *   <li>皇冠（{@code crown}）：悬浮旋转的紫绿毒冠光环 + 环绕立体沸腾酸泡（P3 绽放双层女王毒冠）；</li>
     *   <li>胸口硫晶核（{@code sulfur_core}）：正面流动的波浪酸蚀核心环 + 亮硫星芒（常驻弱点视觉引导）；</li>
     *   <li>背部双酸囊（{@code sac_left} / {@code sac_right}）：P3 或开窗暴露时显现紫绿酸蚀光环与上浮酸泡；</li>
     *   <li>双手（{@code hand_left} / {@code hand_right}）：招式蓄力/施法时掌心显现旋转酸液涡环；</li>
     *   <li>酸液裙摆（{@code skirt_3}）：裙底轻旋的腐蚀波浪光环。</li>
     * </ol>
     */
    private static final class AcidAuraLayer extends GeoRenderLayer<AphroditeEntity> {

        AcidAuraLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive() || animatable.isCocooned()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            int action = animatable.getAction();
            boolean windingUp = animatable.isWindingUp();
            boolean vulnerable = animatable.isWindowOpen() || animatable.isOverloaded();
            boolean casting = action == AphroditeEntity.ACTION_WAVE
                    || action == AphroditeEntity.ACTION_NEEDLE
                    || action == AphroditeEntity.ACTION_RING
                    || action == AphroditeEntity.ACTION_SHOCK
                    || action == AphroditeEntity.ACTION_SUMMON;

            if ("crown".equals(name)) {
                renderCrownAcidHalo(poseStack, bufferSource, time, phase, casting, vulnerable,
                        animatable.isEnrageCriticalSynced());
                return;
            }
            if ("sulfur_core".equals(name)) {
                renderSulfurCoreSigil(poseStack, bufferSource, time, phase, casting, vulnerable);
                return;
            }
            if (("sac_left".equals(name) || "sac_right".equals(name)) && (phase >= 3 || vulnerable)) {
                renderAcidSacAura(poseStack, bufferSource, time, "sac_left".equals(name), vulnerable);
                return;
            }
            if (casting && ("hand_left".equals(name) || "hand_right".equals(name))) {
                renderCastingHandVortex(poseStack, bufferSource, time, "hand_left".equals(name), action, windingUp);
                return;
            }
            if ("skirt_3".equals(name)) {
                renderSkirtAcidRing(poseStack, bufferSource, time, phase, casting, vulnerable);
            }
        }

        private static void renderCrownAcidHalo(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float time, int phase, boolean casting,
                                                boolean vulnerable, boolean enrageCritical) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 浮于皇冠尖刺上方 (0, +13.5/16, 0)
            poseStack.translate(0.0F, 13.5F / 16.0F, 0.0F);
            Matrix4f m = poseStack.last().pose();

            float speed = enrageCritical ? 2.6F : (casting ? 1.9F : (phase >= 3 ? 1.4F : 0.85F));
            float phaseAngle = time * 0.065F * speed;
            float pulse = 0.82F + 0.18F * Mth.sin(time * (casting ? 0.36F : 0.15F));
            float alpha = (casting || phase >= 3 ? 0.78F : 0.56F) * pulse;
            float scale = casting ? 1.15F : (phase >= 3 ? 1.08F : 1.0F);

            int primary = vulnerable ? AphroditeEntity.COLOR_SULFUR_WHITE : AphroditeEntity.COLOR_VENOM_VIOLET;
            int accent = vulnerable ? AphroditeEntity.COLOR_SULFUR_CHARTREUSE : AphroditeEntity.COLOR_ACID_LIME;

            // 1. 双层交错波动的紫绿毒冠酸环
            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F,
                    0.82F * scale, 0.08F * scale, 6, 0.09F * scale, phaseAngle, primary, alpha * 0.82F);
            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.03F,
                    0.66F * scale, 0.06F * scale, 6, 0.06F * scale, -phaseAngle * 1.35F, accent, alpha * 0.76F);

            // 2. 6 枚沿皇冠环绕起伏的立体 3D 酸泡与酸液滴
            for (int i = 0; i < 6; i++) {
                float ang = phaseAngle * 0.55F + i * (Mth.TWO_PI / 6.0F);
                float r = 0.96F * scale;
                float bob = 0.11F * Mth.sin(time * 0.18F + i * 1.05F);
                if (i % 2 == 0) {
                    TechVfxRenderer.drawAcidBubble3D(m, vc,
                            Mth.cos(ang) * r, bob + 0.06F, Mth.sin(ang) * r,
                            0.11F * scale, accent, AphroditeEntity.COLOR_SULFUR_WHITE, alpha * 0.84F);
                } else {
                    TechVfxRenderer.drawAcidDroplet3D(m, vc,
                            Mth.cos(ang) * r, bob, Mth.sin(ang) * r,
                            0.065F * scale, 0.17F * scale, primary, accent, alpha * 0.82F);
                }
            }

            // 3. P3 女王 / 施法期间：叠加一轮高耸倾斜的亮紫晶光冠
            if (phase >= 3 || casting) {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.20F * scale, 0.0F);
                poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(12.0F * Mth.sin(time * 0.09F)));
                TechVfxRenderer.drawAcidCausticRingXZ(poseStack.last().pose(), vc, 0.0F,
                        1.08F * scale, 0.09F * scale, 8, 0.08F * scale, -phaseAngle * 1.15F,
                        AphroditeEntity.COLOR_ROYAL_AMETHYST, alpha * 0.68F);
                poseStack.popPose();
            }

            poseStack.popPose();
        }

        private static void renderSulfurCoreSigil(PoseStack poseStack, MultiBufferSource bufferSource,
                                                  float time, int phase, boolean casting, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 位于胸口硫晶核外缘前方 (0, 0, -3.6/16)，避开宝石本体防止穿插
            poseStack.translate(0.0F, 0.0F, -3.6F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float spin = time * (vulnerable ? 0.16F : (casting ? 0.14F : 0.06F));
            float pulse = 0.78F + 0.22F * Mth.sin(time * (vulnerable ? 0.45F : 0.18F));
            float alpha = (vulnerable ? 0.90F : (casting ? 0.82F : (phase >= 3 ? 0.72F : 0.56F))) * pulse;

            int outerCol = vulnerable ? AphroditeEntity.COLOR_SULFUR_WHITE : AphroditeEntity.COLOR_VENOM_VIOLET;
            int innerCol = vulnerable ? AphroditeEntity.COLOR_ACID_LIME : AphroditeEntity.COLOR_SULFUR_CHARTREUSE;

            TechVfxRenderer.drawAcidCausticRingXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.54F, 0.06F, 6, 0.075F, spin, outerCol, alpha * 0.80F);
            TechVfxRenderer.drawAcidCausticRingXY(m, vc, 0.0F, 0.0F, -0.02F,
                    0.34F, 0.04F, 5, 0.055F, -spin * 1.4F, innerCol, alpha * 0.88F);
            if (vulnerable || casting) {
                TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, -0.03F,
                        0.32F * pulse, 0.08F * pulse, AphroditeEntity.COLOR_SULFUR_WHITE, alpha * 0.92F);
            }
            poseStack.popPose();
        }

        private static void renderAcidSacAura(PoseStack poseStack, MultiBufferSource bufferSource,
                                              float time, boolean left, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 背部酸囊外侧上方
            poseStack.translate(0.0F, 7.5F / 16.0F, 4.5F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.76F + 0.24F * Mth.sin(time * 0.26F + (left ? 0.0F : Mth.PI));
            float alpha = (vulnerable ? 0.88F : 0.70F) * pulse;
            int ringCol = vulnerable ? AphroditeEntity.COLOR_SULFUR_WHITE : AphroditeEntity.COLOR_ACID_LIME;
            int bubbleCol = vulnerable ? AphroditeEntity.COLOR_ACID_LIME : AphroditeEntity.COLOR_ROYAL_AMETHYST;
            float spin = time * 0.08F * (left ? 1.0F : -1.0F);

            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F, 0.52F, 0.07F, 6, 0.08F, spin, ringCol, alpha * 0.82F);
            TechVfxRenderer.drawAcidBubble3D(m, vc, 0.0F, 0.16F + 0.08F * pulse, 0.0F,
                    0.20F * pulse, bubbleCol, AphroditeEntity.COLOR_SULFUR_WHITE, alpha * 0.90F);
            poseStack.popPose();
        }

        private static void renderCastingHandVortex(PoseStack poseStack, MultiBufferSource bufferSource,
                                                    float time, boolean left, int action, boolean windingUp) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate(0.0F, -9.0F / 16.0F, -1.5F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.80F + 0.20F * Mth.sin(time * 0.55F);
            float alpha = (windingUp ? 0.88F : 0.56F) * pulse;
            float spin = time * (windingUp ? 0.22F : 0.12F) * (left ? 1.0F : -1.0F);
            boolean violetLead = (action == AphroditeEntity.ACTION_SHOCK || action == AphroditeEntity.ACTION_SUMMON);
            int primary = violetLead ? AphroditeEntity.COLOR_VENOM_VIOLET : AphroditeEntity.COLOR_ACID_LIME;
            int accent = violetLead ? AphroditeEntity.COLOR_ACID_LIME : AphroditeEntity.COLOR_ROYAL_AMETHYST;

            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F, 0.56F, 0.08F, 6, 0.09F, spin, primary, alpha * 0.84F);
            TechVfxRenderer.drawAcidBubble3D(m, vc, 0.0F, 0.0F, 0.0F,
                    (windingUp ? 0.24F : 0.17F) * pulse, accent, AphroditeEntity.COLOR_SULFUR_WHITE, alpha * 0.90F);
            poseStack.popPose();
        }

        private static void renderSkirtAcidRing(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float time, int phase, boolean casting, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 裙摆底缘附近 (0, -14/16, 0)
            poseStack.translate(0.0F, -14.0F / 16.0F, 0.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.78F + 0.22F * Mth.sin(time * 0.14F);
            float alpha = (vulnerable || casting ? 0.62F : (phase >= 3 ? 0.54F : 0.38F)) * pulse;
            float flow = time * 0.055F;

            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F,
                    1.82F, 0.12F, 8, 0.14F, flow, AphroditeEntity.COLOR_VENOM_VIOLET, alpha * 0.72F);
            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.04F,
                    1.64F, 0.09F, 8, 0.10F, -flow * 1.25F, AphroditeEntity.COLOR_ACID_LIME, alpha * 0.80F);
            poseStack.popPose();
        }
    }
}
