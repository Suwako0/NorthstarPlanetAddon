package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.MushroomMothModel;
import com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 菌伞蛾渲染：GeckoLib 自定义模型（22 骨骼 / 104 立方体，伞盖 4 层切角八边形 + 四片带眼斑的翅）。
 *
 * <p>模型与资源见 {@link MushroomMothModel}；这里只负责渲染类型与阴影。
 * 翅是 1 像素级薄板，必须关掉背面剔除，否则从下方仰视时会看穿。</p>
 */
public class MushroomMothRenderer extends GeoEntityRenderer<MushroomMothEntity> {

    public MushroomMothRenderer(EntityRendererProvider.Context context) {
        super(context, new MushroomMothModel());
        this.shadowRadius = 0.28F;
    }

    @Override
    public RenderType getRenderType(MushroomMothEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
