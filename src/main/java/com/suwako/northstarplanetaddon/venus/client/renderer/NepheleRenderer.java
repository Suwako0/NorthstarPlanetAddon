package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.client.NepheleClientFx;
import com.suwako.northstarplanetaddon.venus.client.model.NepheleModel;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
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
import software.bernie.geckolib.util.RenderUtil;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 涅斐勒 · 云鲸渲染器（GeckoLib + 奇幻云朵特效层）。
 *
 * <p>模型已是原生比例（体长 9.6 格、主体高 4.7 格、光环顶 5.9 格），不再做缩放补丁。</p>
 *
 * <h2>特效渲染层</h2>
 * <ul>
 *   <li>{@link #preRender}：按同步的护甲板掩码隐藏已打碎的 4 块冰云背甲（{@code plate_1..plate_4}）；</li>
 *   <li>{@link AutoGlowingGeoLayer}：读取 {@code nephele_glowmask.png} 点亮光环、眼缝、尾端散热环与头冠；</li>
 *   <li>{@link BoneTrackerLayer}：每帧捕获鲸口、光环、双翼尖、尾丝、气囊、散热口与尾扇的实时世界坐标，
 *       驱动 {@link NepheleClientFx} 发射奇幻云朵与星辉粒子；</li>
 *   <li>{@link CloudGlowLayer}：按阶段（巡航 / 雷云 / 力竭）、招式蓄力与开窗状态动态调制冠冕、气囊、散热口与鲸口自发光；</li>
 *   <li>{@link CloudHaloLayer}：在冠冕光环、尾部散热口、暴露背气囊与俯冲翼尖处叠加 3D 蓬松云瓣花环、漂浮立体小云团与闪烁星芒。</li>
 * </ul>
 */
public class NepheleRenderer extends GeoEntityRenderer<NepheleEntity> {

    /** 判定箱 7×4.8，投影半径取躯干半宽略小，避免贴地时影子糊成一片。 */
    private static final float SHADOW_RADIUS = 2.2F;

    /** 4 块冰云护甲板骨骼名，顺序与 {@link NepheleEntity#getPlateMask()} 位掩码一致。 */
    private static final String[] PLATES = {
            "plate_1", "plate_2", "plate_3", "plate_4"
    };

    public NepheleRenderer(EntityRendererProvider.Context context) {
        super(context, new NepheleModel());
        this.shadowRadius = SHADOW_RADIUS;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new CloudGlowLayer(this));
        this.addRenderLayer(new CloudHaloLayer(this));
    }

    @Override
    public void preRender(PoseStack poseStack, NepheleEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                          int colour) {
        int mask = animatable.getPlateMask();
        for (int i = 0; i < PLATES.length; i++) {
            boolean broken = (mask & (1 << i)) != 0;
            model.getBone(PLATES[i]).ifPresent(b -> b.setHidden(broken));
        }
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
    }

    @Override
    protected float getDeathMaxRotation(NepheleEntity boss) {
        return 0; // Authored collapse/roll already rotates the rig.
    }

    @Override
    public RenderType getRenderType(NepheleEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        // 贴图有透明像素（UV 空白区），必须 cutout，否则会渲染出黑边方块
        return RenderType.entityCutoutNoCull(texture);
    }

    /**
     * 骨骼实时世界坐标追踪层：捕获云鲸关键部位的世界坐标交给 {@link NepheleClientFx}。
     */
    private static final class BoneTrackerLayer extends GeoRenderLayer<NepheleEntity> {

        private static final Set<String> TRACKED = Set.of(
                "jaw", "halo",
                "fin_left_tip", "fin_right_tip",
                "streamer_left", "streamer_right",
                "sac_left", "sac_right",
                "vent", "fan"
        );

        BoneTrackerLayer(GeoRenderer<NepheleEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, NepheleEntity animatable, GeoBone bone,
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
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, bone);
            if ("jaw".equals(name)) poseStack.translate(0, -0.15, -43.0 / 16);
            if ("vent".equals(name)) poseStack.translate(0, 0, 7.0 / 16);
            Vector4f offset = new Vector4f(0, 0, 0, 1).mul(poseStack.last().pose());
            poseStack.popPose();
            NepheleClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + offset.x(), cam.y + offset.y(), cam.z + offset.z()));
        }
    }

    /**
     * 云鲸梦幻自发光脉动层：按阶段、蓄力吐云/唤鳐状态与开窗/过载状态柔和调制光环、头冠、散热口与背部气囊发光。
     */
    private static final class CloudGlowLayer extends GeoRenderLayer<NepheleEntity> {

        private static final Set<String> GLOW_BONES = Set.of(
                "halo_a", "halo_b", "halo_c", "crest", "vent", "sac_left", "sac_right", "jaw"
        );

        CloudGlowLayer(GeoRenderer<NepheleEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, NepheleEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive()) {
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
            boolean isSac = "sac_left".equals(name) || "sac_right".equals(name);
            boolean isJaw = "jaw".equals(name);
            boolean isHalo = name.startsWith("halo");

            // 鲸口只在云爆弹/唤鳐/俯冲蓄力时发光；背部气囊在 P3、开窗或吸云时高亮
            if (isJaw && action != NepheleEntity.ACTION_BOMB
                    && action != NepheleEntity.ACTION_SUMMON
                    && !(action == NepheleEntity.ACTION_DIVE && animatable.isWindingUp())) {
                return;
            }
            if (isSac && phase < 3 && !vulnerable && action != NepheleEntity.ACTION_BOMB && action != NepheleEntity.ACTION_SUMMON) {
                return;
            }

            int r, g, b, alpha;
            if (vulnerable) {
                // 开窗 / 过载：柔金与天青交替闪烁（醒目提示输出窗口与暴露弱点）
                float shimmer = 0.45F + 0.55F * Math.abs(Mth.sin(time * 0.45F));
                r = 0xFF;
                g = 0xE8;
                b = 0xA8;
                int baseAlpha = (isSac || "vent".equals(name)) ? 175 : (isHalo ? 145 : 95);
                alpha = Math.round(baseAlpha * shimmer);
            } else if (action == NepheleEntity.ACTION_BOMB || action == NepheleEntity.ACTION_SUMMON) {
                float pulse = 0.65F + 0.35F * Mth.sin(time * 0.48F);
                r = (action == NepheleEntity.ACTION_SUMMON) ? 0xFF : 0xD8;
                g = (action == NepheleEntity.ACTION_SUMMON) ? 0xD8 : 0xF2;
                b = 0xFF;
                int baseAlpha = isJaw ? 140 : (isHalo ? 165 : 115);
                alpha = Math.round(baseAlpha * pulse);
            } else if (phase >= 3) {
                // P3 力竭：背部双气囊与虹彩光环温润脉动，清晰标示弱点暴露
                float pulse = 0.58F + 0.42F * Mth.sin(time * 0.24F);
                r = isSac ? 0xFF : 0xD4;
                g = isSac ? 0xCA : 0xC4;
                b = 0xFF;
                int baseAlpha = isSac ? 160 : (isHalo ? 130 : 95);
                alpha = Math.round(baseAlpha * pulse);
            } else if (phase == 2) {
                // P2 雷云：熏衣草青蓝雷云呼吸光
                float pulse = 0.60F + 0.40F * Mth.sin(time * 0.22F);
                r = 0xA8;
                g = 0xC6;
                b = 0xFF;
                int baseAlpha = isHalo ? 135 : 88;
                alpha = Math.round(baseAlpha * pulse);
            } else {
                // P1 巡航：轻盈柔和的天青云光
                float pulse = 0.55F + 0.45F * Mth.sin(time * 0.14F);
                r = 0xA4;
                g = 0xE4;
                b = 0xFF;
                int baseAlpha = isHalo ? 95 : 68;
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
     * 3D 奇幻云朵光环层：
     * <ol>
     *   <li>冠冕（{@code halo}）：轻旋的蓬松云瓣花环 + 6 朵环绕立体小云朵与闪烁星辉（P2/P3 绽放双层虹彩云环）；</li>
     *   <li>尾部散热口（{@code vent}）：轻旋云环标记常驻弱点（尾扫与开窗期亮起）；</li>
     *   <li>背部双气囊（{@code sac_left} / {@code sac_right}）：P3 或开窗暴露时显现蓬松星云光晕与星芒；</li>
     *   <li>双翼尖（{@code fin_left_tip} / {@code fin_right_tip}）：穿云俯冲或蓄力时显现轻盈翼尖云涡环。</li>
     * </ol>
     */
    private static final class CloudHaloLayer extends GeoRenderLayer<NepheleEntity> {

        CloudHaloLayer(GeoRenderer<NepheleEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, NepheleEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            int action = animatable.getAction();
            boolean vulnerable = animatable.isWindowOpen() || animatable.isOverloaded();
            boolean diving = animatable.isDivingSynced() || action == NepheleEntity.ACTION_DIVE;

            if (!"halo".equals(name) && !"vent".equals(name) && !"jaw".equals(name) && !name.startsWith("sac_")
                    && !name.endsWith("_tip")) return;
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, bone);
            switch (name) {
                case "jaw" -> {
                    if (action == NepheleEntity.ACTION_BOMB || action == NepheleEntity.ACTION_NOVA
                            || action == NepheleEntity.ACTION_SUMMON) {
                        float age = animatable.level().getGameTime() - animatable.actionStart() + partialTick;
                        float beat = switch (action) {
                            case NepheleEntity.ACTION_BOMB -> 20;
                            case NepheleEntity.ACTION_SUMMON -> 14;
                            default -> animatable.actionDuration();
                        };
                        float charge = Mth.clamp(age / beat, 0, 1);
                        float fade = Mth.clamp(1 - (age - beat) / 5, 0, 1);
                        poseStack.translate(0, 0.12, -2.9);
                        var matrix = poseStack.last().pose();
                        var vc = bufferSource.getBuffer(RenderType.lightning());
                        int tint = action == NepheleEntity.ACTION_NOVA
                                ? NepheleEntity.COLOR_STORM_ARC : NepheleEntity.COLOR_AZURE_HALO;
                        for (int i = 0; i < 3; i++) {
                            float wave = (charge * 2 + i / 3F) % 1;
                            float radius = 0.16F + (1 - wave) * (1.18F - 0.52F * charge);
                            TechVfxRenderer.drawCloudWreathXY(matrix, vc, 0, 0, -0.9F * (1 - wave),
                                    radius, 0.06F, 7, 0.05F, 0.09F * age + i, tint,
                                    Mth.sin(wave * Mth.PI) * fade * 0.8F);
                        }
                        TechVfxRenderer.drawStar3D(matrix, vc, 0, 0, -0.16F, 0.48F * charge, 0.12F * charge,
                                NepheleEntity.COLOR_CLOUD_WHITE, fade);
                    }
                }
                case "halo" -> renderCrownCloudHalo(poseStack, bufferSource, time, phase, action, vulnerable, diving);
                case "vent" -> renderVentCloudRing(poseStack, bufferSource, time, phase, action == NepheleEntity.ACTION_SWEEP, vulnerable);
                case "sac_left", "sac_right" -> {
                    if (phase >= 3 || vulnerable)
                        renderAirSacAura(poseStack, bufferSource, time, "sac_left".equals(name), vulnerable);
                }
                case "fin_left_tip", "fin_right_tip" -> {
                    if (diving) renderWingtipCloudVortex(poseStack, bufferSource, time,
                            "fin_left_tip".equals(name), animatable.isDivingSynced());
                }
            }
            poseStack.popPose();
        }

        private static void renderCrownCloudHalo(PoseStack poseStack, MultiBufferSource bufferSource,
                                                 float time, int phase, int action,
                                                 boolean vulnerable, boolean diving) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 略微浮于模型冠冕上方，避免与 halo_a/b/c 方块穿插
            poseStack.translate(0.0F, 3.0F / 16.0F, 0.0F);
            Matrix4f m = poseStack.last().pose();

            boolean casting = action == NepheleEntity.ACTION_BOMB
                    || action == NepheleEntity.ACTION_SUMMON
                    || action == NepheleEntity.ACTION_PHASE
                    || action == NepheleEntity.ACTION_NOVA
                    || action == NepheleEntity.ACTION_AWAKEN;
            float speed = diving ? 2.4F : (casting ? 1.8F : (phase >= 2 ? 1.25F : 0.75F));
            float rot = time * 0.025F * speed;
            float pulse = 0.84F + 0.16F * Mth.sin(time * (casting ? 0.35F : 0.14F));
            float alpha = (casting || diving ? 0.80F : (phase >= 2 ? 0.66F : 0.52F)) * pulse;
            float scale = casting ? 1.18F : (phase >= 2 ? 1.08F : 1.0F);

            int primary = vulnerable ? NepheleEntity.COLOR_STAR_GOLD
                    : (phase == 2 ? NepheleEntity.COLOR_STORM_INDIGO
                    : (phase >= 3 ? NepheleEntity.COLOR_AURORA_LAVENDER : NepheleEntity.COLOR_SKY_MIST));
            int accent = vulnerable ? NepheleEntity.COLOR_CLOUD_WHITE
                    : (phase == 2 ? NepheleEntity.COLOR_STORM_ARC
                    : (phase >= 3 ? NepheleEntity.COLOR_PEARL_PINK : NepheleEntity.COLOR_AZURE_HALO));

            // 1. 水平蓬松奇幻云瓣花环
            TechVfxRenderer.drawCloudWreathXZ(m, vc, 0.0F,
                    1.38F * scale, 0.22F * scale, 10, 0.18F * scale, rot, primary, alpha * 0.76F);
            TechVfxRenderer.drawCloudWreathXZ(m, vc, 0.03F,
                    1.22F * scale, 0.14F * scale, 8, 0.10F * scale, -rot * 1.3F, 0xFFFFFF, alpha * 0.62F);

            // 2. 6 朵沿冠冕轻盈起伏的迷你立体云朵 + 交错闪烁星芒
            for (int i = 0; i < 6; i++) {
                float ang = rot * 0.8F + i * (Mth.TWO_PI / 6.0F);
                float r = 1.56F * scale;
                float bob = 0.14F * Mth.sin(time * 0.16F + i * 1.1F);
                if (i % 2 == 0) {
                    TechVfxRenderer.drawCloudPuff3D(m, vc,
                            Mth.cos(ang) * r, bob, Mth.sin(ang) * r,
                            0.24F * scale, primary, 0xFFFFFF, alpha * 0.66F);
                } else {
                    float twinkle = 0.70F + 0.30F * Mth.sin(time * 0.32F + i * 1.7F);
                    TechVfxRenderer.drawStar3D(m, vc,
                            Mth.cos(ang) * r, bob + 0.06F, Mth.sin(ang) * r,
                            0.24F * scale * twinkle, 0.06F * scale * twinkle,
                            accent, alpha * 0.90F * twinkle);
                }
            }

            // 3. P2 雷云 / P3 力竭 / 施法期间：叠加一轮倾斜的虹彩云丝光环
            if (phase >= 2 || casting) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(12.0F * Mth.sin(time * 0.08F)));
                TechVfxRenderer.drawCloudWreathXZ(poseStack.last().pose(), vc, 0.08F,
                        1.72F * scale, 0.18F * scale, 8, 0.11F * scale, -rot * 1.1F,
                        accent, alpha * 0.58F);
                poseStack.popPose();
            }

            poseStack.popPose();
        }

        private static void renderVentCloudRing(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float time, int phase, boolean sweeping, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 位于尾部散热口外缘 (+8/16 Z)
            poseStack.translate(0.0F, 0.0F, 8.0F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float spin = time * (sweeping ? 0.16F : 0.045F);
            float pulse = 0.80F + 0.20F * Mth.sin(time * (sweeping ? 0.45F : 0.18F));
            float alpha = (vulnerable ? 0.84F : (sweeping ? 0.88F : (phase >= 2 ? 0.64F : 0.50F))) * pulse;
            int outerCol = vulnerable ? NepheleEntity.COLOR_STAR_GOLD
                    : (phase >= 2 ? NepheleEntity.COLOR_AURORA_LAVENDER : NepheleEntity.COLOR_AZURE_HALO);

            TechVfxRenderer.drawCloudWreathXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.56F, 0.11F, 8, 0.10F, spin, outerCol, alpha * 0.78F);
            TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, 0.02F,
                    0.26F, 0.36F, 20, 0xFFFFFF, alpha * 0.82F);
            poseStack.popPose();
        }

        private static void renderAirSacAura(PoseStack poseStack, MultiBufferSource bufferSource,
                                             float time, boolean left, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate((left ? 2.0F : -2.0F) / 16.0F, 6.0F / 16.0F, 0);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.76F + 0.24F * Mth.sin(time * 0.28F + (left ? 0.0F : Mth.PI));
            float alpha = (vulnerable ? 0.86F : 0.68F) * pulse;
            int col = vulnerable ? NepheleEntity.COLOR_STAR_GOLD : NepheleEntity.COLOR_PEARL_PINK;
            float spin = time * 0.055F * (left ? 1.0F : -1.0F);

            TechVfxRenderer.drawCloudWreathXZ(m, vc, 0.0F, 0.54F, 0.11F, 6, 0.10F, spin, col, alpha * 0.78F);
            TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.16F, 0.0F,
                    0.30F * pulse, 0.08F * pulse, 0xFFFFFF, alpha * 0.92F);
            poseStack.popPose();
        }

        private static void renderWingtipCloudVortex(PoseStack poseStack, MultiBufferSource bufferSource,
                                                     float time, boolean left, boolean activeDive) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            Matrix4f m = poseStack.last().pose();

            float spin = time * (activeDive ? 0.22F : 0.11F) * (left ? 1.0F : -1.0F);
            float alpha = activeDive ? 0.78F : 0.50F;
            TechVfxRenderer.drawCloudWreathXY(m, vc, 0.0F, 0.0F, 0.0F,
                    activeDive ? 0.66F : 0.48F, 0.12F, 7, 0.10F, spin,
                    NepheleEntity.COLOR_CLOUD_WHITE, alpha);
            poseStack.popPose();
        }
    }
}
