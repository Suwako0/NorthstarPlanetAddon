package com.suwako.northstarplanetaddon.mercury.item;

import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 反射镜（水星设计案 2.4 / 5.3）：白天手持对准灼阳鱼王 → 打断「风暴庇护」并破防 8 秒。
 *
 * <p>判定很轻：射线从眼睛打 24 格，只认<b>白天 + 看得见天</b>。它不是一件武器，
 * 而是把「水星最强的光」变成战术资源的那件道具 —— 也提醒玩家：这个 Boss 的解法在场地和道具里，
 * 不在加点里。</p>
 */
public class ReflectionMirrorItem extends Item {

    /** 照射距离。 */
    private static final double RANGE = 24.0D;
    /** 使用冷却：5 秒。 */
    private static final int COOLDOWN_TICKS = 100;

    public ReflectionMirrorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            boolean daytime = level.isDay() && level.canSeeSky(player.blockPosition());
            if (!daytime) {
                player.displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.reflection_mirror.no_light")
                        .withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(stack);
            }
            HitResult hit = player.pick(RANGE, 0.0F, false);
            if (hit instanceof EntityHitResult entityHit
                    && entityHit.getEntity() instanceof BlazingSunfishKingEntity king) {
                king.breakByMirror();
                player.displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.reflection_mirror.hit")
                        .withStyle(ChatFormatting.AQUA), true);
            } else {
                player.displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.reflection_mirror.miss")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
