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
 *   <li>{@code janus.png} —— 昼面：暖白金分块装甲 + 铜金饰边与铆钉 + 熔金日轮核心（橙 / 亮黄），
 *       灰蓝机械核心与深色枪杆作暗部</li>
 *   <li>{@code janus_night.png} —— 夜面：同一套分块换成冷调 —— 霜蓝装甲、深海军蓝核心、
 *       冰银饰边、冰青（#8FE3FF）光缝与月青日轮，轮廓与昼夜一致只换配色</li>
 *   <li>{@code janus_exposed.png} —— 破防：灰烬石壳 + 烧蚀铜金 + 白热缝隙（两种形态共用）</li>
 * </ul>
 *
 * <p>三张图共用一套 UV，换图不会破坏任何映射。切换依据是实体同步位：
 * {@link JanusEntity#isDayFormSynced()} 与 {@link JanusEntity#isExposedSynced()}。</p>
 *
 * <p>模型：{@code geo/entity/janus.geo.json} —— 机械日轮神像（白金装甲 + 金饰 + 熔金核心 + 头顶光环 +
 * 右手长枪 + 左手金链 + 浮空石座），37 根骨骼 / 278 个方块，按 2 倍尺度建（约 131 单位高），
 * 渲染时 ×0.5 缩回设计案的 4.1 格。昼夜只换贴图，几何只有一套。</p>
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
