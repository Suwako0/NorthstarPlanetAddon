package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.entity.CloudRayEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 云帆鳐的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/cloud_ray.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/cloud_ray.geo.json} —— 13 根骨骼 / 174 个方块 / 256×512 逐面 UV：
 *       扁平机身 + 分层装甲 + 前置发光舷窗 + 左右三段翼（每段 9 级阶梯收窄）+ 四节长尾；</li>
 *   <li>{@code animations/entity/cloud_ray.animation.json} —— {@code idle}（4 s 悬浮呼吸）、
 *       {@code glide}（2 s 巡游）、{@code startle}（0.8 s 惊飞急扇）、{@code hurt}（0.5 s）、
 *       {@code death}（1.4 s 翻滚坠落）；</li>
 *   <li>{@code textures/entity/cloud_ray.png} + {@code cloud_ray_glowmask.png}
 *       （{@link software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer} 只点亮舷窗与翼尖航行灯）。</li>
 * </ul>
 *
 * <p>模型 74.4 × 9.2 × 63.95 模型单位，渲染器按 0.5 缩放到约 2.33 × 0.29 × 2.0 格，
 * 与 {@code sized(2.0, 0.6)} 的判定箱对齐。覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：
 * 静态缓存可能扫不到本模组的动画文件，这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class CloudRayModel extends GeoModel<CloudRayEntity> {

    private static final ResourceLocation MODEL = VenusModule.id("geo/entity/cloud_ray.geo.json");
    private static final ResourceLocation TEXTURE = VenusModule.id("textures/entity/cloud_ray.png");
    private static final ResourceLocation ANIMATIONS = VenusModule.id("animations/entity/cloud_ray.animation.json");

    @Override
    public ResourceLocation getModelResource(CloudRayEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(CloudRayEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(CloudRayEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(CloudRayEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
