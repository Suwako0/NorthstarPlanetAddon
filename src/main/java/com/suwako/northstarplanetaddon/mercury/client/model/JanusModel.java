package com.suwako.northstarplanetaddon.mercury.client.model;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.client.GeckoSelfLoad;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 雅努斯的 GeckoLib 模型。
 *
 * <h2>三张同 UV 的贴图，按状态切换</h2>
 * <ul>
 *   <li>{@code janus.png} —— 昼面：<b>整只模型（含肩甲、手臂、冠、基座）火焰橙</b>，只有背面那张脸是冰蓝的</li>
 *   <li>{@code janus_night.png} —— 夜面：<b>整只模型（含基座、肩甲、冠、手臂）全部冰蓝</b>，
 *       只有背面那张脸保持火焰橙 —— 与昼面的颜色分布正好相反</li>
 *   <li>{@code janus_exposed.png} —— 破防：灰烬金 + 石壳冷裂 + 白热缝隙（两种形态共用）</li>
 * </ul>
 *
 * <p>三张图共用一套 UV，换图不会破坏任何映射。切换依据是实体同步位：
 * {@link JanusEntity#isDayFormSynced()} 与 {@link JanusEntity#isExposedSynced()}。</p>
 *
 * <p>模型：{@code geo/entity/janus.geo.json} —— 13 根骨骼 / 282 个方块，建模按 2 倍尺度（约 129 单位高），
 * 渲染时 ×0.5 缩回设计案的 4.0 格。</p>
 */
public class JanusModel extends GeoModel<JanusEntity> {

    private static final ResourceLocation MODEL = NorthstarPlanetAddon.id("geo/entity/janus.geo.json");
    private static final ResourceLocation TEXTURE_DAY = NorthstarPlanetAddon.id("textures/entity/janus.png");
    private static final ResourceLocation TEXTURE_NIGHT = NorthstarPlanetAddon.id("textures/entity/janus_night.png");
    private static final ResourceLocation TEXTURE_EXPOSED = NorthstarPlanetAddon.id("textures/entity/janus_exposed.png");
    private static final ResourceLocation ANIMATIONS = NorthstarPlanetAddon.id("animations/entity/janus.animation.json");

    @Override
    public ResourceLocation getModelResource(JanusEntity animatable) {
        return MODEL;
    }

    /**
     * 破防优先，其次昼夜：昼 = 全身火焰橙 + 冰蓝背脸；夜 = 全身冰蓝 + 火焰橙背脸。
     */
    @Override
    public ResourceLocation getTextureResource(JanusEntity animatable) {
        if (animatable.isExposedSynced()) {
            return TEXTURE_EXPOSED;
        }
        return animatable.isDayFormSynced() ? TEXTURE_DAY : TEXTURE_NIGHT;
    }

    @Override
    public ResourceLocation getAnimationResource(JanusEntity animatable) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(JanusEntity animatable, String name) {
        return GeckoSelfLoad.resolve(ANIMATIONS, name);
    }
}
