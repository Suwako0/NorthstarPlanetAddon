package com.suwako.northstarplanetaddon.industry.event;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloyGear;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.Collection;

/**
 * 宇宙合金的「引力」被动（PLAN §2.6，需求 §3.2.3 工具效果 2）。
 *
 * <ul>
 *   <li>{@link BlockDropsEvent}：破坏者是玩家且主手是宇宙合金<b>工具</b>（剑 / 镐 / 斧 / 锹 / 锄）时，
 *       把每个掉落物拉向玩家（改位置比改速度可靠）；不碰经验球、不改掉落数量。</li>
 *   <li>{@link LivingDropsEvent}：击杀者是玩家且主手是宇宙合金<b>剑</b>时同理。</li>
 * </ul>
 *
 * <p>半径用 {@code alloy.gravityRadius}（默认 6 格），两个事件都按这个半径限制 ——
 * 需求说的就是「引力半径」，超出半径的目标不该被吸过来。</p>
 *
 * <p>只吸引「本次破坏 / 击杀」产生的掉落物：两个事件本身就是这一次的掉落列表，
 * {@code ExperienceOrb} 不在这两个事件里，所以经验球天然不受影响。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class CosmicGravityEvents {

    private CosmicGravityEvents() {
    }

    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        // getBreaker() 可空（活塞 / 爆炸破坏时没有破坏者）。
        if (!(event.getBreaker() instanceof Player player)) {
            return;
        }
        if (!CosmicAlloyGear.isTool(player.getMainHandItem())) {
            return;
        }
        Collection<ItemEntity> drops = event.getDrops();
        if (drops.isEmpty()) {
            return;
        }
        // 被破坏的方块必须在玩家 gravityRadius（默认 6 格）以内。
        if (!withinGravityRadius(player, event.getPos())) {
            return;
        }
        pullTowards(player, drops);
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        // 需求原文是「使用宇宙合金剑击杀生物」，这里严格按剑判定（斧/镐击杀不触发）。
        if (!(event.getSource().getEntity() instanceof Player player)) {
            return;
        }
        if (!CosmicAlloyGear.isSword(player.getMainHandItem())) {
            return;
        }
        Collection<ItemEntity> drops = event.getDrops();
        if (drops.isEmpty()) {
            return;
        }
        // 生物尸体（掉落物生成处）同样要在引力半径内。
        if (!withinGravityRadius(player, event.getEntity())) {
            return;
        }
        pullTowards(player, drops);
    }

    // ================================================================ 内部

    private static boolean withinGravityRadius(Player player, BlockPos pos) {
        double radius = IndustryConfig.gravityRadius();
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)
                <= radius * radius;
    }

    private static boolean withinGravityRadius(Player player, Entity entity) {
        double radius = IndustryConfig.gravityRadius();
        return player.distanceToSqr(entity) <= radius * radius;
    }

    /**
     * 把掉落物搬到玩家脚下半径 0.75 格的随机点（抬高 0.5 格）。
     *
     * <p>只改位置、<b>不</b> {@code discard()}：物品照原版拾取规则进入背包，
     * 背包满时按原版行为留在地上。</p>
     */
    private static void pullTowards(Player player, Collection<? extends ItemEntity> drops) {
        for (ItemEntity drop : drops) {
            if (drop == null || !drop.isAlive()) {
                continue;
            }
            double x = player.getX() + (player.getRandom().nextDouble() - 0.5D) * 1.5D;
            double y = player.getY() + 0.5D;
            double z = player.getZ() + (player.getRandom().nextDouble() - 0.5D) * 1.5D;
            drop.setPos(x, y, z);
            // 清掉生成时的随机抛射初速度，否则会立刻飞离玩家。
            drop.setDeltaMovement(0.0D, 0.0D, 0.0D);
        }
    }
}
