package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/** 昼夜与破防共用枪盾骨架和 UV，分别使用日金、夜紫与烧蚀材质。 */
public class JanusModel extends GeoModel<JanusEntity> {

    private static final ResourceLocation MODEL = NorthstarPlanetAddon.id("geo/entity/janus.geo.json");
    private static final ResourceLocation TEXTURE_DAY = NorthstarPlanetAddon.id("textures/entity/janus.png");
    private static final ResourceLocation TEXTURE_NIGHT = NorthstarPlanetAddon.id("textures/entity/janus_night.png");
    private static final ResourceLocation TEXTURE_EXPOSED = NorthstarPlanetAddon.id("textures/entity/janus_exposed.png");
    private static final ResourceLocation ANIMATIONS = NorthstarPlanetAddon.id("animations/entity/janus.animation.json");

    @Override
    public ResourceLocation getModelResource(JanusEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(JanusEntity animatable) {
        // Reveal the new material at the outward beat, before showing heat damage.
        if (animatable.getAction() == JanusEntity.ACTION_FORM_SWITCH) {
            boolean old = animatable.level().getGameTime() - animatable.actionStart() < 15;
            return animatable.isDayFormSynced() != old ? TEXTURE_DAY : TEXTURE_NIGHT;
        }
        if (animatable.isExposedSynced() && animatable.getAction() != JanusEntity.ACTION_AWAKEN) {
            return TEXTURE_EXPOSED;
        }
        return animatable.isDayFormSynced() ? TEXTURE_DAY : TEXTURE_NIGHT;
    }

    @Override
    public ResourceLocation getAnimationResource(JanusEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(JanusEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
