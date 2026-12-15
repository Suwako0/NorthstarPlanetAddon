package com.suwako.northstarplanetaddon.industry.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 轨道支援载荷空投实体的 GeckoLib 模型：按 {@link OrbitalPayloadDropEntity.Kind}
 * 取各自的 geo / 贴图（固定 5 套，资源名与实体 id 同名）。
 */
public class OrbitalPayloadDropModel extends GeoModel<OrbitalPayloadDropEntity> {

    @Override
    public ResourceLocation getModelResource(OrbitalPayloadDropEntity animatable) {
        return animatable.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(OrbitalPayloadDropEntity animatable) {
        return animatable.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(OrbitalPayloadDropEntity animatable) {
        return OrbitalPayloadDropEntity.animationResource();
    }

    @Override
    public Animation getAnimation(OrbitalPayloadDropEntity animatable, String name) {
        return GeckoSelfLoad.resolve(OrbitalPayloadDropEntity.animationResource(), name);
    }
}
