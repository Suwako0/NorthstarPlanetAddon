package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 菌伞蛾的 GeckoLib 模型（idle / fly / perch / hurt）。
 *
 * <p>资源：{@code geo/entity/mushroom_moth.geo.json}、{@code textures/entity/mushroom_moth.png}、
 * {@code animations/entity/mushroom_moth.animation.json}。几何由
 * {@code build/scratch/mushroom_moth/mushroom_moth.bbmodel} 经
 * {@code tools/export-geckolib.mjs} 导出（建模坐标是最终模型的 2 倍，导出时除回 2 倍，
 * 目的是让 box UV 拿到 2 像素/单位的贴图密度）。</p>
 *
 * <h2>为什么不直接用 {@code DefaultedEntityGeoModel}</h2>
 * <p>默认实现走 {@code GeoModel#getAnimation}，它只查 GeckoLib 的静态烘焙缓存，查不到<b>先打印调用栈再抛</b>。
 * 本模组在整合包里实测这张缓存不含自己的条目，于是渲染线程每帧抛一次 —— 一晚 1.3 GB 日志、生物全程无动画。
 * 这里改用 {@link GeckoSelfLoad#resolve}：直接读缓存表，查不到就自读同一份动画文件，
 * 全程不触发那条会打日志的异常路径。</p>
 */
public class MushroomMothModel extends GeoModel<MushroomMothEntity> {

    private static final ResourceLocation MODEL = VenusModule.id("geo/entity/mushroom_moth.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/mushroom_moth.png");
    private static final ResourceLocation ANIMATIONS =
            VenusModule.id("animations/entity/mushroom_moth.animation.json");

    @Override
    public ResourceLocation getModelResource(MushroomMothEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MushroomMothEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MushroomMothEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(MushroomMothEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
