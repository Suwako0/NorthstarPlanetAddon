package com.suwako.northstarplanetaddon.industry.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/** 轨道照明弹的 GeckoLib 模型（Blockbench 工程导出的 4.5 格高空伞灯）。 */
public class OrbitalFlareModel extends GeoModel<OrbitalFlareEntity> {

    @Override
    public ResourceLocation getModelResource(OrbitalFlareEntity animatable) {
        return OrbitalFlareEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(OrbitalFlareEntity animatable) {
        return OrbitalFlareEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(OrbitalFlareEntity animatable) {
        return OrbitalFlareEntity.animationResource();
    }

    @Override
    public Animation getAnimation(OrbitalFlareEntity animatable, String name) {
        return GeckoSelfLoad.resolve(OrbitalFlareEntity.animationResource(), name);
    }
}
