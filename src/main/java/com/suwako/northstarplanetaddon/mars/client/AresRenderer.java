package com.suwako.northstarplanetaddon.mars.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.entity.AresEntity;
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
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 熔核巨像·阿瑞斯渲染：GeckoLib 自定义模型（约 3.4 格高的机械巨像，胸口有可暴露的星核）。
 *
 * <p>科技风特效增强：</p>
 * <ul>
 *   <li>{@link BoneTrackerLayer}：每帧捕获核心/喷口/拳部/足部/翼尖骨骼的实时世界坐标，
 *       驱动 {@link AresClientFx} 精确发射粒子；</li>
 *   <li>{@link CoreGlowLayer}：按核心温度动态调制 {@code core} 与 {@code core_ring} 的全亮自发光与脉动；</li>
 *   <li>{@link ShieldLayer}：为 {@code shield} 骨骼叠加全亮六边形半透明力场 + 滚动扫描能量纹
 *       （{@code RenderType.energySwirl}）与受击/冷却青白电弧闪光。</li>
 * </ul>
 */
public class AresRenderer extends GeoEntityRenderer<AresEntity> {

    /** 阶段 1（基础形态）：与 {@code ares.png} 完全一致的拷贝。 */
    private static final ResourceLocation TEXTURE_PHASE_1 =
            MarsModule.id("textures/entity/ares_phase1.png");
    /** 阶段 2（炽热形态）：熔渣色系烧红提亮 + 橙色描边。 */
    private static final ResourceLocation TEXTURE_PHASE_2 =
            MarsModule.id("textures/entity/ares_phase2.png");
    /** 阶段 3（过载形态）：核心发白热、外壳压暗、大面裂纹。 */
    private static final ResourceLocation TEXTURE_PHASE_3 =
            MarsModule.id("textures/entity/ares_phase3.png");

    /** 护盾外壳贴图（无缝六边形能量网格）。 */
    private static final ResourceLocation SHIELD_TEXTURE =
            MarsModule.id("textures/entity/ares_shield.png");

    public AresRenderer(EntityRendererProvider.Context context) {
        super(context, new PhaseModel());
        this.shadowRadius = 1.8F;
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new CoreGlowLayer(this));
        this.addRenderLayer(new ShieldLayer(this));
    }

    /** 阶段 → 贴图。越界值一律回退到阶段 1，避免出现 missing texture。 */
    static ResourceLocation textureFor(int phase) {
        if (phase >= 3) {
            return TEXTURE_PHASE_3;
        }
        if (phase == 2) {
            return TEXTURE_PHASE_2;
        }
        return TEXTURE_PHASE_1;
    }

    @Override
    public RenderType getRenderType(AresEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    private static final class PhaseModel extends DefaultedEntityGeoModel<AresEntity> {

        private static final ResourceLocation ANIMATIONS =
                MarsModule.id("animations/entity/ares.animation.json");

        PhaseModel() {
            super(MarsModule.id("ares"), true);
        }

        @Override
        public ResourceLocation getTextureResource(AresEntity animatable) {
            return textureFor(animatable.getPhase());
        }

        @Override
        public software.bernie.geckolib.animation.Animation getAnimation(AresEntity animatable, String name) {
            return com.suwako.northstarplanetaddon.client.GeckoSelfLoad.resolve(ANIMATIONS, name);
        }
    }

    /**
     * 骨骼实时世界坐标追踪层：不绘制顶点，只把关键骨骼的当前帧坐标交给 {@link AresClientFx}。
     */
    private static final class BoneTrackerLayer extends GeoRenderLayer<AresEntity> {

        private static final Set<String> TRACKED = Set.of(
                "core", "vent", "arm_r_lower", "arm_l_lower",
                "leg_l_lower", "leg_r_lower", "wing_l_tip", "wing_r_tip"
        );

        BoneTrackerLayer(GeoRenderer<AresEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AresEntity animatable, GeoBone bone, RenderType renderType,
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
            Vector4f origin = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(poseStack.last().pose());
            AresClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + origin.x(), cam.y + origin.y(), cam.z + origin.z()));
        }
    }

    /**
     * 星核与核环动态自发光层：按实时核心温度调制亮度与色调（脆化冰蓝/暗红 → 常态熔橙 → 过载白热）。
     */
    private static final class CoreGlowLayer extends GeoRenderLayer<AresEntity> {

        CoreGlowLayer(GeoRenderer<AresEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AresEntity animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                                  int packedLight, int packedOverlay) {
            String name = bone.getName();
            boolean isCore = "core".equals(name);
            boolean isRing = "core_ring".equals(name);
            if (!isCore && !isRing) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            int temp = animatable.getSyncedTemperature();
            int phase = animatable.getPhase();
            boolean vulnerable = animatable.isVulnerable();

            int r, g, b, alpha;
            if (vulnerable || temp < AresEntity.BRITTLE_TEMPERATURE) {
                // 脆化/过冷：间歇闪烁的冷青微光（系统失压短路感）
                float flicker = 0.25F + 0.35F * Math.max(0.0F, Mth.sin(time * 0.9F) * Mth.cos(time * 2.1F));
                r = 0x55;
                g = 0xD8;
                b = 0xFF;
                alpha = Math.round((isCore ? 140 : 95) * flicker);
            } else if (phase >= 3 || temp > AresEntity.OVERHEAT_TEMPERATURE) {
                // 过载/狂暴：高频脉动的白热等离子强光
                float speed = (phase >= 3 && animatable.getCountdown() > 0 && animatable.getCountdown() <= 10)
                        ? 0.85F : 0.35F;
                float pulse = 0.72F + 0.28F * Mth.sin(time * speed);
                r = 0xFF;
                g = isCore ? 0xF2 : 0xAA;
                b = isCore ? 0xC8 : 0x45;
                alpha = Math.round((isCore ? 235 : 175) * pulse);
            } else {
                // 常态：稳态呼吸的熔金橙光
                float pulse = 0.65F + 0.35F * Mth.sin(time * 0.14F);
                r = 0xFF;
                g = 0x86;
                b = 0x24;
                alpha = Math.round((isCore ? 175 : 115) * pulse);
            }

            if (alpha <= 6) {
                return;
            }
            int argb = (Mth.clamp(alpha, 0, 255) << 24) | (r << 16) | (g << 8) | b;
            ResourceLocation tex = textureFor(phase);
            VertexConsumer glowBuf = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(tex));
            this.renderer.renderCubesOfBone(poseStack, bone, glowBuf,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }
    }

    /**
     * 科技风动态六边形能量护盾渲染层：
     * <ol>
     *   <li>底层全亮半透明六边形护盾壳（呼吸脉冲 + 受击/冷却青白电弧闪光）；</li>
     *   <li>外层 {@link RenderType#energySwirl} 滚动能量扫描波纹，营造约束等离子力场质感。</li>
     * </ol>
     */
    private static final class ShieldLayer extends GeoRenderLayer<AresEntity> {

        private static final String SHIELD_BONE = "shield";
        private static final RenderType SHIELD_BASE_TYPE = RenderType.entityTranslucentEmissive(SHIELD_TEXTURE);

        ShieldLayer(GeoRenderer<AresEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, AresEntity animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                                  int packedLight, int packedOverlay) {
            if (!animatable.hasShield() || !SHIELD_BONE.equals(bone.getName())) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            float flash = animatable.getShieldFlashRatio(partialTick);
            float breath = 0.56F + 0.16F * Mth.sin(time * 0.18F);

            // 1. 底层六边形全亮半透明护盾：常态金橙，受击/冷却瞬间闪青白
            int r = Math.round(Mth.lerp(flash, 255.0F, 150.0F));
            int g = Math.round(Mth.lerp(flash, 178.0F, 245.0F));
            int b = Math.round(Mth.lerp(flash, 72.0F, 255.0F));
            int a = Mth.clamp(Math.round((breath + flash * 0.34F) * 255.0F), 0, 255);
            int baseColor = (a << 24) | (r << 16) | (g << 8) | b;

            VertexConsumer baseBuf = bufferSource.getBuffer(SHIELD_BASE_TYPE);
            this.renderer.renderCubesOfBone(poseStack, bone, baseBuf,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, baseColor);

            // 2. 外层滚动扫描能量波纹（无缝六边形 UV 对角滚动）
            float uOff = (time * 0.012F) % 1.0F;
            float vOff = (time * 0.022F) % 1.0F;
            RenderType swirlType = RenderType.energySwirl(SHIELD_TEXTURE, uOff, vOff);
            int sr = Math.round(Mth.lerp(flash, 255.0F, 120.0F));
            int sg = Math.round(Mth.lerp(flash, 210.0F, 250.0F));
            int sb = Math.round(Mth.lerp(flash, 110.0F, 255.0F));
            int sa = Mth.clamp(Math.round((0.36F + flash * 0.48F) * 255.0F), 0, 255);
            int swirlColor = (sa << 24) | (sr << 16) | (sg << 8) | sb;

            poseStack.pushPose();
            poseStack.scale(1.016F, 1.016F, 1.016F);
            VertexConsumer swirlBuf = bufferSource.getBuffer(swirlType);
            this.renderer.renderCubesOfBone(poseStack, bone, swirlBuf,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, swirlColor);
            poseStack.popPose();
        }
    }
}
