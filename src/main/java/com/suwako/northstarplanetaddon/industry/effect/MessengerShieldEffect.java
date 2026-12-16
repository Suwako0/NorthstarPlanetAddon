package com.suwako.northstarplanetaddon.industry.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 信使护罩：信使魂灵的防护罩状态标记。
 *
 * <p>这个效果本身不改属性：护罩的「免疫一切伤害」由
 * {@link com.suwako.northstarplanetaddon.industry.soul.MessengerSoulEffect} 在服务端
 * {@code LivingIncomingDamageEvent} 里统一拦截；效果的存在同时驱动客户端渲染
 * {@code MessengerShieldEntity} 的 Blockbench 防护罩模型与 HUD 状态图标。</p>
 */
public class MessengerShieldEffect extends MobEffect {

    /** 护罩状态颜色（HUD 图标与粒子主色）。 */
    public static final int COLOR = 0x62E8FF;

    public MessengerShieldEffect() {
        super(MobEffectCategory.BENEFICIAL, COLOR);
    }
}
