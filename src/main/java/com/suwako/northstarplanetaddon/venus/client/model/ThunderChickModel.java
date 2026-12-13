package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.ThunderChickEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 雷羽雏鸟的 GeckoLib 模型（idle / fly / zap / hurt）。
 *
 * <p>资源：{@code geo/entity/thunder_chick.geo.json}、
 * {@code textures/entity/thunder_chick.png}、
 * {@code animations/entity/thunder_chick.animation.json}。</p>
 *
 * <h2>为什么不直接用 {@code DefaultedEntityGeoModel}</h2>
 * <p>同 {@link MushroomMothModel}：默认实现走 {@code GeoModel#getAnimation}，它只查 GeckoLib 的静态
 * 烘焙缓存，查不到<b>先打印整个调用栈再抛</b>。本模组在整合包里实测这张缓存不含自己的条目，
 * 于是渲染线程每帧抛一次 —— 一晚 1.3 GB 日志、生物全程无动画。
 * 这里改用 {@link GeckoSelfLoad#resolve}：直接读缓存表，查不到就自读同一份动画文件，
 * 全程不触发那条会打日志的异常路径。</p>
 */
public class ThunderChickModel extends GeoModel<ThunderChickEntity> {

    private static final ResourceLocation MODEL = VenusModule.id("geo/entity/thunder_chick.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/thunder_chick.png");
    private static final ResourceLocation ANIMATIONS =
            VenusModule.id("animations/entity/thunder_chick.animation.json");

    @Override
    public ResourceLocation getModelResource(ThunderChickEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(ThunderChickEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(ThunderChickEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(ThunderChickEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
