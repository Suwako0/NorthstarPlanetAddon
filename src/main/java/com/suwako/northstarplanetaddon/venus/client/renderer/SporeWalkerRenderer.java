package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.SporeWalkerModel;
import com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 孢子行者渲染器。
 *
 * <p>模型 31 单位高（1.94 格），判定箱 0.9×1.95 —— 比例 1:1，不需要 {@code withScale}。
 * 伞盖 1 格宽、苔藓垂条很薄，用 cutout 渲染（不做半透明混合，避免垂条互相透色）。</p>
 */
public class SporeWalkerRenderer extends GeoEntityRenderer<SporeWalkerEntity> {

    public SporeWalkerRenderer(EntityRendererProvider.Context context) {
        super(context, new SporeWalkerModel());
        this.shadowRadius = 0.55F;
    }

    @Override
    public RenderType getRenderType(SporeWalkerEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
