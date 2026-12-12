package com.suwako.northstarplanetaddon.mercury.item;

import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import com.suwako.northstarplanetaddon.mercury.world.SunbathManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 反射镜（水星设计案 2.4 / 5.3）：白天手持对准灼阳鱼王 → 打断「风暴庇护」并破防 8 秒。
 *
 * <p>判定很轻：射线从眼睛打 24 格，只认<b>白天 + 看得见天</b>。它不是一件武器，
 * 而是把「水星最强的光」变成战术资源的那件道具 —— 也提醒玩家：这个 Boss 的解法在场地和道具里，
 * 不在加点里。</p>
 *
 * <p><b>命中判定的两步</b>（WP-4.1）：先用 {@code level.clip} 求出「光被墙挡住之前能走多远」，
 * 再让 {@link ProjectileUtil#getEntityHitResult} 在这段有效距离里找最近的活体 —— 不能像原来那样
 * 只靠 {@code player.pick()}（它只报方块或实体其中之一，实体在墙后就打不到，实体和方块同时在
 * 同一格里会互相遮挡）。</p>
 */
public class ReflectionMirrorItem extends Item {

    /** 照射距离。 */
    private static final double RANGE = 24.0D;
    /** 使用冷却：5 秒。 */
    private static final int COOLDOWN_TICKS = 100;
    /** 实体命中箱的容错半径（与玩家自身的碰撞箱外扩一起用）。 */
    private static final double ENTITY_HIT_INFLATE = 1.0D;

    public ReflectionMirrorItem(Properties properties) {
        super(properties);
    }

    /** 用法提示：白天 + 露天 + 对准灼阳鱼王，三个条件缺一不可。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.reflection_mirror")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            // 昼夜统一读 SunbathManager：固定时间的维度里 Level#isDay 永远是 false。
            boolean daytime = SunbathManager.isDaytime(level) && level.canSeeSky(player.blockPosition());
            if (!daytime) {
                player.displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.reflection_mirror.no_light")
                        .withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(stack);
            }
            BlazingSunfishKingEntity king = findKing(level, player);
            if (king != null) {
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

    /**
     * 从眼睛沿视线打 24 格，返回被照亮的那只灼阳鱼王（没有就返回 {@code null}）。
     *
     * <p>顺序固定：先算方块遮挡把射线截短，再在这段距离内找实体 —— 墙后面的鱼王不该被照到，
     * 贴着墙站的鱼王也不该因为方块先被 {@code clip} 命中而漏掉。</p>
     */
    private static BlazingSunfishKingEntity findKing(Level level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));
        BlockHitResult wall = level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) {
            end = wall.getLocation();
        }
        AABB searchBox = player.getBoundingBox()
                .expandTowards(end.subtract(eye))
                .inflate(ENTITY_HIT_INFLATE);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player, eye, end, searchBox,
                ReflectionMirrorItem::isMirrorTarget,
                RANGE * RANGE);
        if (entityHit == null) {
            return null;
        }
        Entity target = entityHit.getEntity();
        return target instanceof BlazingSunfishKingEntity king ? king : null;
    }

    /** 只认活着的、可被选中的活体；旁观者不参与。 */
    private static boolean isMirrorTarget(Entity entity) {
        return entity instanceof LivingEntity living
                && living.isAlive()
                && !living.isSpectator()
                && entity.isPickable();
    }
}
