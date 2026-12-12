package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import com.suwako.northstarplanetaddon.mercury.client.MercuriusClientFx;
import com.suwako.northstarplanetaddon.mercury.client.model.MercuriusModel;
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
 * 墨丘利渲染器（GeckoLib + 机械齿轮奇幻风格特效层）。
 *
 * <h2>缩放</h2>
 * <p>模型是按 2 倍尺度建的（gecko 里 1 单位 = 1/16 格，模型高 103.6 单位 ≈ 6.5 格），
 * 但设计案的碰撞箱是 1.6 × 3.2 格。这里在 {@link #preRender} 里统一缩 0.5：
 * 视觉高度 3.24 格，与判定箱对齐，脚底仍在 y=0（缩放以实体原点为轴，模型脚底就是原点）。</p>
 *
 * <h2>机械齿轮奇幻特效层</h2>
 * <ul>
 *   <li>{@link BoneTrackerLayer}：每帧捕获胸口、双蛇杖尖、翼靴羽翼、肩甲与左手的实时世界坐标，
 *       驱动 {@link MercuriusClientFx} 精确发射机械齿轮与拖尾粒子；</li>
 *   <li>{@link ClockworkHaloLayer}：在背部悬浮多枚啮合旋转的 3D 奇幻黄铜/奥术青齿轮光环，
 *       并在冲刺蓄力与高速突进时点亮胸口发条核、双蛇杖矛尖与翼靴光翼；</li>
 *   <li>{@link DashAfterimageLayer}：冲刺期间在历史世界坐标处绘制渐变消散的 3D 青金半透明残影。</li>
 * </ul>
 */
public class MercuriusRenderer extends GeoEntityRenderer<MercuriusEntity> {

    /** gecko 单位 → 格：模型按 2 倍尺度建，这里缩回设计案的 3.2 格高。 */
    static final float MODEL_SCALE = 0.5F;
    private static final float SHADOW_RADIUS = 0.95F;

    /** 残影重绘重入锁，避免残影通道重复触发骨骼采样与齿轮光环层。 */
    private boolean renderingAfterimage;

    public MercuriusRenderer(EntityRendererProvider.Context context) {
        super(context, new MercuriusModel());
        this.shadowRadius = SHADOW_RADIUS;
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new ClockworkHaloLayer(this));
        this.addRenderLayer(new DashAfterimageLayer(this));
    }

    @Override
    public RenderType getRenderType(MercuriusEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void preRender(PoseStack poseStack, MercuriusEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }

    /**
     * 在胸骨（{@code chest}）背部绘制悬浮啮合机械齿轮光环（真身与分身共用，确保常态下外观一致）。
     *
     * @param time        连续时间（tickCount + partialTick）
     * @param spinSpeed   转速倍率（常态 1.0，蓄力/冲刺大幅提速，硬直卡顿）
     * @param energyBoost 能量激发度（0.0 = 常态，1.0 = 冲刺/蓄力过载）
     * @param jammed      是否处于硬直/破防卡齿状态
     */
    static void renderBackClockworkHalo(PoseStack poseStack, MultiBufferSource bufferSource,
                                        float time, float spinSpeed, float energyBoost, boolean jammed) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        // 胸骨枢轴在 [0, 61, 0]，背部书包在 z=+11.4，光环悬停在背后 z=+14.5、上背 y=+17.5（单位/16）
        float bob = Mth.sin(time * 0.08F) * 0.06F;
        poseStack.translate(0.0F, 17.5F / 16.0F + bob, 14.5F / 16.0F);

        float alphaBase = jammed
                ? (0.28F + 0.22F * Math.max(0.0F, Mth.sin(time * 0.95F) * Mth.cos(time * 2.1F)))
                : (0.68F + 0.24F * energyBoost);
        float angleMain = jammed
                ? (Mth.floor(time * 0.35F) * 0.14F + Mth.sin(time * 1.9F) * 0.05F)
                : (time * 0.038F * spinSpeed);

        int brass = MercuriusEntity.COLOR_BRASS_GOLD;
        int cyan = MercuriusEntity.COLOR_AETHER_CYAN;
        int core = MercuriusEntity.COLOR_CORE_WHITE;

        Matrix4f m = poseStack.last().pose();

        // 1. 外圈星盘细环
        float scale = 1.0F + 0.14F * energyBoost;
        TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, 0.0F,
                1.38F * scale, 1.46F * scale, 32, cyan, alphaBase * (0.48F + 0.28F * energyBoost));

        // 2. 主黄铜大齿轮（12 齿 6 辐）
        TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, 0.02F,
                0.88F * scale, 1.14F * scale, 0.22F * scale, 12, 6,
                angleMain, brass, alphaBase * 0.88F);

        // 3. 中心反向啮合奥术青齿轮（8 齿 4 辐）
        TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, -0.02F,
                0.40F * scale, 0.60F * scale, 0.14F * scale, 8, 4,
                -angleMain * 1.5F, cyan, alphaBase * 0.92F);

        // 4. 非对称啮合卫星双小齿轮（右上古铜 + 左下奥术青，营造经典奇幻钟表机芯轮廓）
        TechVfxRenderer.drawGearXY(m, vc, 1.18F * scale, 0.82F * scale, 0.04F,
                0.24F * scale, 0.38F * scale, 0.10F * scale, 7, 3,
                -angleMain * 1.72F + 0.4F, brass, alphaBase * 0.78F);
        TechVfxRenderer.drawGearXY(m, vc, -1.16F * scale, -0.78F * scale, 0.04F,
                0.20F * scale, 0.32F * scale, 0.09F * scale, 6, 3,
                -angleMain * 2.0F + 0.9F, cyan, alphaBase * 0.76F);

        // 5. 激发态中心星芒光核
        if (!jammed && energyBoost > 0.05F) {
            float starR = (0.24F + 0.18F * energyBoost) * (0.85F + 0.15F * Mth.sin(time * 0.55F));
            TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, 0.0F,
                    starR, starR * 0.26F, core, alphaBase * 0.95F);
        }

        poseStack.popPose();
    }

    /**
     * 骨骼实时世界坐标追踪层：捕获关键骨骼世界坐标供 {@link MercuriusClientFx} 精确发射粒子。
     */
    private final class BoneTrackerLayer extends GeoRenderLayer<MercuriusEntity> {

        private static final Set<String> TRACKED = Set.of(
                "chest", "head", "staff", "ankle_wing_left", "ankle_wing_right",
                "pauldron_left", "pauldron_right", "hand_left"
        );

        BoneTrackerLayer(GeoRenderer<MercuriusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, MercuriusEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (MercuriusRenderer.this.renderingAfterimage) {
                return;
            }
            String name = bone.getName();
            if (!TRACKED.contains(name)) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            if ("staff".equals(name)) {
                // 双蛇杖枢轴在 [16.265, 60.711, 0]，杖顶蛇首在 [18.6, 105.0, -1.0]
                Vector4f tip = new Vector4f(2.3F / 16.0F, 44.3F / 16.0F, -1.0F / 16.0F, 1.0F)
                        .mul(poseStack.last().pose());
                MercuriusClientFx.updateBone(animatable, "staff_tip",
                        new Vec3(cam.x + tip.x(), cam.y + tip.y(), cam.z + tip.z()));
                return;
            }
            if ("chest".equals(name)) {
                Vector4f heart = new Vector4f(0.0F, 13.3F / 16.0F, -6.5F / 16.0F, 1.0F)
                        .mul(poseStack.last().pose());
                MercuriusClientFx.updateBone(animatable, "chest",
                        new Vec3(cam.x + heart.x(), cam.y + heart.y(), cam.z + heart.z()));
                return;
            }
            Vector4f origin = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(poseStack.last().pose());
            MercuriusClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + origin.x(), cam.y + origin.y(), cam.z + origin.z()));
        }
    }

    /**
     * 机械齿轮奇幻光效层：
     * <ol>
     *   <li>背部悬浮啮合齿轮光环（随蓄力/冲刺/阶段加速旋转并放大发光）；</li>
     *   <li>胸口三枚机械齿轮的能量共鸣微光；</li>
     *   <li>冲刺与蓄力时点亮双蛇杖矛尖光冠与双翼靴奥术光翼。</li>
     * </ol>
     */
    private final class ClockworkHaloLayer extends GeoRenderLayer<MercuriusEntity> {

        ClockworkHaloLayer(GeoRenderer<MercuriusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, MercuriusEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (MercuriusRenderer.this.renderingAfterimage || !animatable.isAlive()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            boolean dashing = animatable.isDashing();
            int action = animatable.getAction();
            boolean windup = action == MercuriusEntity.ACTION_WINDUP;
            boolean coil = action == MercuriusEntity.ACTION_COIL;
            boolean jammed = animatable.isStunnedSynced() || action == MercuriusEntity.ACTION_STUN
                    || animatable.isExposedSynced();
            int phase = animatable.getPhase();

            if ("chest".equals(name)) {
                float spinSpeed = dashing ? 6.2F : (windup ? 3.8F : (coil ? 3.0F : (phase >= 3 ? 1.65F : 1.0F)));
                float energy = dashing ? 1.0F : (windup ? 0.85F : (coil ? 0.70F : (phase >= 3 ? 0.42F : 0.15F)));
                renderBackClockworkHalo(poseStack, bufferSource, time, spinSpeed, energy, jammed);

                // 胸前发条齿轮核心共鸣（蓄力/冲刺/高阶段亮起）
                if (!jammed && (dashing || windup || phase >= 2)) {
                    VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
                    poseStack.pushPose();
                    poseStack.translate(0.0F, 13.5F / 16.0F, -7.85F / 16.0F);
                    Matrix4f cm = poseStack.last().pose();
                    float glowAlpha = dashing ? 0.88F : (windup ? 0.72F : 0.34F);
                    TechVfxRenderer.drawGearXY(cm, vc, 0.0F, 0.26F, 0.0F,
                            0.14F, 0.22F, 0.055F, 8, 4, time * 0.08F * spinSpeed,
                            MercuriusEntity.COLOR_BRASS_GOLD, glowAlpha);
                    TechVfxRenderer.drawGearXY(cm, vc, 0.0F, -0.02F, 0.0F,
                            0.11F, 0.18F, 0.045F, 8, 4, -time * 0.11F * spinSpeed,
                            MercuriusEntity.COLOR_AETHER_CYAN, glowAlpha * 0.92F);
                    poseStack.popPose();
                }
                return;
            }

            // 双蛇杖矛尖光冠（前摇蓄能 / 高速矛突冲刺 / 环形缠绕）
            if ("staff".equals(name) && (dashing || windup || coil)) {
                VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
                poseStack.pushPose();
                poseStack.translate(2.3F / 16.0F, 44.3F / 16.0F, -1.0F / 16.0F);
                // 冲刺时在杖身垂直平面绘制自旋齿轮破风环 + 白金矛尖星芒
                float pulse = 0.82F + 0.18F * Mth.sin(time * 0.75F);
                Matrix4f sm = poseStack.last().pose();
                float starR = (dashing ? 0.62F : 0.44F) * pulse;
                TechVfxRenderer.drawStar3D(sm, vc, 0.0F, 0.0F, 0.0F,
                        starR, starR * 0.24F, MercuriusEntity.COLOR_CORE_WHITE, 0.95F);
                TechVfxRenderer.drawStar3D(sm, vc, 0.0F, 0.0F, 0.0F,
                        starR * 1.35F, starR * 0.28F, MercuriusEntity.COLOR_AETHER_CYAN, 0.62F);

                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float ringR = dashing ? 0.72F : 0.50F;
                TechVfxRenderer.drawGearXY(poseStack.last().pose(), vc, 0.0F, 0.0F, 0.0F,
                        ringR * 0.66F, ringR, ringR * 0.20F, 8, 0,
                        time * (dashing ? 0.36F : 0.18F),
                        MercuriusEntity.COLOR_BRASS_GOLD, dashing ? 0.90F : 0.72F);
                poseStack.popPose();
                return;
            }

            // 翼靴羽翼奥术加速光羽（蓄力与冲刺时绽放）
            if (("ankle_wing_left".equals(name) || "ankle_wing_right".equals(name)) && (dashing || windup)) {
                VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
                poseStack.pushPose();
                boolean right = "ankle_wing_right".equals(name);
                poseStack.translate(right ? 0.22F : -0.22F, 0.18F, 0.16F);
                float pulse = 0.78F + 0.22F * Mth.sin(time * 0.9F + (right ? 0.0F : Mth.PI));
                float size = (dashing ? 0.56F : 0.36F) * pulse;
                TechVfxRenderer.drawStar3D(poseStack.last().pose(), vc, 0.0F, 0.0F, 0.0F,
                        size, size * 0.22F,
                        right ? MercuriusEntity.COLOR_AETHER_CYAN : MercuriusEntity.COLOR_BRASS_GOLD,
                        dashing ? 0.92F : 0.72F);
                poseStack.popPose();
            }
        }
    }

    /**
     * 冲刺 3D 残影渲染层：在墨丘利高速直线冲刺期间，于历史世界坐标重绘渐隐的青金发光轮廓。
     */
    private final class DashAfterimageLayer extends GeoRenderLayer<MercuriusEntity> {

        DashAfterimageLayer(GeoRenderer<MercuriusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MercuriusEntity animatable, BakedGeoModel bakedModel,
                           @Nullable RenderType renderType, MultiBufferSource bufferSource,
                           @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
            if (MercuriusRenderer.this.renderingAfterimage || !animatable.isAlive()) {
                return;
            }
            Iterable<MercuriusClientFx.AfterimageSnapshot> ghosts = MercuriusClientFx.getAfterimages(animatable);
            if (!ghosts.iterator().hasNext()) {
                return;
            }

            long now = animatable.level().getGameTime();
            double curX = Mth.lerp(partialTick, animatable.xo, animatable.getX());
            double curY = Mth.lerp(partialTick, animatable.yo, animatable.getY());
            double curZ = Mth.lerp(partialTick, animatable.zo, animatable.getZ());
            float bodyYaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot);
            double rad = Math.toRadians(180.0F - bodyYaw);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);

            ResourceLocation texture = this.getTextureResource(animatable);
            RenderType ghostType = RenderType.entityTranslucentEmissive(texture);
            VertexConsumer ghostBuf = bufferSource.getBuffer(ghostType);

            MercuriusRenderer.this.renderingAfterimage = true;
            try {
                for (MercuriusClientFx.AfterimageSnapshot snap : ghosts) {
                    float age = (now - snap.createdTick()) + partialTick;
                    float frac = Mth.clamp(age / (float) MercuriusClientFx.AFTERIMAGE_LIFETIME, 0.0F, 1.0F);
                    if (frac >= 0.98F) {
                        continue;
                    }
                    double wx = snap.x() - curX;
                    double wy = snap.y() - curY;
                    double wz = snap.z() - curZ;
                    // 跳过几乎与本体重合的最新一帧残影，避免遮挡本体
                    if (wx * wx + wy * wy + wz * wz < 0.16D) {
                        continue;
                    }
                    // 世界位移逆旋转到实体当前局部坐标系，并抵消 MODEL_SCALE
                    double lx = (wx * cos - wz * sin) / MODEL_SCALE;
                    double ly = wy / MODEL_SCALE;
                    double lz = (wx * sin + wz * cos) / MODEL_SCALE;

                    // 由近及远：水银奥术青 -> 鎏金黄铜，平滑淡出
                    float alpha = (1.0F - frac) * (1.0F - frac) * 0.46F;
                    int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
                    if (a <= 6) {
                        continue;
                    }
                    int r = Math.round(Mth.lerp(frac, 0x5C, 0xFF));
                    int g = Math.round(Mth.lerp(frac, 0xF2, 0xD2));
                    int b = Math.round(Mth.lerp(frac, 0xFF, 0x5A));
                    int argb = (a << 24) | (r << 16) | (g << 8) | b;

                    poseStack.pushPose();
                    poseStack.translate(lx, ly, lz);
                    float yawDelta = Mth.wrapDegrees(bodyYaw - snap.bodyYaw());
                    if (Math.abs(yawDelta) > 0.5F) {
                        poseStack.mulPose(Axis.YP.rotationDegrees(yawDelta));
                    }
                    this.getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable,
                            ghostType, ghostBuf, partialTick, LightTexture.FULL_BRIGHT,
                            OverlayTexture.NO_OVERLAY, argb);
                    poseStack.popPose();
                }
            } finally {
                MercuriusRenderer.this.renderingAfterimage = false;
            }
        }
    }
}
