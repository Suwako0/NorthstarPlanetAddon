package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.entity.BrassDeaconEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 黄铜执事的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/brass_deacon.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/brass_deacon.geo.json} —— 23 根骨骼 / 141 个方块 / 256×256 逐面 UV：
 *       root → body（骨盆）→ torso → head / arm_left|right → forearm → hand / crank（后腰上弦曲柄）；
 *       body 下挂五片裙甲骨（前中开衩）；腿走 root → leg → shin → foot 三段式；
 *       右手另挂一根 {@code hammer} 骨，把压力锤做成挂骨几何（GeckoLib 的 GeoModel 没有
 *       {@code translateToHand}，用 ItemInHandLayer 渲染手持物会糊在脚下，所以锤子直接进模型）；</li>
 *   <li>{@code animations/entity/brass_deacon.animation.json} —— idle / walk / guard / slam / vent / hurt / death；</li>
 *   <li>{@code textures/entity/brass_deacon.png}。</li>
 * </ul>
 *
 * <p>模型实测 0.958 × 1.956 × 0.459 格，判定箱 0.9 × 1.96，渲染器不额外缩放。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class BrassDeaconModel extends GeoModel<BrassDeaconEntity> {

    @Override
    public ResourceLocation getModelResource(BrassDeaconEntity animatable) {
        return BrassDeaconEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(BrassDeaconEntity animatable) {
        return BrassDeaconEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(BrassDeaconEntity animatable) {
        return BrassDeaconEntity.animationResource();
    }

    @Override
    public Animation getAnimation(BrassDeaconEntity animatable, String name) {
        return GeckoSelfLoad.resolve(BrassDeaconEntity.animationResource(), name);
    }
}
