package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.ThunderChickModel;
import com.suwako.northstarplanetaddon.venus.entity.ThunderChickEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 雷羽雏鸟渲染：GeckoLib 自定义模型（圆胖小鸟 + 尾后三根长雷羽）。
 *
 * <p>模型与资源见 {@link ThunderChickModel}；这里只负责渲染类型与阴影。
 * 翅与雷羽都是 1 像素级薄板，必须关掉背面剔除，否则从下方仰视时会看穿。</p>
 */
public class ThunderChickRenderer extends GeoEntityRenderer<ThunderChickEntity> {

    public ThunderChickRenderer(EntityRendererProvider.Context context) {
        super(context, new ThunderChickModel());
        this.shadowRadius = 0.3F;
    }

    @Override
    public RenderType getRenderType(ThunderChickEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
