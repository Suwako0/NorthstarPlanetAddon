package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 熔管蠕虫的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/lava_worm.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/lava_worm.geo.json} —— 13 根骨骼 / 92 个方块 / 128×128 逐面 UV：
 *       9 节骨链（seg01…seg09，每节 origin 在节与节的接缝上，整条尾巴跟着前端摆）、
 *       头 + 左右两片小颚；每节三层梯形体节 + 顶盖 + 背管隆起 + 腹甲 + 腹下短刚毛，
 *       节间是内凹的熔芯；</li>
 *   <li>{@code animations/entity/lava_worm.animation.json} —— {@code idle}（3.6 s 呼吸起伏）、
 *       {@code crawl}（0.9 s 左右扭动的行进波）、{@code dig}（0.6 s 拱进土里）、
 *       {@code emerge}（0.7 s 破土扑出）、{@code attack}（0.8 s 后仰→前扑→咬合）、
 *       {@code hurt}（0.45 s 缩身）、{@code death}（1.4 s 摊平、双颚松开、整体沉入）；</li>
 *   <li>{@code textures/entity/lava_worm.png} + {@code lava_worm_glowmask.png}（只有体节缝里的熔芯发光）。</li>
 * </ul>
 *
 * <p>模型高 5.8 模型单位（0.36 格）、长 17.9 单位（1.12 格），判定箱 1.0×0.42，渲染器不额外缩放。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class LavaWormModel extends GeoModel<LavaWormEntity> {

    @Override
    public ResourceLocation getModelResource(LavaWormEntity animatable) {
        return LavaWormEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(LavaWormEntity animatable) {
        return LavaWormEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(LavaWormEntity animatable) {
        return LavaWormEntity.animationResource();
    }

    @Override
    public Animation getAnimation(LavaWormEntity animatable, String name) {
        return GeckoSelfLoad.resolve(LavaWormEntity.animationResource(), name);
    }
}
