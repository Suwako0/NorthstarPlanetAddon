package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.suwako.northstarplanetaddon.venus.client.model.HephaestusModel;
import com.suwako.northstarplanetaddon.venus.entity.boss.HephaestusEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 赫菲斯托斯巨像渲染器（GeckoLib）。
 *
 * <p>模型本身已是原生比例（约 9.9 格高、10.8 格宽），这里不再做三倍缩放 ——
 * 旧版 {@code MobRenderer} 的 {@code MODEL_SCALE = 3.0F} 是给 54 单位高的方盒模型打的补丁。</p>
 *
 * <p>自发光：{@link AutoGlowingGeoLayer} 会自动查找
 * {@code textures/entity/hephaestus_glowmask.png}，用它的 alpha 决定哪些像素全亮 ——
 * 双肩散热口、胸口两条排气缝、拳缝/膝缝/炉心都是全亮区。</p>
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
                                    @Nullable net.minecraft.client.renderer.MultiBufferSource bufferSource,
                                    float partialTick) {
        // 贴图里有透明像素（UV 空白区），必须 cutout，否则会渲染出黑边方块
        return RenderType.entityCutoutNoCull(texture);
    }
}
