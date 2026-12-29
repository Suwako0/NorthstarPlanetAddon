package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import java.util.ArrayDeque;
import java.util.WeakHashMap;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.client.AphroditeClientFx;
import com.suwako.northstarplanetaddon.venus.client.model.AphroditeModel;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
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
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.RenderUtil;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 启明星圣骸 · 阿佛洛狄忒渲染器（GeckoLib + 三阶段星环/反应釜/启明耀斑特效层）。
 *
 * <p>严格遵守规格书 §3.1：不再在 P3 粗暴放大 ×2，也不再隐藏旧护甲板或渲染 P2 结茧壳；
 * 三阶段保持统一 6 格级神像体量，通过冠冕/星环/发光配色区分 P1 蚀金星冕、P2 反应釜涨潮与
 * P3 启明羽化星环，并随四态循环（COMBAT / RECOVERING / VULNERABLE / NOVA_CAST）动态反馈。</p>
 */
public class AphroditeRenderer extends GeoEntityRenderer<AphroditeEntity> {

    private static final float SHADOW_RADIUS = 1.55F;

    public AphroditeRenderer(EntityRendererProvider.Context context) {
        super(context, new AphroditeModel());
        this.shadowRadius = SHADOW_RADIUS;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new SovereignGlowLayer(this));
        this.addRenderLayer(new SovereignHaloLayer(this));
        this.addRenderLayer(new MirageLayer(this));
    }

    @Override
    protected float getDeathMaxRotation(AphroditeEntity boss) {
        return 0;
    }

    @Override
    public RenderType getRenderType(AphroditeEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    private boolean drawingEcho;

    private record Echo(Vec3 position, float yaw, long tick) {}

    private final class MirageLayer extends GeoRenderLayer<AphroditeEntity> {
        private final WeakHashMap<AphroditeEntity, ArrayDeque<Echo>> history = new WeakHashMap<>();

        MirageLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, AphroditeEntity boss, BakedGeoModel model, RenderType type,
                           MultiBufferSource buffers, VertexConsumer vertices, float partial, int light, int overlay) {
            if (drawingEcho) return;
            if (boss.getAction() != AphroditeEntity.ACTION_MIRAGE || !boss.isAlive() || boss.isInvisible()) {
                history.remove(boss);
                return;
            }
            long now = boss.level().getGameTime();
            var echoes = history.computeIfAbsent(boss, key -> new ArrayDeque<>());
            while (!echoes.isEmpty() && now - echoes.peekFirst().tick() > 13) echoes.removeFirst();
            if (echoes.isEmpty() || echoes.peekLast().position().distanceToSqr(boss.position()) > 4) {
                echoes.addLast(new Echo(boss.position(), boss.yBodyRot, now));
                if (echoes.size() > 3) echoes.removeFirst();
            }
            Vec3 current = boss.getPosition(partial);
            float yaw = Mth.rotLerp(partial, boss.yBodyRotO, boss.yBodyRot);
            var pass = RenderType.entityTranslucentEmissive(getTextureResource(boss));
            drawingEcho = true;
            try {
                for (Echo echo : echoes) {
                    Vec3 offset = echo.position().subtract(current).yRot((yaw - 180) * Mth.DEG_TO_RAD);
                    if (offset.lengthSqr() < 1) continue;
                    float fade = 1 - (now - echo.tick() + partial) / 14F;
                    int tint = (Math.round(155 * fade) << 24) | 0x75EEFF;
                    pose.pushPose();
                    pose.translate(offset.x, offset.y, offset.z);
                    pose.mulPose(Axis.YP.rotationDegrees(yaw - echo.yaw()));
                    getRenderer().reRender(model, pose, buffers, boss, pass, buffers.getBuffer(pass),
                            partial, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
                    pose.popPose();
                }
            } finally {
                drawingEcho = false;
            }
        }
    }

    /** 骨骼实时世界坐标追踪层：驱动 {@link AphroditeClientFx}。 */
    private static final class BoneTrackerLayer extends GeoRenderLayer<AphroditeEntity> {

        private static final Set<String> TRACKED = Set.of(
                "crown", "sulfur_core",
                "hand_left", "hand_right", "skirt_3",
                "pinion_left_1", "pinion_right_1", "pinion_left_2", "pinion_right_2"
        );

        BoneTrackerLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (getRenderer() instanceof AphroditeRenderer r && r.drawingEcho) return;
            String name = bone.getName();
            if (!TRACKED.contains(name)) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            float tip = (animatable.getPhase() == 3 ? 26.0F : animatable.getPhase() == 2 ? 22.0F : 18.0F) / 16;
            Vector4f offset = switch (name) {
                case "pinion_left_1", "pinion_left_2" -> new Vector4f(-tip, 0.14F, 0, 1);
                case "pinion_right_1", "pinion_right_2" -> new Vector4f(tip, 0.14F, 0, 1);
                case "crown" -> new Vector4f(0.0F, 12.0F / 16.0F, 0.0F, 1.0F);
                case "sulfur_core" -> new Vector4f(0.0F, 0.0F, -2.5F / 16.0F, 1.0F);
                case "hand_left", "hand_right" -> new Vector4f(0.0F, -9.0F / 16.0F, -1.0F / 16.0F, 1.0F);
                case "skirt_3" -> new Vector4f(0.0F, -12.0F / 16.0F, 0.0F, 1.0F);
                default -> new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
            };
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, bone);
            offset.mul(poseStack.last().pose());
            poseStack.popPose();
            AphroditeClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + offset.x(), cam.y + offset.y(), cam.z + offset.z()));
        }
    }

    /** 三阶段 + 四态循环动态自发光脉动层。 */
    private static final class SovereignGlowLayer extends GeoRenderLayer<AphroditeEntity> {

        private static final Set<String> GLOW_BONES = Set.of(
                "sulfur_core", "sac_left", "sac_right",
                "crown", "visor", "hand_left", "hand_right", "skirt_3"
        );

        SovereignGlowLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (getRenderer() instanceof AphroditeRenderer r && r.drawingEcho) return;
            if (!animatable.isAlive() || animatable.isDormant()) {
                return;
            }
            String name = bone.getName();
            if (!GLOW_BONES.contains(name)) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            AbstractBossEntity.OrbitalCycleState orbital = animatable.getOrbitalCycleState();
            boolean vulnerable = orbital == AbstractBossEntity.OrbitalCycleState.VULNERABLE;
            boolean recovering = orbital == AbstractBossEntity.OrbitalCycleState.RECOVERING;
            boolean nova = orbital == AbstractBossEntity.OrbitalCycleState.NOVA_CAST;
            boolean casting = animatable.getAction() != AphroditeEntity.ACTION_NONE;
            boolean isCore = "sulfur_core".equals(name);
            boolean isHand = "hand_left".equals(name) || "hand_right".equals(name);
            boolean isCrown = "crown".equals(name) || "visor".equals(name);

            if (isHand && !casting && !nova && phase < 3) {
                return;
            }

            int r, g, b, alpha;
            if (vulnerable) {
                float shimmer = 0.45F + 0.55F * Math.abs(Mth.sin(time * 0.52F));
                r = 0xF4;
                g = 0xFF;
                b = 0xD6;
                alpha = Math.round((isCore ? 200 : (isCrown ? 150 : 100)) * shimmer);
            } else if (nova) {
                float pulse = 0.65F + 0.35F * Mth.sin(time * 0.65F);
                r = phase >= 3 ? 0x9A : 0xFF;
                g = phase >= 3 ? 0xFB : 0xDE;
                b = phase >= 3 ? 0xFF : 0x5A;
                alpha = Math.round((isCore || isCrown ? 185 : 120) * pulse);
            } else if (recovering) {
                float pulse = 0.55F + 0.45F * Mth.sin(time * 0.28F);
                r = phase >= 3 ? 0x7D : 0xD8;
                g = phase >= 3 ? 0xF9 : 0xFF;
                b = phase >= 3 ? 0xFF : 0x4A;
                alpha = Math.round((isCore || isCrown ? 165 : 95) * pulse);
            } else if (phase >= 3) {
                float pulse = 0.62F + 0.38F * Mth.sin(time * 0.24F);
                r = isCrown ? 0xFF : 0x7D;
                g = isCrown ? 0xE5 : 0xF9;
                b = isCrown ? 0x80 : 0xFF;
                alpha = Math.round((isCore || isCrown ? 165 : 85) * pulse);
            } else if (phase == 2) {
                float pulse = 0.60F + 0.40F * Mth.sin(time * 0.22F);
                r = 0xC8;
                g = 0xFF;
                b = 0x3E;
                alpha = Math.round((isCore ? 155 : (isCrown ? 115 : 82)) * pulse);
            } else {
                float pulse = 0.56F + 0.44F * Mth.sin(time * 0.14F);
                r = isCrown ? 0xE0 : 0x9C;
                g = isCrown ? 0xB8 : 0xFF;
                b = isCrown ? 0x52 : 0x38;
                alpha = Math.round((isCore ? 120 : (isCrown ? 105 : 60)) * pulse);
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

    /** 3D 启明星环、反应釜核心与裙摆光环渲染层。 */
    private static final class SovereignHaloLayer extends GeoRenderLayer<AphroditeEntity> {

        SovereignHaloLayer(GeoRenderer<AphroditeEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AphroditeEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (getRenderer() instanceof AphroditeRenderer r && r.drawingEcho) return;
            if (!animatable.isAlive() || animatable.isDormant()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            AbstractBossEntity.OrbitalCycleState orbital = animatable.getOrbitalCycleState();
            boolean vulnerable = orbital == AbstractBossEntity.OrbitalCycleState.VULNERABLE;
            boolean nova = orbital == AbstractBossEntity.OrbitalCycleState.NOVA_CAST;
            boolean casting = animatable.getAction() != AphroditeEntity.ACTION_NONE || nova;

            if (name.startsWith("pinion_") || (!BoneTrackerLayer.TRACKED.contains(name) && !"halo".equals(name))) return;
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, bone);
            if ("crown".equals(name)) {
                renderCrownHalo(poseStack, bufferSource, time, phase, casting, vulnerable, nova);
            } else if ("sulfur_core".equals(name)) {
                renderCoreSigil(poseStack, bufferSource, time, phase, casting, vulnerable, nova);
            } else if ("hand_left".equals(name) || "hand_right".equals(name)) {
                if (casting || nova || phase >= 3) {
                    renderPalmSigil(poseStack, bufferSource, time, phase, casting, vulnerable, nova, "hand_left".equals(name));
                }
            } else if ("skirt_3".equals(name)) {
                renderSkirtRing(poseStack, bufferSource, time, phase, casting, vulnerable);
            } else if ("halo".equals(name) && phase >= 3) {
                renderStarWheel(poseStack, bufferSource, time, casting, nova);
            }
            poseStack.popPose();
        }

        private static void renderCrownHalo(PoseStack poseStack, MultiBufferSource bufferSource,
                                            float time, int phase, boolean casting,
                                            boolean vulnerable, boolean nova) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate(0.0F, 13.5F / 16.0F, 0.0F);
            Matrix4f m = poseStack.last().pose();

            float speed = nova ? 2.8F : (casting ? 1.9F : (phase >= 3 ? 1.4F : 0.9F));
            float phaseAngle = time * 0.055F * speed;
            float pulse = 0.84F + 0.16F * Mth.sin(time * (casting ? 0.36F : 0.16F));
            float alpha = (nova || phase >= 3 ? 0.88F : 0.68F) * pulse;
            float scale = nova ? 1.32F : (phase >= 3 ? 1.18F : 1.02F);

            int primary = vulnerable ? AphroditeEntity.COLOR_STAR_WHITE
                    : (phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_GOLD : AphroditeEntity.COLOR_TARNISHED_GOLD);
            int accent = vulnerable ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN
                    : (phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN : AphroditeEntity.COLOR_ACID_LIME);

            // 冠顶专属八芒启明星盘 + 4 枚环绕悬浮圣瓷棱晶
            TechVfxRenderer.drawPhosphorosStarXZ(m, vc, 0.02F, 0.96F * scale, phaseAngle, primary, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.88F);
            TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F, 0.78F * scale, 0.05F * scale, 8, 0.065F * scale, -phaseAngle * 1.25F, accent, alpha * 0.78F);
            for (int i = 0; i < 4; i++) {
                float a = -phaseAngle * 0.8F + i * Mth.HALF_PI;
                float r = 1.05F * scale;
                TechVfxRenderer.drawDiamondPrism3D(m, vc, Mth.cos(a) * r, 0.08F + 0.06F * Mth.sin(time * 0.2F + i), Mth.sin(a) * r,
                        0.08F * scale, 0.22F * scale, accent, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.85F);
            }

            poseStack.popPose();
        }

        // The physical wheel is parented to the body, independent of head rotation.
        private static void renderStarWheel(PoseStack poseStack, MultiBufferSource buffers, float time,
                                            boolean casting, boolean nova) {
            VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
            Matrix4f m = poseStack.last().pose();
            float alpha = nova ? 0.85F : casting ? 0.63F : 0.36F;
            TechVfxRenderer.drawRingXY(m, vc, 0, 0, 0, 1.89F, 1.96F, 64,
                    AphroditeEntity.COLOR_PHOSPHOROS_GOLD, alpha);
            TechVfxRenderer.drawRingXY(m, vc, 0, 0, 0, 2.14F, 2.18F, 64,
                    AphroditeEntity.COLOR_PHOSPHOROS_CYAN, alpha);
            if (casting) {
                TechVfxRenderer.drawPhosphorosStarXY(m, vc, 0, 0, -0.03F,
                        2.32F, time * 0.04F, AphroditeEntity.COLOR_PHOSPHOROS_CYAN,
                        AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.65F);
            }
        }

        private static void renderCoreSigil(PoseStack poseStack, MultiBufferSource bufferSource,
                                            float time, int phase, boolean casting, boolean vulnerable, boolean nova) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.0F, -3.6F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float spin = time * (nova ? 0.24F : (vulnerable ? 0.20F : (casting ? 0.14F : 0.065F)));
            float pulse = 0.80F + 0.20F * Mth.sin(time * (vulnerable || nova ? 0.48F : 0.18F));
            float alpha = (vulnerable || nova ? 0.94F : (phase >= 3 ? 0.86F : 0.70F)) * pulse;
            float scale = nova ? 1.38F : (casting ? 1.15F : 1.0F);

            int outerCol = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_GOLD : AphroditeEntity.COLOR_TARNISHED_GOLD;
            int innerCol = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN : AphroditeEntity.COLOR_SULFUR_CHARTREUSE;

            // 胸口启明星盘八芒印记 + 炽白核心星芒
            TechVfxRenderer.drawPhosphorosStarXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.58F * scale, spin, outerCol, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.88F);
            TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, -0.015F,
                    0.34F * scale, 0.40F * scale, 20, innerCol, alpha * 0.86F);
            TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, -0.03F,
                    (vulnerable || nova ? 0.42F : 0.30F) * pulse * scale, 0.09F * pulse,
                    AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.96F);
            poseStack.popPose();
        }

        private static void renderPalmSigil(PoseStack poseStack, MultiBufferSource bufferSource,
                                            float time, int phase, boolean casting, boolean vulnerable, boolean nova,
                                            boolean left) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate(0.0F, -8.5F / 16.0F, -2.0F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float dir = left ? 1.0F : -1.0F;
            float spin = dir * time * (nova ? 0.28F : 0.16F);
            float pulse = 0.80F + 0.20F * Mth.sin(time * 0.32F + (left ? 0.0F : 1.5F));
            float scale = nova ? 1.35F : (casting ? 1.05F : 0.58F);
            float alpha = (nova ? 0.92F : (casting ? 0.84F : 0.48F)) * pulse;

            int primary = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN : AphroditeEntity.COLOR_SULFUR_CHARTREUSE;
            int accent = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_GOLD : AphroditeEntity.COLOR_TARNISHED_GOLD;

            TechVfxRenderer.drawPhosphorosStarXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.44F * scale, spin, accent, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.88F);
            TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, -0.015F,
                    0.26F * scale, 0.31F * scale, 18, primary, alpha * 0.82F);
            TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, -0.025F,
                    0.22F * scale, 0.065F * scale, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.95F);
            poseStack.popPose();
        }

        private static void renderSkirtRing(PoseStack poseStack, MultiBufferSource bufferSource,
                                            float time, int phase, boolean casting, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            poseStack.translate(0.0F, -14.0F / 16.0F, 0.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.80F + 0.20F * Mth.sin(time * 0.16F);
            float alpha = (vulnerable || casting ? 0.74F : (phase >= 2 ? 0.62F : 0.48F)) * pulse;
            float flow = time * 0.055F;

            int c0 = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_CYAN : AphroditeEntity.COLOR_TARNISHED_GOLD;
            int c1 = phase >= 3 ? AphroditeEntity.COLOR_PHOSPHOROS_GOLD : AphroditeEntity.COLOR_ACID_LIME;

            if (phase >= 3) {
                // P3 圣瓷星光柱底座星盘 + 6 枚公转圣瓷棱晶
                TechVfxRenderer.drawPhosphorosStarXZ(m, vc, 0.04F, 1.72F, flow, c1, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.84F);
                TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F, 1.48F, 0.06F, 8, 0.09F, -flow * 1.2F, c0, alpha * 0.82F);
                for (int i = 0; i < 6; i++) {
                    float a = flow * 1.15F + i * (Mth.TWO_PI / 6.0F);
                    float r = 1.62F;
                    float yBob = 0.22F + 0.14F * Mth.sin(time * 0.18F + i * 1.1F);
                    TechVfxRenderer.drawDiamondPrism3D(m, vc, Mth.cos(a) * r, yBob, Mth.sin(a) * r,
                            0.09F, 0.26F, (i % 2 == 0) ? c0 : c1, AphroditeEntity.COLOR_STAR_WHITE, alpha * 0.86F);
                }
            } else {
                TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.0F, 1.58F, 0.10F, 8, 0.12F, flow, c0, alpha * 0.78F);
                TechVfxRenderer.drawAcidCausticRingXZ(m, vc, 0.04F, 1.38F, 0.08F, 8, 0.09F, -flow * 1.25F, c1, alpha * 0.84F);
            }
            poseStack.popPose();
        }
    }
}
