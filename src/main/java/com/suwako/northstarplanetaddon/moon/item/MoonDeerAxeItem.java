package com.suwako.northstarplanetaddon.moon.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.level.Level;

/**
 * 梦眠月斧 / Dreamsleep Moon Axe — the axe forged from a defeated Moon Deer's antler.
 * <p>
 * Beyond being an axe that out-cuts netherite, it carries the deer's moonlight: holding it keeps a
 * refreshed Resistance I on the wielder. The client renders its subtle hand-held glow separately.
 * <p>
 * The buff is applied server side from {@link #inventoryTick} and only while the axe is actually in a
 * hand, so putting it away lets the effect lapse on its own a moment later rather than leaving a
 * permanent buff behind.
 */
public class MoonDeerAxeItem extends AxeItem {

    /** 抗性 I 的持续时间；足够长，刷新之间不会出现"闪断"。 */
    private static final int RESISTANCE_TICKS = 60;

    /** 常规刷新节拍：每 10 tick 才补一次，而不是每个 tick 发一个效果包。 */
    private static final int REFRESH_INTERVAL = 10;

    /** 剩余时间低于这个值就无视节拍立刻续上，防止节拍与到期错开导致 buff 掉档。 */
    private static final int LOW_WATER_TICKS = 25;

    public MoonDeerAxeItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    /** 被动写进 tooltip：抗性 I 是「持握即生效」，不写玩家不会知道它不只是把斧头。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable(
                        "tooltip.northstar_planet_addon.moon_deer_axe")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!(entity instanceof Player player) || !isHeld(player, stack)) {
            return;
        }
        if (level.isClientSide() || !shouldRenew(player)) {
            return;
        }
        player.addEffect(new MobEffectInstance(
                MobEffects.DAMAGE_RESISTANCE, RESISTANCE_TICKS, 0, false, false, true));
    }

    /**
     * 只在「快到期」或「每 10 tick 的节拍点」补效果。
     * <p>
     * 旧实现每 tick 都 {@code addEffect}，等于每秒给玩家推 20 个效果同步包——服务器线程与网络带宽
     * 都白白消耗在一件常驻道具上。抗性 I 只要不断档就够，没必要每 tick 重发。
     * </p>
     */
    private static boolean shouldRenew(Player player) {
        MobEffectInstance active = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (active == null || active.getDuration() <= LOW_WATER_TICKS) {
            return true;
        }
        return player.tickCount % REFRESH_INTERVAL == 0;
    }

    private static boolean isHeld(Player player, ItemStack stack) {
        return player.getMainHandItem() == stack || player.getOffhandItem() == stack;
    }

    /**
     * Moonlight flashes when the axe actually bites, so a kill reads as a crescent-cut rather than a
     * plain hit. Runs server side and fans the motes out around the swing.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target,
                             net.minecraft.world.entity.LivingEntity attacker) {
        if (attacker.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.END_ROD,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                    14, 0.35D, 0.35D, 0.35D, 0.05D);
        }
        return super.hurtEnemy(stack, target, attacker);
    }
}
