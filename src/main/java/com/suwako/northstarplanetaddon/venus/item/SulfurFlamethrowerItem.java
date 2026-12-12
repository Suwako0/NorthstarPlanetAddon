package com.suwako.northstarplanetaddon.venus.item;

import com.suwako.northstarplanetaddon.venus.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 硫火喷射器（设计草案 6.2 节）：持续喷射 6 伤害/秒，点燃目标 8s，
 * 消耗 100 mB 硫酸/秒（用 {@code northstar_planet_addon:charge} 组件存燃料，满 600）。
 *
 * <p>实现上没有流体系统：燃料直接记在物品的 {@code charge} 组件里，
 * 每 4 tick 消耗 5 mB（= 100 mB/s），同时对一个 4 格锥形范围结算 1.5 伤害
 * （4 tick 一次 ≈ 6/s）。燃料耗尽会自动打断使用。</p>
 */
public class SulfurFlamethrowerItem extends Item {

    /** 燃料由背负罐提供，喷枪本身不存燃料。 */
    public static final int FUEL_PER_TICK = 5;
    public static final int BURN_INTERVAL = 4;
    public static final float DAMAGE_PER_BURN = 1.5F;
    public static final double RANGE = 4.5D;
    public static final int USE_DURATION = 100;

    public SulfurFlamethrowerItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int fuel = SulfurBackpackItem.fuelOf(player);
        if (fuel < 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.northstar_planet_addon.flamethrower_no_tank")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (fuel <= 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.northstar_planet_addon.flamethrower_empty")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (remainingUseDuration % BURN_INTERVAL != 0) {
            return;
        }
        if (!(living instanceof Player player)) {
            living.releaseUsingItem();
            return;
        }
        int fuel = SulfurBackpackItem.fuelOf(player);
        if (fuel <= 0) {
            living.releaseUsingItem();
            return;
        }
        // WP-6.2：扣燃料必须在 !isClientSide 之后 —— 客户端也扣的话，两边各扣一次、
        // 而且客户端扣完还能继续喷；顺带补上耐久消耗（原来这把喷枪永不磨损）。
        if (level.isClientSide) {
            return;
        }
        SulfurBackpackItem.consume(player, FUEL_PER_TICK * BURN_INTERVAL);
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));

        Vec3 look = living.getLookAngle();
        Vec3 origin = living.getEyePosition();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                living.getBoundingBox().inflate(RANGE), candidate -> candidate != living && candidate.isAlive())) {
            // 瞄准碰撞箱中心（不是脚底），并做一次视线遮挡检查，隔着墙不该烧到人
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
            if (toTarget.lengthSqr() < 1.0E-4D) {
                continue;
            }
            Vec3 direction = toTarget.normalize();
            if (look.dot(direction) > 0.55D && target.distanceTo(living) <= RANGE
                    && living.hasLineOfSight(target)) {
                target.hurt(level.damageSources().playerAttack(player), DAMAGE_PER_BURN);
                target.igniteForSeconds(3.0F);
            }
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLAME,
                    origin.x + look.x * 1.5D, origin.y + look.y * 1.5D, origin.z + look.z * 1.5D,
                    8, 0.3D, 0.3D, 0.3D, 0.02D);
            serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                    origin.x + look.x * 2.0D, origin.y + look.y * 2.0D, origin.z + look.z * 2.0D,
                    4, 0.3D, 0.3D, 0.3D, 0.01D);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.flamethrower.tank")
                .withStyle(ChatFormatting.YELLOW));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
