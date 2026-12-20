package com.suwako.northstarplanetaddon.industry.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 云鲸御风：云鲸魂灵的飞行状态效果。
 *
 * <p>只在玩家穿着云鲸魂灵且处于创造飞行模式时存在（无限时长、随飞行开关增删）。
 * 无属性效果，作用是把「正在飞行」同步给其他客户端（玩家自己的能力值不会广播给别人）
 * 以驱动云鲸环绕特效，同时在 HUD/背包里作为飞行状态提示，图标见
 * {@code textures/mob_effect/cloud_whale_flight.png}。</p>
 */
public class CloudWhaleFlightEffect extends MobEffect {

    public CloudWhaleFlightEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x7ED4FF);
    }
}
