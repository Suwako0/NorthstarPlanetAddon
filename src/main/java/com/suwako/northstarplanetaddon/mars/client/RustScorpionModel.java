package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.entity.RustScorpionEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 赤锈巨蝎的 GeckoLib 模型（idle / walk / sting / claw_snap）。
 *
 * <p>资源（Blockbench 工程 {@code build/scratch/models/rust_scorpion.bbmodel} 只作制作期暂存）：</p>
 * <ul>
 *   <li>{@code geo/entity/rust_scorpion.geo.json} —— 40 根骨骼 / 193 个立方体 / 128×256 每面 UV；</li>
 *   <li>{@code animations/entity/rust_scorpion.animation.json} —— 待机 / 六足交替行走 / 尾刺 / 合螯；</li>
 *   <li>{@code textures/entity/rust_scorpion.png} ＋ {@code rust_scorpion_glowmask.png}：
 *       后者只点亮甲缝与眼睛，由 {@code AutoGlowingGeoLayer} 读取。</li>
 * </ul>
 *
 * <p>覆写 {@link #getAnimation} 的原因同本模组其它 GeckoLib 实体：GeckoLib 的静态烘焙缓存可能扫不到
 * 本模组的动画文件，而父类实现查不到会先打调用栈再抛异常（渲染线程每帧一次）。这里走
 * {@link GeckoSelfLoad#resolve} 的自读兜底。</p>
 */
public class RustScorpionModel extends GeoModel<RustScorpionEntity> {

    private static final ResourceLocation MODEL = MarsModule.id("geo/entity/rust_scorpion.geo.json");
    private static final ResourceLocation TEXTURE = MarsModule.id("textures/entity/rust_scorpion.png");
    private static final ResourceLocation ANIMATIONS =
            MarsModule.id("animations/entity/rust_scorpion.animation.json");

    @Override
    public ResourceLocation getModelResource(RustScorpionEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(RustScorpionEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(RustScorpionEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(RustScorpionEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
