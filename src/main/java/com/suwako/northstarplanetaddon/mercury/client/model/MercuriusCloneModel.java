package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusCloneEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 墨丘利分身 / 残影的模型 —— 与真身共用同一份 geo、贴图与动画。
 *
 * <p>这是设计意图的一部分：分身在战场上必须和真身长得一模一样，玩家只能靠「谁在放技能」来分辨。
 * 单独一个类只是为了泛型对上 {@link MercuriusCloneEntity}（GeckoLib 的 {@code GeoModel<T>} 是按实体类型绑定的）。</p>
 */
public class MercuriusCloneModel extends GeoModel<MercuriusCloneEntity> {

    private static final ResourceLocation MODEL = NorthstarPlanetAddon.id("geo/entity/mercurius.geo.json");
    private static final ResourceLocation TEXTURE = NorthstarPlanetAddon.id("textures/entity/mercurius.png");
    private static final ResourceLocation ANIMATIONS = NorthstarPlanetAddon.id("animations/entity/mercurius.animation.json");

    @Override
    public ResourceLocation getModelResource(MercuriusCloneEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MercuriusCloneEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MercuriusCloneEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(MercuriusCloneEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
