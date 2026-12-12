package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.client.JanusClientFx;
import com.suwako.northstarplanetaddon.mercury.client.model.JanusModel;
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
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 雅努斯渲染器（GeckoLib + 冰与火交织特效层）。
 *
 * <h2>昼夜两套配色，几何只有一套</h2>
 * <p>机械仲裁体只有一个正面（方碑头 + 单条眼缝），昼夜差别只在贴图配色与元素特效：
 * 昼面烈焰熔金、夜面霜雪冰蓝，两者于双面光轮中交织共鸣。</p>
 *
 * <h2>冰火特效渲染层</h2>
 * <ul>
 *   <li>{@link BoneTrackerLayer}：每帧捕获胸核、光环、长枪尖端、浮空石座、肩甲与金链末端的实时世界坐标，
 *       驱动 {@link JanusClientFx} 精确发射火焰与雪花粒子；</li>
 *   <li>{@link DualCoreGlowLayer}：按昼/夜形态与破防状态为日轮核心、头部眼缝、光环、长枪与石座叠加全亮自发光；</li>
 *   <li>{@link DualElementHaloLayer}：背部悬浮冰火交织 3D 光轮（昼面主日冕烈焰 + 副霜雪环；夜面主六角晶雪 + 副熔金环），
 *       并在施法与形态切换时点亮枪尖元素冠与石座冰火底座环。</li>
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
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new DualCoreGlowLayer(this));
        this.addRenderLayer(new DualElementHaloLayer(this));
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
                "chest", "head", "halo", "spear", "base_ring",
                "pauldron_left", "pauldron_right", "chain16"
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
            if ("spear".equals(name)) {
                // 长枪枢轴在 (33.5, 74, 0)，枪尖顶点在 y=131.7（相对偏移 +57.7 单位）
                Vector4f tip = new Vector4f(0.0F, 57.7F / 16.0F, 0.0F, 1.0F).mul(poseStack.last().pose());
                JanusClientFx.updateBone(animatable, "spear_tip",
                        new Vec3(cam.x + tip.x(), cam.y + tip.y(), cam.z + tip.z()));
                return;
            }
            if ("chest".equals(name)) {
                // 胸口日轮中心位于枢轴上方 11 单位、正面 -6.5 单位
                Vector4f core = new Vector4f(0.0F, 11.0F / 16.0F, -6.5F / 16.0F, 1.0F).mul(poseStack.last().pose());
                JanusClientFx.updateBone(animatable, "chest",
                        new Vec3(cam.x + core.x(), cam.y + core.y(), cam.z + core.z()));
                return;
            }
            if ("head".equals(name)) {
                Vector4f eye = new Vector4f(0.0F, 5.0F / 16.0F, -4.0F / 16.0F, 1.0F).mul(poseStack.last().pose());
                JanusClientFx.updateBone(animatable, "head",
                        new Vec3(cam.x + eye.x(), cam.y + eye.y(), cam.z + eye.z()));
                return;
            }
            Vector4f origin = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(poseStack.last().pose());
            JanusClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + origin.x(), cam.y + origin.y(), cam.z + origin.z()));
        }
    }

    /**
     * 昼夜双面核心与光环动态自发光层：
     * 昼面燃起熔金烈焰呼吸辉光，夜面绽放冰青寒霜清辉，破防时呈冰火交替热冲击急闪。
     */
    private static final class DualCoreGlowLayer extends GeoRenderLayer<JanusEntity> {

        private static final Set<String> GLOW_BONES = Set.of("chest", "head", "halo", "spear", "base_ring");

        DualCoreGlowLayer(GeoRenderer<JanusEntity> renderer) {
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
            if (!GLOW_BONES.contains(name)) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            boolean day = animatable.isDayFormSynced();
            boolean exposed = animatable.isExposedSynced();
            int action = animatable.getAction();
            boolean switching = action == JanusEntity.ACTION_FORM_SWITCH;
            boolean casting = action != JanusEntity.ACTION_NONE;

            boolean highPriorityBone = "halo".equals(name) || "chest".equals(name) || "head".equals(name);
            int r, g, b, alpha;
            if (switching) {
                // 昼夜切换瞬间：冰青与熔金高频交替脉动
                float blend = 0.5F + 0.5F * Mth.sin(time * 0.95F);
                r = Math.round(Mth.lerp(blend, 0x7C, 0xFF));
                g = Math.round(Mth.lerp(blend, 0xE6, 0xA8));
                b = Math.round(Mth.lerp(blend, 0xFF, 0x36));
                alpha = highPriorityBone ? 185 : 135;
            } else if (exposed) {
                // 破防热冲击：不稳定闪烁的白热与冰火裂隙光
                float flicker = 0.35F + 0.55F * Math.max(0.0F, Mth.sin(time * 0.85F) * Mth.cos(time * 1.9F));
                boolean frostFlash = Mth.sin(time * 0.65F) > 0.0F;
                r = frostFlash ? 0xB8 : 0xFF;
                g = frostFlash ? 0xF2 : 0xCC;
                b = frostFlash ? 0xFF : 0x88;
                alpha = Math.round((highPriorityBone ? 175 : 115) * flicker);
            } else if (day) {
                // 昼面烈焰熔金呼吸
                float pulse = 0.62F + 0.38F * Mth.sin(time * (casting ? 0.36F : 0.14F));
                r = 0xFF;
                g = "halo".equals(name) ? 0xC8 : 0x8E;
                b = "halo".equals(name) ? 0x4C : 0x26;
                int baseAlpha = "halo".equals(name) ? 165 : ("spear".equals(name) ? (casting ? 160 : 78) : 112);
                alpha = Math.round(baseAlpha * pulse);
            } else {
                // 夜面冰青霜雪清辉
                float pulse = 0.62F + 0.38F * Mth.sin(time * (casting ? 0.34F : 0.12F));
                r = "halo".equals(name) ? 0xC8 : 0x78;
                g = "halo".equals(name) ? 0xF4 : 0xE2;
                b = 0xFF;
                int baseAlpha = "halo".equals(name) ? 170 : ("spear".equals(name) ? (casting ? 165 : 82) : 118);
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
     * 冰与火交织 3D 几何光效层：
     * <ol>
     *   <li>背部悬浮双面光轮：昼形态以旋转烈焰日冕为主、淡雅六角雪花反向嵌套；
     *       夜形态以旋转六角晶雪为主、炽金日冕内环反向呼应；切换/破防时冰火同时盛放；</li>
     *   <li>头顶光环与浮空石座外沿叠加轻量级冰火旋转星环；</li>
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

            if ("chest".equals(name)) {
                renderBackDualWheel(poseStack, bufferSource, time, day, exposed, switching, casting);
                return;
            }
            if ("halo".equals(name)) {
                renderCrownAccent(poseStack, bufferSource, time, day, switching, casting);
                return;
            }
            if ("spear".equals(name)) {
                renderSpearTipAura(poseStack, bufferSource, time, day, switching, casting);
                return;
            }
            if ("base_ring".equals(name)) {
                renderPedestalAura(poseStack, bufferSource, time, day, switching, casting);
            }
        }

        private static void renderBackDualWheel(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float time, boolean day, boolean exposed,
                                                boolean switching, boolean casting) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 胸骨枢轴在 (0, 86, 0)，背部在 z=+9.2；光轮悬浮于上背正后方 z=+14.8, y=+14.5
            float bob = Mth.sin(time * 0.075F) * 0.08F;
            poseStack.translate(0.0F, 14.5F / 16.0F + bob, 14.8F / 16.0F);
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
                float flicker = 0.45F + 0.40F * Math.abs(Mth.sin(time * 0.55F));
                fireAlpha = flicker;
                frostAlpha = flicker;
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
            poseStack.translate(0.0F, 57.7F / 16.0F, 0.0F);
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

            // 浮空石座外沿交织旋转的冰火底座纹环（外径 ~2.45 本地单位 ≈ 1.22 格）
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
