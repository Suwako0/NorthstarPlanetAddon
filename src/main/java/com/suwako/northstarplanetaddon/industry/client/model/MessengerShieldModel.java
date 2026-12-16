package com.suwako.northstarplanetaddon.industry.client.model;

import com.suwako.northstarplanetaddon.industry.entity.MessengerShieldEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/** 信使护罩的 GeckoLib 模型（Blockbench 工程 {@code messenger_shield.bbmodel} 导出）。 */
public class MessengerShieldModel extends GeoModel<MessengerShieldEntity> {

    @Override
    public ResourceLocation getModelResource(MessengerShieldEntity animatable) {
        return MessengerShieldEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(MessengerShieldEntity animatable) {
        return MessengerShieldEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(MessengerShieldEntity animatable) {
        return MessengerShieldEntity.animationResource();
    }

    @Override
    public Animation getAnimation(MessengerShieldEntity animatable, String name) {
        return MessengerShieldEntity.resolveAnimation(name);
    }
}
