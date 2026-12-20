package com.suwako.northstarplanetaddon.moon.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.RenderUtil;

public final class MoonDeerRenderer extends GeoEntityRenderer<MoonDeerEntity> {
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(
            MoonModule.NAMESPACE, "textures/entity/moon_deer_glow.png");

    public MoonDeerRenderer(EntityRendererProvider.Context context) {
        super(context, new MoonDeerModel());
        shadowRadius = 1.1F;
        addRenderLayer(new LunarLayer(this));
    }

    @Override
    protected float getDeathMaxRotation(MoonDeerEntity deer) {
        return 0; // The death clip folds the legs and lowers the neck.
    }

    @Override
    public void scaleModelForRender(float width, float height, PoseStack pose, MoonDeerEntity deer,
                                    BakedGeoModel model, boolean reRender, float partial, int light, int overlay) {
        if (!reRender && deer.isBaby()) pose.scale(0.6F, 0.6F, 0.6F);
    }

    private static final class LunarLayer extends GeoRenderLayer<MoonDeerEntity> {
        private static final RenderType EMISSIVE_TYPE = RenderType.entityTranslucentEmissive(GLOW);

        LunarLayer(GeoRenderer<MoonDeerEntity> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MoonDeerEntity entity, BakedGeoModel model,
                           RenderType type, MultiBufferSource buffer, VertexConsumer vertices,
                           float partialTick, int packedLight, int packedOverlay) {
            if (entity.isInvisible()) return;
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
            renderer.reRender(model, poseStack, buffer, entity, EMISSIVE_TYPE, vc, partialTick,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }

        @Override
        public void renderForBone(PoseStack pose, MoonDeerEntity deer, GeoBone bone, RenderType type,
                                  MultiBufferSource buffer, VertexConsumer vertices, float partial,
                                  int packedLight, int packedOverlay) {
            if (deer.isInvisible() || !deer.isAlive()) return;
            String anchor = switch (bone.getName()) {
                case "antler_tip_l" -> "antler_l";
                case "antler_tip_r" -> "antler_r";
                case "crown", "rune" -> bone.getName();
                default -> null;
            };
            if (anchor == null) return;

            // GeckoLib has already translated away from this pivot after rotating the bone.
            pose.pushPose();
            RenderUtil.translateToPivotPoint(pose, bone);
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vector4f point = new Vector4f(0, 0, 0, 1).mul(pose.last().pose());
            MoonDeerClientFx.updateBone(deer, anchor, camera.add(point.x(), point.y(), point.z()));
            if ("crown".equals(anchor)) drawCrown(pose, buffer, deer, partial);
            pose.popPose();
        }

        private static void drawCrown(PoseStack pose, MultiBufferSource buffer, MoonDeerEntity deer, float partial) {
            // A sculpted crescent is part of the rig. Only the phase rings and orbiting stars are procedural.
            var matrix = pose.last().pose();
            var vc = buffer.getBuffer(RenderType.lightning());
            int phase = deer.getSyncedPhase();
            float t = deer.tickCount + partial;
            boolean casting = deer.getCombatAnimation() != NMACombatAnimation.IDLE;
            float radius = casting ? 0.46F : 0.36F;
            float alpha = deer.isStunned() || deer.isWeakened() ? 0.34F : 0.82F;
            if (phase >= 1) {
                TechVfxRenderer.drawRingXY(matrix, vc, 0, 0, 0, 0.266F, 0.278F, 32,
                        MoonDeerClientFx.COLOR_PALE_BLUE, alpha * 0.66F);
            }
            if (phase >= 2) {
                TechVfxRenderer.drawRingXY(matrix, vc, 0, 0, 0, phase == 2 ? 0 : 0.31F,
                        phase == 2 ? 0.22F : 0.335F, 36, MoonDeerClientFx.COLOR_DREAM_AZURE, alpha * 0.6F);
            }
            int count = phase >= 2 ? 6 : 4;
            for (int i = 0; i < count; i++) {
                float angle = t * (casting ? 0.075F : 0.042F) + i * Mth.TWO_PI / count;
                float size = 0.048F + 0.022F * Mth.sin(t * 0.28F + i * 1.6F);
                TechVfxRenderer.drawStar3D(matrix, vc, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                        Mth.cos(angle * 2) * 0.12F, size, size * 0.25F, MoonDeerClientFx.COLOR_PURE_WHITE, alpha);
            }
        }
    }
}
