package com.suwako.northstarplanetaddon.industry.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/** 轨道哨戒机枪的 GeckoLib 模型（Blockbench 导出，含 {@link GeckoSelfLoad} 自读兜底）。 */
public class OrbitalSentryGunModel extends GeoModel<OrbitalSentryGunEntity> {

    @Override
    public ResourceLocation getModelResource(OrbitalSentryGunEntity animatable) {
        return OrbitalSentryGunEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(OrbitalSentryGunEntity animatable) {
        return OrbitalSentryGunEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(OrbitalSentryGunEntity animatable) {
        return OrbitalSentryGunEntity.animationResource();
    }

    @Override
    public Animation getAnimation(OrbitalSentryGunEntity animatable, String name) {
        return GeckoSelfLoad.resolve(OrbitalSentryGunEntity.animationResource(), name);
    }
}
