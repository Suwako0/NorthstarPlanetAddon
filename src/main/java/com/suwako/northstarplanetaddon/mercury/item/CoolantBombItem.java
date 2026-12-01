package com.suwako.northstarplanetaddon.mercury.item;

import com.suwako.northstarplanetaddon.mercury.entity.CoolantBombEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 液氧冷却弹（水星设计案 2.4）：投掷物，命中或落地把落点降到 −150 ℃、持续 20 秒。
 *
 * <p>实现上它落成一块<b>液氧霜</b>方块：冷源是一个真实存在的方块，所以雅努斯的温度判定
 * 读的是它，而不是某个只存在于代码里的温度值。用完即融，不污染地形。</p>
 */
public class CoolantBombItem extends Item {

    /** 投掷冷却：1 秒（手感用，不是平衡数值）。 */
    private static final int THROW_COOLDOWN_TICKS = 20;

    public CoolantBombItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && level instanceof ServerLevel server) {
            CoolantBombEntity bomb = new CoolantBombEntity(server, player);
            bomb.setPos(player.getX(), player.getEyeY() - 0.15D, player.getZ());
            bomb.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.05F, 0.6F);
            server.addFreshEntity(bomb);
        }
        player.getCooldowns().addCooldown(this, THROW_COOLDOWN_TICKS);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
