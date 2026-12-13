package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.mars.entity.IceGrubEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 冰壳尺蠖渲染器。
 *
 * <p>模型按 1 单位 = 1/16 格制作（体长 18.1 px ≈ 1.13 格、宽 12 px = 0.75 格、高 8 px = 0.5 格），
 * 不额外缩放；阴影半径 0.45 格贴合它贴地低伏的体型。</p>
 *
 * <p>{@link AutoGlowingGeoLayer} 只点亮 {@code ice_grub_glowmask.png} 里不透明的像素 ——
 * 也就是壳缝之间那五节蓝核。壳本身保持乳白哑光：白天是一坨雪，夜里是一串冷光。</p>
 */
public class IceGrubRenderer extends GeoEntityRenderer<IceGrubEntity> {

    public IceGrubRenderer(EntityRendererProvider.Context context) {
        super(context, new IceGrubModel());
        this.shadowRadius = 0.45F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
