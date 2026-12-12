package com.suwako.northstarplanetaddon.venus.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 云钩（设计草案 6.2 节）：2 伤害 / 400 耐久；右键钩住 24 格内的方块或生物并拉近，
 * 对空中的目标可以拉下来。
 *
 * <p>无客户端按键、无自建投射物实体：直接用 {@link Player#pick} 做射线判定，
 * 命中生物就把目标拉向玩家（空中目标额外给一个向下的分量），
 * 命中方块就把玩家拉向方块（抓钩位移）。</p>
 */
public class CloudHookItem extends Item {

    public static final double RANGE = 24.0D;

    public CloudHookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        // WP-6.2：player.pick() 只返回方块命中，生物分支永远进不去。
        // 先用方块射线截断距离，再用 ProjectileUtil 做实体射线。
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(RANGE));
        BlockHitResult blockHit = level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }
        net.minecraft.world.phys.AABB searchBox = player.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(1.0D);
        EntityHitResult entityHit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                level, player, eye, end, searchBox,
                candidate -> candidate instanceof LivingEntity living && living != player
                        && living.isAlive() && !living.isSpectator()
                        && !(candidate instanceof com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity));
        boolean used = false;

        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            Vec3 pull = player.position().subtract(target.position());
            Vec3 direction = pull.lengthSqr() > 0.01D ? pull.normalize() : Vec3.ZERO;
            target.setDeltaMovement(direction.x * 0.9D, 0.35D, direction.z * 0.9D);
            target.hurtMarked = true;
            // 空中目标拉下：给一个额外的向下分量
            if (!target.onGround()) {
                target.setDeltaMovement(target.getDeltaMovement().x, Math.min(0.0D, target.getDeltaMovement().y - 0.4D),
                        target.getDeltaMovement().z);
            }
            used = true;
        } else if (blockHit.getType() == HitResult.Type.BLOCK) {
            Vec3 pull = Vec3.atCenterOf(blockHit.getBlockPos()).subtract(player.position());
            Vec3 direction = pull.normalize();
            player.setDeltaMovement(direction.x * 1.2D, Math.max(0.45D, direction.y * 1.2D + 0.2D),
                    direction.z * 1.2D);
            player.hasImpulse = true;
            // 抓钩位移是「被拉过去」：清零 fallDistance 并补 hurtMarked，否则客户端不应用速度，
            // 而且到顶后照常吃满坠落伤害。
            player.fallDistance = 0.0F;
            player.hurtMarked = true;
            // 落点减免：抓钩是「被拉上去」，不该再摔一次
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.SLOW_FALLING, 60, 0, false, false, false));
            used = true;
        }

        if (!used) {
            return InteractionResultHolder.pass(stack);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS,
                1.0F, 1.2F);
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(this, 10);
        player.swing(hand, true);
        return InteractionResultHolder.success(stack);
    }
}
