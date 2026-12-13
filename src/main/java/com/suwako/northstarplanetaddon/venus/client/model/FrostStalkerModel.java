package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.entity.FrostStalkerEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 霜甲潜行者的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/frost_stalker.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/frost_stalker.geo.json} —— 35 根骨骼 / 135 个方块 / 256×256 逐面 UV：
 *       宽头胸甲（帽檐）+ 四层叠甲 + 尾板 + 口器双颚 + 八条三段式腿；</li>
 *   <li>{@code animations/entity/frost_stalker.animation.json} —— {@code idle}（3.5 s 呼吸 + 叠甲微张）、
 *       {@code walk}（1 s 四足交替步态，八条腿分两组摆动）、{@code attack}（1.2 s 立起前扑咬击）、
 *       {@code hurt}（0.55 s 甲片回弹）、{@code death}（1.7 s 塌地、甲片松开、双颚垂落）；</li>
 *   <li>{@code textures/entity/frost_stalker.png} + {@code frost_stalker_glowmask.png}（甲缝与双眼冷光）。</li>
 * </ul>
 *
 * <p>模型 13.5 模型单位高（0.84 格），判定箱 0.95 高、1.75 宽，渲染器不额外缩放。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class FrostStalkerModel extends GeoModel<FrostStalkerEntity> {

    @Override
    public ResourceLocation getModelResource(FrostStalkerEntity animatable) {
        return FrostStalkerEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(FrostStalkerEntity animatable) {
        return FrostStalkerEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(FrostStalkerEntity animatable) {
        return FrostStalkerEntity.animationResource();
    }

    @Override
    public Animation getAnimation(FrostStalkerEntity animatable, String name) {
        return GeckoSelfLoad.resolve(FrostStalkerEntity.animationResource(), name);
    }
}
