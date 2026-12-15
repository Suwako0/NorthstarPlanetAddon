package com.suwako.northstarplanetaddon.industry.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 轨道穿甲柱的 GeckoLib 模型（由 Blockbench 工程导出，含 {@link GeckoSelfLoad} 自读兜底）。
 */
public class OrbitalPiercerModel extends GeoModel<OrbitalPiercerEntity> {

    @Override
    public ResourceLocation getModelResource(OrbitalPiercerEntity animatable) {
        return OrbitalPiercerEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(OrbitalPiercerEntity animatable) {
        return OrbitalPiercerEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(OrbitalPiercerEntity animatable) {
        return OrbitalPiercerEntity.animationResource();
    }

    @Override
    public Animation getAnimation(OrbitalPiercerEntity animatable, String name) {
        return GeckoSelfLoad.resolve(OrbitalPiercerEntity.animationResource(), name);
    }
}
