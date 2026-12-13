package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.BrassDeaconModel;
import com.suwako.northstarplanetaddon.venus.entity.BrassDeaconEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 黄铜执事渲染器。
 *
 * <p>模型 0.958 × 1.956 格，判定箱 0.9 × 1.96 与它对齐，不需要 {@code withScale}。
 * 阴影半径 0.42 比肩宽略小 —— 这个体型照抄半宽会得到一个浮在地上、边缘比脚还宽的大圆影。</p>
 *
 * <p>不挂 {@code AutoGlowingGeoLayer}：它的观察缝是<b>暗</b>的不是发光的（设计里明确写了没有发光眼），
 * 亮的是胸口那块米白表盘，由贴图本身的明度表现就够了。</p>
 *
 * <p>也不挂 {@code ItemInHandLayer}：主手的压力锤已经做成模型里 {@code hammer} 骨的几何，
 * 跟着手臂一起动；GeckoLib 的 GeoModel 没有 {@code translateToHand}，
 * 用原版手持层渲染会糊在脚底。</p>
 */
public class BrassDeaconRenderer extends GeoEntityRenderer<BrassDeaconEntity> {

    public BrassDeaconRenderer(EntityRendererProvider.Context context) {
        super(context, new BrassDeaconModel());
        this.shadowRadius = 0.42F;
    }

    @Override
    public RenderType getRenderType(BrassDeaconEntity animatable, ResourceLocation texture,
                                    @Nullable net.minecraft.client.renderer.MultiBufferSource bufferSource,
                                    float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
