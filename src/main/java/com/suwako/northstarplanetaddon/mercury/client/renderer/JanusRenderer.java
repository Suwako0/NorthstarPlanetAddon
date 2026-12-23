package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.client.JanusClientFx;
import com.suwako.northstarplanetaddon.mercury.client.model.JanusModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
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
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 雅努斯渲染器（GeckoLib + 冰与火交织特效层）。
 *
 * <h2>昼夜两套配色，几何只有一套</h2>
 * <p>机械仲裁体只有一个正面（方碑头 + 单条眼缝），昼夜差别只在贴图配色与元素特效：
 * 昼面烈焰熔金、夜面暮紫霜晶，两者于双面光轮中交织共鸣。</p>
 *
 * <h2>冰火特效渲染层</h2>
 * <ul>
 *   <li>{@link BoneTrackerLayer}：每帧捕获胸核、光环、长枪尖端、脚下、肩甲与盾环的实时世界坐标，
 *       驱动 {@link JanusClientFx} 精确发射火焰与雪花粒子；</li>
 *   <li>{@link DualElementHaloLayer}：背部悬浮冰火交织 3D 光轮（昼面主日冕烈焰 + 副霜雪环；夜面主六角晶雪 + 副熔金环），
 *       并在施法与形态切换时点亮枪尖元素冠与足下冰火阵。</li>
 * </ul>
 *
 * <h2>缩放</h2>
 * <p>模型按 2 倍尺度建（约 131 单位 ≈ 8.2 格），这里缩 0.5 → 4.1 格，与设计案的 2.2 × 4.0 判定箱对齐。</p>
 */
public class JanusRenderer extends GeoEntityRenderer<JanusEntity> {

    private static final float MODEL_SCALE = 0.5F;
    private static final float SHADOW_RADIUS = 1.15F;

    public JanusRenderer(EntityRendererProvider.Context context) {
        super(context, new JanusModel());
        this.shadowRadius = SHADOW_RADIUS;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new DualElementHaloLayer(this));
    }

    @Override
    protected float getDeathMaxRotation(JanusEntity boss) {
        return 0; // Authored collapse/roll already rotates the rig.
    }

    @Override
    public RenderType getRenderType(JanusEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void preRender(PoseStack poseStack, JanusEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }

    /**
     * 骨骼实时世界坐标追踪层：捕获关键骨骼的当前帧世界坐标供 {@link JanusClientFx} 发射火焰与雪花粒子。
     */
    private static final class BoneTrackerLayer extends GeoRenderLayer<JanusEntity> {

        private static final Set<String> TRACKED = Set.of(
                "sun", "head", "halo", "spear_tip", "base_ring",
                "pauldron_left", "pauldron_right", "shield"
        );

        BoneTrackerLayer(GeoRenderer<JanusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, JanusEntity animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                                  int packedLight, int packedOverlay) {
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
            if ("head".equals(name)) poseStack.translate(0, 6.0 / 16, -10.0 / 16);
            Vector4f point = new Vector4f(0, 0, 0, 1).mul(poseStack.last().pose());
            poseStack.popPose();
            JanusClientFx.updateBone(animatable, "sun".equals(name) ? "chest" : name,
                    cam.add(point.x(), point.y(), point.z()));
        }
    }

    /**
     * 冰与火交织 3D 几何光效层：
     * <ol>
     *   <li>背部悬浮双面光轮：昼形态以旋转烈焰日冕为主、淡雅六角雪花反向嵌套；
     *       夜形态以旋转六角晶雪为主、炽金日冕内环反向呼应；切换/破防时冰火同时盛放；</li>
     *   <li>头顶光环与脚下外沿叠加轻量级冰火旋转星环；</li>
     *   <li>长枪枪尖在常驻与施法时绽放火焰枪芒（昼）或六角冰晶枪冠（夜）。</li>
     * </ol>
     */
    private static final class DualElementHaloLayer extends GeoRenderLayer<JanusEntity> {

        DualElementHaloLayer(GeoRenderer<JanusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, JanusEntity animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                                  int packedLight, int packedOverlay) {
            if (!animatable.isAlive() || animatable.isInvisible()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            boolean day = animatable.isDayFormSynced();
            boolean exposed = animatable.isExposedSynced();
            int action = animatable.getAction();
            boolean switching = action == JanusEntity.ACTION_FORM_SWITCH;
            boolean casting = action != JanusEntity.ACTION_NONE;

            if (!casting && !exposed) return;
            if (!"chest".equals(name) && !"halo".equals(name)
                    && !"spear_tip".equals(name) && !"shield".equals(name) && !"base_ring".equals(name)) return;
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, bone);
            switch (name) {
                case "shield" -> {
                    if (action == JanusEntity.ACTION_FREEZE || action == JanusEntity.ACTION_SHADOW || switching) {
                        float age = animatable.level().getGameTime() - animatable.actionStart() + partialTick;
                        float impact = switching ? 18 : action == JanusEntity.ACTION_FREEZE ? 19 : 15;
                        float progress = Mth.clamp(age / impact, 0, 1);
                        float fade = Mth.clamp((animatable.actionDuration() - age) / 7, 0, 1);
                        float radius = 0.74F + 0.69F * progress * progress;
                        poseStack.translate(-0.42, 0, 0);
                        poseStack.mulPose(Axis.YP.rotationDegrees(90));
                        var matrix = poseStack.last().pose();
                        var vc = bufferSource.getBuffer(RenderType.lightning());
                        TechVfxRenderer.drawGearXY(matrix, vc, 0, 0, 0, radius - 0.08F, radius,
                                0.09F, 12, 6, age * 0.08F, JanusEntity.COLOR_FROST_CYAN, 0.74F * fade);
                        TechVfxRenderer.drawSnowflakeXY(matrix, vc, 0, 0, -0.04F, radius * 0.86F,
                                -age * 0.12F, JanusEntity.COLOR_FROST_WHITE, 0.85F * progress * fade);
                    }
                }
                case "chest" -> renderBackDualWheel(poseStack, bufferSource, time, day, exposed, switching, casting);
                case "halo" -> renderCrownAccent(poseStack, bufferSource, time, day, switching, casting);
                case "spear_tip" -> renderSpearTipAura(poseStack, bufferSource, time, day, switching, casting);
                case "base_ring" -> renderPedestalAura(poseStack, bufferSource, time, day, switching, casting);
            }
            poseStack.popPose();
        }

        private static void renderBackDualWheel(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float time, boolean day, boolean exposed,
                                                boolean switching, boolean casting) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            float bob = Mth.sin(time * 0.075F) * 0.08F;
            poseStack.translate(0.0F, 14.5F / 16.0F + bob, 20.0F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float spinMul = switching ? 4.2F : (casting ? 2.2F : 1.0F);
            float scale = switching ? 1.18F : (casting ? 1.08F : 1.0F);
            float rot = time * 0.028F * spinMul;
            float pulse = 0.82F + 0.18F * Mth.sin(time * 0.16F);

            float fireAlpha;
            float frostAlpha;
            if (switching) {
                fireAlpha = 0.92F;
                frostAlpha = 0.92F;
            } else if (exposed) {
                float steady = 0.68F + 0.12F * Mth.sin(time * 0.14F);
                fireAlpha = steady;
                frostAlpha = steady;
            } else if (day) {
                fireAlpha = (casting ? 0.94F : 0.82F) * pulse;
                frostAlpha = (casting ? 0.36F : 0.28F) * pulse;
            } else {
                fireAlpha = (casting ? 0.36F : 0.28F) * pulse;
                frostAlpha = (casting ? 0.94F : 0.84F) * pulse;
            }

            // 烈焰日冕外轮（昼面主导，夜面退居内衬余烬光环，体现冰火交织）
            float sunIn = (day || switching ? 1.32F : 0.92F) * scale;
            float sunOut = (day || switching ? 1.98F : 1.28F) * scale;
            TechVfxRenderer.drawSolarCoronaXY(m, vc, 0.0F, 0.0F, day ? -0.02F : 0.04F,
                    sunIn, sunOut, 12, rot,
                    JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_CORE, fireAlpha);

            // 六角晶雪光轮（夜面主导，昼面退居外衬冷霜晶格，体现冰火交织）
            float snowR = (!day || switching ? 1.92F : 1.26F) * scale;
            TechVfxRenderer.drawSnowflakeXY(m, vc, 0.0F, 0.0F, day ? 0.04F : -0.02F,
                    snowR, -rot * 0.85F,
                    JanusEntity.COLOR_FROST_CYAN, frostAlpha);

            // 精致中心白晶核心环
            TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.56F * scale, 0.64F * scale, 28,
                    day ? JanusEntity.COLOR_SOLAR_GOLD : JanusEntity.COLOR_FROST_WHITE,
                    Math.max(fireAlpha, frostAlpha) * 0.85F);
            if (!day || switching) {
                TechVfxRenderer.drawSnowflakeXY(m, vc, 0.0F, 0.0F, -0.03F,
                        0.82F * scale, rot * 1.4F,
                        JanusEntity.COLOR_FROST_WHITE, frostAlpha * 0.88F);
            }
            if (switching || casting) {
                float starR = (switching ? 0.52F : 0.34F) * pulse;
                TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, 0.0F,
                        starR, starR * 0.24F,
                        day ? JanusEntity.COLOR_SOLAR_CORE : JanusEntity.COLOR_FROST_WHITE, 0.92F);
            }

            poseStack.popPose();
        }

        private static void renderCrownAccent(PoseStack poseStack, MultiBufferSource bufferSource,
                                              float time, boolean day, boolean switching, boolean casting) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            Matrix4f m = poseStack.last().pose();
            float alpha = (switching ? 0.90F : (casting ? 0.78F : 0.56F)) * (0.85F + 0.15F * Mth.sin(time * 0.22F));
            float rot = time * (switching ? 0.14F : 0.045F);

            if (day || switching) {
                TechVfxRenderer.drawSolarCoronaXZ(m, vc, 0.06F, 0.94F, 1.32F, 12, rot,
                        JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_CORE, alpha);
            }
            if (!day || switching) {
                TechVfxRenderer.drawSnowflakeXZ(m, vc, 0.10F, 1.24F, -rot * 1.1F,
                        JanusEntity.COLOR_FROST_CYAN, alpha);
                // 6 颗环绕头冠的霜白星点
                for (int i = 0; i < 6; i++) {
                    float ang = -rot * 1.1F + i * (Mth.TWO_PI / 6.0F);
                    TechVfxRenderer.drawStar3D(m, vc,
                            Mth.cos(ang) * 1.18F, 0.14F, Mth.sin(ang) * 1.18F,
                            0.18F, 0.045F, JanusEntity.COLOR_FROST_WHITE, alpha * 0.90F);
                }
            }
            poseStack.popPose();
        }

        private static void renderSpearTipAura(PoseStack poseStack, MultiBufferSource bufferSource,
                                               float time, boolean day, boolean switching, boolean casting) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 长枪枪尖位置

            Matrix4f sm = poseStack.last().pose();
            float pulse = 0.84F + 0.16F * Mth.sin(time * 0.55F);
            float baseAlpha = switching ? 0.95F : (casting ? 0.88F : 0.48F);

            // 枪尖星芒
            float starR = (casting || switching ? 0.68F : 0.34F) * pulse;
            TechVfxRenderer.drawStar3D(sm, vc, 0.0F, 0.0F, 0.0F,
                    starR, starR * 0.24F,
                    day ? JanusEntity.COLOR_SOLAR_CORE : JanusEntity.COLOR_FROST_WHITE, baseAlpha);
            TechVfxRenderer.drawStar3D(sm, vc, 0.0F, 0.0F, 0.0F,
                    starR * 1.38F, starR * 0.26F,
                    day ? JanusEntity.COLOR_SOLAR_FLAME : JanusEntity.COLOR_FROST_CYAN, baseAlpha * 0.62F);

            // 垂直于枪身的旋转元素光环（昼 = 日冕火环，夜 = 晶雪环）
            if (casting || switching) {
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                Matrix4f rm = poseStack.last().pose();
                if (day || switching) {
                    TechVfxRenderer.drawSolarCoronaXY(rm, vc, 0.0F, 0.0F, 0.0F,
                            0.46F, 0.78F, 8, time * 0.22F,
                            JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_GOLD, baseAlpha * 0.86F);
                }
                if (!day || switching) {
                    TechVfxRenderer.drawSnowflakeXY(rm, vc, 0.0F, 0.0F, 0.02F,
                            0.76F, -time * 0.20F,
                            JanusEntity.COLOR_FROST_CYAN, baseAlpha * 0.88F);
                }
            }
            poseStack.popPose();
        }

        private static void renderPedestalAura(PoseStack poseStack, MultiBufferSource bufferSource,
                                               float time, boolean day, boolean switching, boolean casting) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            Matrix4f m = poseStack.last().pose();
            float alpha = (switching ? 0.85F : (casting ? 0.65F : 0.38F)) * (0.85F + 0.15F * Mth.sin(time * 0.14F));
            float rot = time * 0.025F;

            // 脚下外沿交织旋转的冰火底座纹环（外径 ~2.45 本地单位 ≈ 1.22 格）
            if (day || switching) {
                TechVfxRenderer.drawSolarCoronaXZ(m, vc, 0.12F, 2.32F, 2.78F, 12, rot,
                        JanusEntity.COLOR_SOLAR_FLAME, JanusEntity.COLOR_SOLAR_GOLD, alpha);
                TechVfxRenderer.drawSnowflakeXZ(m, vc, 0.06F, 2.18F, -rot * 0.7F,
                        JanusEntity.COLOR_FROST_CYAN, alpha * (switching ? 0.90F : 0.30F));
            } else {
                TechVfxRenderer.drawSnowflakeXZ(m, vc, 0.12F, 2.62F, -rot,
                        JanusEntity.COLOR_FROST_CYAN, alpha);
                TechVfxRenderer.drawSolarCoronaXZ(m, vc, 0.06F, 2.10F, 2.38F, 12, rot * 0.7F,
                        JanusEntity.COLOR_SOLAR_GOLD, JanusEntity.COLOR_SOLAR_CORE, alpha * 0.28F);
            }
            poseStack.popPose();
        }
    }
}
