package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 墨丘利的 GeckoLib 模型（Blockbench 工程只作制作期暂存，不进仓库）。
 *
 * <p>资源：</p>
 * <ul>
 *   <li>{@code geo/entity/mercurius.geo.json} —— 23 根骨骼 / 175 个方块 / 128 单位高（建模时按 2 倍尺度建，渲染时缩 0.5）</li>
 *   <li>{@code animations/entity/mercurius.animation.json} —— idle / walk / run / windup / dash / stun /
 *       throw_beacon / coil / steal / death</li>
 *   <li>{@code textures/entity/mercurius.png} —— 256×512</li>
 * </ul>
 *
 * <p>覆写 {@link #getAnimation} 的原因与金星三个 Boss 一致：GeckoLib 的动画烤焙缓存可能扫不到本模组文件，
 * 而 {@code super.getAnimation} 在抛异常前会先打整条调用栈（渲染线程每帧一次）。这里改用
 * {@link GeckoSelfLoad#resolve}：先读缓存表，再自读同一份动画文件，全程不触发那条异常路径。</p>
 */
public class MercuriusModel extends GeoModel<MercuriusEntity> {

    private static final ResourceLocation MODEL = NorthstarPlanetAddon.id("geo/entity/mercurius.geo.json");
    private static final ResourceLocation TEXTURE = NorthstarPlanetAddon.id("textures/entity/mercurius.png");
    private static final ResourceLocation ANIMATIONS = NorthstarPlanetAddon.id("animations/entity/mercurius.animation.json");

    @Override
    public ResourceLocation getModelResource(MercuriusEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MercuriusEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MercuriusEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(MercuriusEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
