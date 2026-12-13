package com.suwako.northstarplanetaddon.venus.client.model;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 孢子行者的 GeckoLib 模型。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/spore_walker.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/spore_walker.geo.json} —— 20 根骨骼 / 133 个方块 / 256×256 逐面 UV；
 *       三层蘑菇伞盖（含伞檐卷边与伞褶）+ 苔藓披肩 + 背生小菌 + 苍白木肢四指爪；</li>
 *   <li>{@code animations/entity/spore_walker.animation.json} —— {@code idle}（4 s 呼吸 + 伞盖微摆）、
 *       {@code walk}（1 s，腿摆 ±40°，伞盖随步伐点动）、{@code attack}（0.9 s，前摇后挥爪）、
 *       {@code hurt}（0.5 s）、{@code death}（1.4 s 后仰倒地，伞盖垂落）；</li>
 *   <li>{@code textures/entity/spore_walker.png}。</li>
 * </ul>
 *
 * <p>模型 31 模型单位高（1.94 格），与判定箱 0.9×1.95 对齐，渲染器不需要额外缩放。</p>
 *
 * <p>覆写 {@link #getAnimation} 的原因同其它 GeckoLib 实体：静态缓存可能扫不到本模组的动画文件，
 * 而父类实现查不到会先打印调用栈再抛异常。这里走 {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class SporeWalkerModel extends GeoModel<SporeWalkerEntity> {

    @Override
    public ResourceLocation getModelResource(SporeWalkerEntity animatable) {
        return SporeWalkerEntity.geoResource();
    }

    @Override
    public ResourceLocation getTextureResource(SporeWalkerEntity animatable) {
        return SporeWalkerEntity.textureResource();
    }

    @Override
    public ResourceLocation getAnimationResource(SporeWalkerEntity animatable) {
        return SporeWalkerEntity.animationResource();
    }

    @Override
    public Animation getAnimation(SporeWalkerEntity animatable, String name) {
        return GeckoSelfLoad.resolve(SporeWalkerEntity.animationResource(), name);
    }
}
