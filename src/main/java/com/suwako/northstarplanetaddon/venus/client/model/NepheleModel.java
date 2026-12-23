package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/** 云鲸六节脊柱、分段翼鳍与四片可剥落背甲，按原生比例渲染。 */
public class NepheleModel extends GeoModel<NepheleEntity> {

    private static final ResourceLocation MODEL = VenusModule.id("geo/entity/nephele.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/nephele.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/nephele.animation.json");


    @Override
    public ResourceLocation getModelResource(NepheleEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(NepheleEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(NepheleEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(NepheleEntity animatable, String name) {
        // 直接读缓存表 + 自读兜底：不调用会打印调用栈的 super 实现
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }

}
