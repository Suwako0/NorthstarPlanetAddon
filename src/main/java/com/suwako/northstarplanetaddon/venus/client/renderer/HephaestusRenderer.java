package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.venus.client.HephaestusClientFx;
import com.suwako.northstarplanetaddon.venus.client.model.HephaestusModel;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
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
 * 赫菲斯托斯巨像渲染器（GeckoLib + 火焰/机械/蒸汽特效层）。
 *
 * <p>模型本身已是原生比例（约 9.9 格高、10.8 格宽），这里不再做三倍缩放 ——
 * 旧版 {@code MobRenderer} 的 {@code MODEL_SCALE = 3.0F} 是给 54 单位高的方盒模型打的补丁。</p>
 *
 * <h2>特效渲染层</h2>
 * <ul>
 *   <li>{@link AutoGlowingGeoLayer}：读取 {@code hephaestus_glowmask.png} 点亮散热口、排气缝、拳缝与炉心；</li>
 *   <li>{@link BoneTrackerLayer}：每帧捕获背炉、胸缝、双肩散热口、双拳与双足的实时世界坐标，
 *       驱动 {@link HephaestusClientFx} 精确发射火焰、黄铜齿轮与工业蒸汽粒子；</li>
 *   <li>{@link FurnaceGlowLayer}：按阶段、炉心过载与开窗状态动态调制炉心、胸甲与熔岩巨拳的全亮自发光脉动；</li>
 *   <li>{@link ForgeMachineryLayer}：在背部炉心、双肩散热口与蓄力巨拳处叠加 3D 啮合旋转机械齿轮与熔火日冕光环。</li>
 * </ul>
 */
public class HephaestusRenderer extends GeoEntityRenderer<HephaestusEntity> {

    /** 巨像的碰撞盒是 6×9，投影半径取肩宽的一半略小，避免影子糊成一片。 */
    private static final float SHADOW_RADIUS = 2.6F;

    /** 护甲板骨骼名，顺序与 {@code HephaestusEntity#PLATE_DEBRIS} 一致。 */
    private static final String[] PLATES = {
            "plate_1", "plate_2", "plate_3", "plate_4", "plate_5", "plate_6"
    };

    public HephaestusRenderer(EntityRendererProvider.Context context) {
        super(context, new HephaestusModel());
        this.shadowRadius = SHADOW_RADIUS;
        // WP-6.3：碎甲隐藏从独立 GeoRenderLayer 挪到 preRender()。
        // 层级层（GeoRenderLayer）只在本体渲染**之后**跑，被隐藏的骨骼在自发光层里
        // 仍会先画一遍；而且图层顺序一改（例如插入新的发光层）就会漏光。
        // preRender 是本体与所有 layer 的共同前置，藏一次全局生效。
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.addRenderLayer(new BoneTrackerLayer(this));
        this.addRenderLayer(new FurnaceGlowLayer(this));
        this.addRenderLayer(new ForgeMachineryLayer(this));
    }

    @Override
    public void preRender(PoseStack poseStack, HephaestusEntity animatable, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                          int colour) {
        int mask = animatable.getPlateMask();
        for (int i = 0; i < PLATES.length; i++) {
            boolean broken = (mask & (1 << i)) != 0;
            String bone = PLATES[i];
            model.getBone(bone).ifPresent(b -> b.setHidden(broken));
        }
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
    }

    @Override
    public RenderType getRenderType(HephaestusEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        // 贴图里有透明像素（UV 空白区），必须 cutout，否则会渲染出黑边方块
        return RenderType.entityCutoutNoCull(texture);
    }

    /**
     * 骨骼实时世界坐标追踪层：捕获背炉、胸口、头部、双肩散热口、双拳与双足的世界坐标交给 {@link HephaestusClientFx}。
     */
    private static final class BoneTrackerLayer extends GeoRenderLayer<HephaestusEntity> {

        private static final Set<String> TRACKED = Set.of(
                "furnace", "chest", "head",
                "shoulder_left", "shoulder_right",
                "fist_left", "fist_right",
                "foot_left", "foot_right"
        );

        BoneTrackerLayer(GeoRenderer<HephaestusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, HephaestusEntity animatable, GeoBone bone,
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
                // 背部炉心开口中心 (0, 128, 28) 相对 furnace 枢轴 (0, 124, 20)
                case "furnace" -> new Vector4f(0.0F, 4.0F / 16.0F, 9.5F / 16.0F, 1.0F);
                // 胸口排气缝前侧相对 chest 枢轴 (0, 106, 0)
                case "chest" -> new Vector4f(0.0F, 12.0F / 16.0F, -26.0F / 16.0F, 1.0F);
                // 头部排气口相对 head 枢轴 (0, 128, 0)
                case "head" -> new Vector4f(0.0F, 20.0F / 16.0F, -4.0F / 16.0F, 1.0F);
                // 双肩散热口正面，随护甲板是否破碎自动贴合散热口深度
                case "shoulder_right" -> new Vector4f(
                        2.0F / 16.0F, 0.0F,
                        ((animatable.getPlateMask() & (1 << 0)) != 0 ? -16.0F : -24.0F) / 16.0F, 1.0F);
                case "shoulder_left" -> new Vector4f(
                        -2.0F / 16.0F, 0.0F,
                        ((animatable.getPlateMask() & (1 << 1)) != 0 ? -16.0F : -24.0F) / 16.0F, 1.0F);
                // 拳心相对 fist_* 枢轴 (±66, 58, 0)
                case "fist_right", "fist_left" -> new Vector4f(0.0F, -18.0F / 16.0F, -4.0F / 16.0F, 1.0F);
                // 足底活塞相对 foot_* 枢轴 (±32, 14, 0)
                case "foot_right", "foot_left" -> new Vector4f(0.0F, -12.0F / 16.0F, -2.0F / 16.0F, 1.0F);
                default -> new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
            };
            offset.mul(poseStack.last().pose());
            HephaestusClientFx.updateBone(animatable, name,
                    new Vec3(cam.x + offset.x(), cam.y + offset.y(), cam.z + offset.z()));
        }
    }

    /**
     * 炉心与熔岩巨拳动态自发光层：
     * 按阶段（P1 熔金 → P2 蒸汽灼热 → P3 白热过载）、出拳蓄力与开窗泄压状态动态呼吸脉动。
     */
    private static final class FurnaceGlowLayer extends GeoRenderLayer<HephaestusEntity> {

        private static final Set<String> GLOW_BONES = Set.of(
                "furnace", "chest", "fist_right", "fist_left", "head"
        );

        FurnaceGlowLayer(GeoRenderer<HephaestusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, HephaestusEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive() || animatable.isDormant()) {
                return;
            }
            String name = bone.getName();
            if (!GLOW_BONES.contains(name)) {
                return;
            }

            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            int action = animatable.getAction();
            boolean p3Hot = phase >= 3 || animatable.isP3OverloadBurst();
            boolean vulnerable = animatable.isWindowOpen() || animatable.isOverloaded();
            boolean fistActive = ("fist_right".equals(name)
                    && (action == HephaestusEntity.ACTION_PUNCH
                    || action == HephaestusEntity.ACTION_SLAG
                    || action == HephaestusEntity.ACTION_MAGMA_VOLLEY
                    || action == HephaestusEntity.ACTION_GEAR_BARRAGE))
                    || ("fist_left".equals(name)
                    && (action == HephaestusEntity.ACTION_BACKHAND
                    || action == HephaestusEntity.ACTION_SLAG
                    || action == HephaestusEntity.ACTION_MAGMA_VOLLEY
                    || action == HephaestusEntity.ACTION_GEAR_BARRAGE));
            boolean chestCannonHot = "chest".equals(name) && action == HephaestusEntity.ACTION_STEAM_CANNON;

            int r, g, b, alpha;
            if (vulnerable) {
                // 开窗 / 弱点过载：高压回冲导致的青白闪烁与失压抖动
                float flicker = 0.30F + 0.55F * Math.max(0.0F, Mth.sin(time * 0.85F) * Mth.cos(time * 1.9F));
                r = 0x9E;
                g = 0xEE;
                b = 0xFF;
                int baseAlpha = "furnace".equals(name) ? 175 : 105;
                alpha = Math.round(baseAlpha * flicker);
            } else if (fistActive || chestCannonHot) {
                // 出拳 / 熔渣 / 远程炮束蓄力：活跃巨拳或胸口主炮白热发红脉冲
                float pulse = 0.68F + 0.32F * Mth.sin(time * 0.55F);
                r = 0xFF;
                g = chestCannonHot ? 0xE6 : 0xA8;
                b = chestCannonHot ? 0x9C : 0x36;
                alpha = Math.round((chestCannonHot ? 210 : 165) * pulse);
            } else if (p3Hot || action == HephaestusEntity.ACTION_BURST) {
                // P3 炉心过载：高频炽热脉动，背炉与胸口强烈发亮
                float speed = action == HephaestusEntity.ACTION_BURST ? 0.62F : 0.30F;
                float pulse = 0.66F + 0.34F * Mth.sin(time * speed);
                r = 0xFF;
                g = "furnace".equals(name) ? 0xD2 : 0x7E;
                b = "furnace".equals(name) ? 0x74 : 0x26;
                int baseAlpha = "furnace".equals(name) ? 185 : ("chest".equals(name) ? 115 : 80);
                alpha = Math.round(baseAlpha * pulse);
            } else if (phase == 2 || action == HephaestusEntity.ACTION_STEAM) {
                // P2 蒸汽沸腾：明亮熔金呼吸光
                float pulse = 0.60F + 0.40F * Mth.sin(time * 0.20F);
                r = 0xFF;
                g = 0x9C;
                b = 0x38;
                int baseAlpha = "furnace".equals(name) ? 120 : 68;
                alpha = Math.round(baseAlpha * pulse);
            } else {
                // P1 常态锻火微光（仅重点点亮背炉与胸口，避免整机过曝）
                if (!"furnace".equals(name) && !"chest".equals(name)) {
                    return;
                }
                float pulse = 0.55F + 0.45F * Mth.sin(time * 0.12F);
                r = 0xFF;
                g = 0x78;
                b = 0x20;
                alpha = Math.round(("furnace".equals(name) ? 88 : 52) * pulse);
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
     * 3D 锻造机械与烈焰光环层：
     * <ol>
     *   <li>背部炉心（{@code furnace}）：啮合旋转的 3D 黄铜/熔岩机械齿轮组；P3 开盖或过载蓄力时绽放炽烈日冕火轮；</li>
     *   <li>双肩散热口（{@code shoulder_*}）：正面旋转涡轮小齿轮（蒸汽喷发时高速旋转，提示常驻弱点位置）；</li>
     *   <li>蓄力巨拳（{@code fist_*}）：熔岩拳 / 横扫 / 熔渣施放时在拳周环绕炽焰机械光环。</li>
     * </ol>
     */
    private static final class ForgeMachineryLayer extends GeoRenderLayer<HephaestusEntity> {

        ForgeMachineryLayer(GeoRenderer<HephaestusEntity> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, HephaestusEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
            if (!animatable.isAlive() || animatable.isDormant()) {
                return;
            }
            String name = bone.getName();
            float time = animatable.tickCount + partialTick;
            int phase = animatable.getPhase();
            int action = animatable.getAction();
            boolean windingUp = animatable.isWindingUp();
            boolean p3Hot = phase >= 3 || animatable.isP3OverloadBurst();
            boolean vulnerable = animatable.isWindowOpen() || animatable.isOverloaded();

            if ("furnace".equals(name)) {
                renderFurnaceGears(poseStack, bufferSource, time, phase, action, p3Hot, vulnerable);
                return;
            }
            if ("chest".equals(name) && (action == HephaestusEntity.ACTION_STEAM_CANNON
                    || action == HephaestusEntity.ACTION_GEAR_BARRAGE)) {
                renderChestCannonAperture(poseStack, bufferSource, time, windingUp,
                        action == HephaestusEntity.ACTION_STEAM_CANNON);
                return;
            }
            if ("shoulder_right".equals(name) || "shoulder_left".equals(name)) {
                boolean right = "shoulder_right".equals(name);
                boolean plateBroken = (animatable.getPlateMask() & (1 << (right ? 0 : 1))) != 0;
                boolean turboSpin = action == HephaestusEntity.ACTION_STEAM
                        || action == HephaestusEntity.ACTION_MAGMA_VOLLEY
                        || action == HephaestusEntity.ACTION_STEAM_CANNON;
                renderShoulderTurbine(poseStack, bufferSource, time, right, plateBroken,
                        turboSpin, vulnerable, p3Hot);
                return;
            }
            if ("fist_right".equals(name)
                    && (action == HephaestusEntity.ACTION_PUNCH
                    || action == HephaestusEntity.ACTION_SLAG
                    || action == HephaestusEntity.ACTION_MAGMA_VOLLEY
                    || action == HephaestusEntity.ACTION_GEAR_BARRAGE)) {
                renderMoltenFistAura(poseStack, bufferSource, time, windingUp, true);
                return;
            }
            if ("fist_left".equals(name)
                    && (action == HephaestusEntity.ACTION_BACKHAND
                    || action == HephaestusEntity.ACTION_SLAG
                    || action == HephaestusEntity.ACTION_MAGMA_VOLLEY
                    || action == HephaestusEntity.ACTION_GEAR_BARRAGE)) {
                renderMoltenFistAura(poseStack, bufferSource, time, windingUp, false);
            }
        }

        private static void renderFurnaceGears(PoseStack poseStack, MultiBufferSource bufferSource,
                                               float time, int phase, int action,
                                               boolean p3Hot, boolean vulnerable) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 位于背部炉心外沿 (0, +6/16, +15.5/16)，避开 furnace_cover 的 Z=+13/16 防止穿插
            poseStack.translate(0.0F, 6.0F / 16.0F, 15.5F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            boolean bursting = action == HephaestusEntity.ACTION_BURST;
            boolean steaming = action == HephaestusEntity.ACTION_STEAM;
            float spinSpeed = vulnerable ? 0.25F
                    : (bursting ? 4.8F : (steaming ? 3.2F : (p3Hot ? 2.2F : (phase == 2 ? 1.5F : 1.0F))));
            float angle = vulnerable
                    ? (Mth.floor(time * 0.32F) * 0.12F + Mth.sin(time * 2.1F) * 0.05F)
                    : (time * 0.032F * spinSpeed);
            float pulse = 0.80F + 0.20F * Mth.sin(time * (p3Hot ? 0.32F : 0.14F));
            float alpha = vulnerable
                    ? (0.38F + 0.30F * Math.abs(Mth.sin(time * 0.7F)))
                    : ((bursting ? 0.94F : (p3Hot ? 0.86F : (phase == 2 ? 0.72F : 0.56F))) * pulse);
            float scale = bursting ? 1.24F : (p3Hot ? 1.12F : 1.0F);

            int primary = vulnerable ? HephaestusEntity.COLOR_PRESSURE_CYAN
                    : (p3Hot ? HephaestusEntity.COLOR_MAGMA_ORANGE : HephaestusEntity.COLOR_BRASS_BRONZE);
            int accent = vulnerable ? HephaestusEntity.COLOR_STEAM_WHITE
                    : (p3Hot ? HephaestusEntity.COLOR_FURNACE_WHITE : HephaestusEntity.COLOR_MOLTEN_GOLD);

            // 1. 主锻炉重型黄铜大齿轮（12 齿 6 辐）
            TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, 0.02F,
                    1.18F * scale, 1.52F * scale, 0.28F * scale, 12, 6, angle, primary, alpha * 0.86F);

            // 2. 内圈逆向啮合熔火核心齿轮（8 齿 4 辐）
            TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, -0.02F,
                    0.56F * scale, 0.82F * scale, 0.18F * scale, 8, 4, -angle * 1.5F, accent, alpha * 0.92F);

            // 3. 左右上方两枚从动小齿轮（贴合炉箱宽肩机械结构）
            TechVfxRenderer.drawGearXY(m, vc, 1.55F * scale, 0.88F * scale, 0.04F,
                    0.30F * scale, 0.48F * scale, 0.12F * scale, 7, 3,
                    -angle * 1.75F + 0.3F, HephaestusEntity.COLOR_BRASS_BRONZE, alpha * 0.76F);
            TechVfxRenderer.drawGearXY(m, vc, -1.55F * scale, 0.88F * scale, 0.04F,
                    0.30F * scale, 0.48F * scale, 0.12F * scale, 7, 3,
                    -angle * 1.75F + 1.2F, HephaestusEntity.COLOR_BRASS_BRONZE, alpha * 0.76F);

            // 4. P3 开盖 / 过载爆发时：背炉背后绽放烈焰日冕火轮与白热星核
            if ((p3Hot || bursting) && !vulnerable) {
                TechVfxRenderer.drawSolarCoronaXY(m, vc, 0.0F, 0.0F, 0.05F,
                        1.56F * scale, 2.25F * scale, 12, -angle * 0.75F,
                        HephaestusEntity.COLOR_FORGE_CRIMSON, HephaestusEntity.COLOR_FURNACE_WHITE, alpha * 0.84F);
                float starR = (bursting ? 0.68F : 0.45F) * pulse;
                TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, 0.0F,
                        starR, starR * 0.26F, HephaestusEntity.COLOR_FURNACE_WHITE, alpha * 0.95F);
            }

            poseStack.popPose();
        }

        private static void renderShoulderTurbine(PoseStack poseStack, MultiBufferSource bufferSource,
                                                  float time, boolean right, boolean plateBroken,
                                                  boolean steaming, boolean vulnerable, boolean p3Hot) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 散热口在肩甲正面 (±44, 132, -25)，甲片打碎后略微回缩到散热口底座
            float xOff = (right ? 2.0F : -2.0F) / 16.0F;
            float zOff = (plateBroken ? -15.5F : -25.8F) / 16.0F;
            poseStack.translate(xOff, 0.0F, zOff);
            Matrix4f m = poseStack.last().pose();

            float spin = time * (steaming ? 0.24F : (p3Hot ? 0.11F : 0.055F)) * (right ? 1.0F : -1.0F);
            float pulse = 0.78F + 0.22F * Mth.sin(time * (steaming ? 0.45F : 0.18F) + (right ? 0.0F : Mth.PI));
            float alpha = (steaming ? 0.90F : (vulnerable ? 0.84F : (p3Hot ? 0.76F : 0.56F))) * pulse;
            int outerCol = vulnerable ? HephaestusEntity.COLOR_PRESSURE_CYAN
                    : (steaming ? HephaestusEntity.COLOR_STEAM_WHITE : HephaestusEntity.COLOR_MOLTEN_GOLD);
            int innerCol = vulnerable ? HephaestusEntity.COLOR_STEAM_WHITE
                    : (p3Hot ? HephaestusEntity.COLOR_FURNACE_WHITE : HephaestusEntity.COLOR_MAGMA_ORANGE);

            // 散热口旋转涡轮齿环（兼具机械质感与常驻弱点视觉引导）
            TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.46F, 0.64F, 0.13F, 8, 4, spin, outerCol, alpha * 0.85F);
            TechVfxRenderer.drawRingXY(m, vc, 0.0F, 0.0F, -0.02F,
                    0.22F, 0.34F, 20, innerCol, alpha * 0.92F);
            poseStack.popPose();
        }

        private static void renderMoltenFistAura(PoseStack poseStack, MultiBufferSource bufferSource,
                                                 float time, boolean windingUp, boolean right) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 巨拳中心相对 fist_* 枢轴 (0, -18/16, -4/16)
            poseStack.translate(0.0F, -18.0F / 16.0F, -4.0F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.80F + 0.20F * Mth.sin(time * 0.60F);
            float alpha = (windingUp ? 0.92F : 0.62F) * pulse;
            float spin = time * (windingUp ? 0.22F : 0.12F) * (right ? 1.0F : -1.0F);

            // 水平环绕巨拳的熔火机械齿轮环 + 拳心白热星芒
            TechVfxRenderer.drawGearXZ(m, vc, 0.0F, 1.38F, 1.72F, 0.28F, 10, 0, spin,
                    HephaestusEntity.COLOR_MAGMA_ORANGE, alpha * 0.88F);
            TechVfxRenderer.drawSolarCoronaXZ(m, vc, -0.15F, 1.24F, 1.88F, 10, -spin * 1.2F,
                    HephaestusEntity.COLOR_MOLTEN_GOLD, HephaestusEntity.COLOR_FURNACE_WHITE, alpha * 0.82F);
            if (windingUp) {
                TechVfxRenderer.drawStar3D(m, vc, 0.0F, -0.25F, 0.0F,
                        0.72F * pulse, 0.20F * pulse, HephaestusEntity.COLOR_FURNACE_WHITE, alpha * 0.95F);
            }
            poseStack.popPose();
        }

        private static void renderChestCannonAperture(PoseStack poseStack, MultiBufferSource bufferSource,
                                                      float time, boolean windingUp, boolean steamCannon) {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
            poseStack.pushPose();
            // 位于胸口排气主炮口前方 (0, +12/16, -28/16)
            poseStack.translate(0.0F, 12.0F / 16.0F, -28.0F / 16.0F);
            Matrix4f m = poseStack.last().pose();

            float pulse = 0.78F + 0.22F * Mth.sin(time * 0.65F);
            float alpha = (windingUp ? 0.94F : 0.72F) * pulse;
            float spin = time * (windingUp ? 0.28F : 0.16F);
            int outerCol = steamCannon ? HephaestusEntity.COLOR_MAGMA_ORANGE : HephaestusEntity.COLOR_BRASS_BRONZE;
            int innerCol = steamCannon ? HephaestusEntity.COLOR_FURNACE_WHITE : HephaestusEntity.COLOR_MOLTEN_GOLD;

            TechVfxRenderer.drawGearXY(m, vc, 0.0F, 0.0F, 0.0F,
                    0.85F, 1.18F, 0.22F, 10, 5, spin, outerCol, alpha * 0.90F);
            TechVfxRenderer.drawSolarCoronaXY(m, vc, 0.0F, 0.0F, -0.04F,
                    0.72F, 1.32F, 10, -spin * 1.35F, outerCol, innerCol, alpha * 0.85F);
            if (windingUp) {
                TechVfxRenderer.drawStar3D(m, vc, 0.0F, 0.0F, -0.06F,
                        0.58F * pulse, 0.18F * pulse, HephaestusEntity.COLOR_FURNACE_WHITE, alpha * 0.96F);
            }
            poseStack.popPose();
        }
    }
}
