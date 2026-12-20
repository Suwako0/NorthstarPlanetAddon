package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.client.model.OrbitalPiercerModel;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/**
 * 轨道穿甲巨桩实体 GeckoLib 渲染器（含 {@link AutoGlowingGeoLayer} 独立发光层）。
 *
 * <ul>
 *   <li>{@code STATE_LOCKING}：由 {@code VfxNetwork.targetBeacon} 渲染地面雷达与定位光束，不绘制实体本体；</li>
 *   <li>{@code STATE_DROPPING}：从 {@code y + 72} 匀加速砸落，尾翼收拢、陀螺环高速反旋；</li>
 *   <li>{@code STATE_ANCHORED}：撞击展翼锁定为 <b>视觉 9 格高</b>（底座展开约 3.85 格）的天基巨桩，
 *       落地后 3 秒内整柱由白热 → 熔橙 → 暗红散热渐变（{@link #getRenderColor}）。</li>
 * </ul>
 */
public class OrbitalPiercerRenderer extends GeoEntityRenderer<OrbitalPiercerEntity> {

    /** geo 模型按三视图真实比例建模：高 144 单位 = 9 格、底座展开 61.6 单位 ≈ 3.85 格，无需额外缩放。 */
    public static final float MODEL_SCALE_HEIGHT = 1.0F;
    public static final float MODEL_SCALE_WIDTH = 1.0F;

    public OrbitalPiercerRenderer(EntityRendererProvider.Context context) {
        super(context, new OrbitalPiercerModel());
        this.shadowRadius = 1.1F;
        this.withScale(MODEL_SCALE_WIDTH, MODEL_SCALE_HEIGHT);
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean shouldRender(OrbitalPiercerEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        // 坠落态柱体处于高空 y + 72，跳过视锥小包围盒裁剪以确保全程可见。
        if (entity.getPiercerState() == OrbitalPiercerEntity.STATE_DROPPING) {
            return true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    protected void applyRotations(OrbitalPiercerEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick, float scale) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick, scale);
        // 斜插电影感：生成时随机的 4°~6° 倾角。
        float tilt = animatable.getTiltPitch();
        if (tilt != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(tilt));
        }
    }

    @Override
    public Color getRenderColor(OrbitalPiercerEntity animatable, float partialTick, int packedLight) {
        if (animatable.getPiercerState() != OrbitalPiercerEntity.STATE_ANCHORED) {
            return Color.WHITE;
        }
        int anchoredTicks = animatable.getAnchoredTicks();
        if (anchoredTicks >= OrbitalPiercerEntity.HEAT_COOLING_TICKS) {
            return Color.WHITE;
        }
        float t = anchoredTicks / (float) OrbitalPiercerEntity.HEAT_COOLING_TICKS;
        int argb;
        if (t < 0.5F) {
            // 宇宙合金落地余辉：星白 → 星云紫
            argb = lerpRgb(0xFFFFFFFF, 0xFFD69BFF, t / 0.5F);
        } else {
            // 星云紫 → 宇宙合金本色
            argb = lerpRgb(0xFFD69BFF, 0xFFFFFFFF, (t - 0.5F) / 0.5F);
        }
        return Color.ofOpaque(argb);
    }

    private static int lerpRgb(int from, int to, float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        int a = 0xFF;
        int fr = (from >> 16) & 0xFF;
        int fg = (from >> 8) & 0xFF;
        int fb = from & 0xFF;
        int tr = (to >> 16) & 0xFF;
        int tg = (to >> 8) & 0xFF;
        int tb = to & 0xFF;
        int r = Math.round(fr + (tr - fr) * clamped);
        int g = Math.round(fg + (tg - fg) * clamped);
        int b = Math.round(fb + (tb - fb) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    public void render(OrbitalPiercerEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        int state = entity.getPiercerState();
        if (state == OrbitalPiercerEntity.STATE_LOCKING) {
            return;
        }

        poseStack.pushPose();
        if (state == OrbitalPiercerEntity.STATE_DROPPING) {
            float progress = Mth.clamp(
                    (entity.getClientDropTicks() + partialTick) / (float) OrbitalPiercerEntity.DROPPING_DURATION_TICKS,
                    0.0F, 1.0F);
            float yOffset = OrbitalPiercerEntity.DROP_START_HEIGHT * (1.0F - progress * progress);
            poseStack.translate(0.0D, yOffset, 0.0D);
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(OrbitalPiercerEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
