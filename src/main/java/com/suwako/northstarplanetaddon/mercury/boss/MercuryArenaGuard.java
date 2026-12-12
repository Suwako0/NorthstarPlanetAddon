package com.suwako.northstarplanetaddon.mercury.boss;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

import java.util.List;

/**
 * 场地规则（水星设计案 2.2 节）：<b>禁传送逃课</b> 与 <b>场地内不刷小怪</b>。
 *
 * <p>只在「场地里有活着的 Boss」时生效 —— 空着的祭坛不该成为玩家基地的禁飞区。</p>
 *
 * <h2>禁传送的边界</h2>
 * <ul>
 *   <li>玩家<b>已经在</b>场地半径内、且传送目标<b>在场地之外</b> → 取消（这就是「逃课」）；</li>
 *   <li>场地内互相传送（闪现、珍珠在场内换位）→ 允许；</li>
 *   <li>创造 / 旁观 / 权限等级 ≥ 2 的玩家 → 放行（管理员调试不能被自己的规则卡住）；</li>
 *   <li>走出去不算传送：离开边界 40 格 8 秒由 {@code MercuryBossEntity#tickLeash} 判脱战。</li>
 * </ul>
 *
 * <h2>不刷小怪</h2>
 * <p>只在 {@link MobSpawnType#NATURAL} 时拦截：刷怪蛋、刷怪笼、指令召唤都不受影响，
 * 所以验收 Boss 机制时不会被自然刷出来的小怪干扰。</p>
 */
public final class MercuryArenaGuard {

    /** 查找 Boss 的搜索半径：比最大的场地半径（32）再宽一圈。 */
    private static final double SEARCH_RADIUS = 96.0D;

    private MercuryArenaGuard() {
    }

    public static void onTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (player.isCreative() || player.isSpectator() || player.hasPermissions(2)) {
            return;
        }
        MercuryBossEntity boss = arenaBossAt(player.level(), player.position());
        if (boss == null) {
            return;
        }
        // 玩家本来就在场地外 → 这不是逃课，是「路过」。
        // 搜索半径（96 格）远大于场地半径（32 格）：不加这一条，站在场外 90 格处的玩家
        // 连去自己的基地都要被拦（WP-4.2）。
        if (!boss.isInsideArena(player.position())) {
            return;
        }
        // 已经在场地内：允许场内传送，禁止把落点放到场地外
        if (boss.isInsideArena(event.getTarget())) {
            return;
        }
        event.setCanceled(true);
        player.displayClientMessage(Component.translatable(
                "message.northstar_planet_addon.arena.teleport_blocked").withStyle(ChatFormatting.RED), true);
    }

    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Vec3 spawnPosition = new Vec3(event.getX(), event.getY(), event.getZ());
        MercuryBossEntity boss = arenaBossAt(level, spawnPosition);
        if (boss == null) {
            return;
        }
        if (boss.isInsideArena(spawnPosition)) {
            event.setSpawnCancelled(true);
        }
    }

    /** 在给定位置附近找一只「绑了场地且活着」的水星 Boss。 */
    private static MercuryBossEntity arenaBossAt(net.minecraft.world.level.LevelAccessor level, Vec3 position) {
        List<MercuryBossEntity> bosses = level.getEntitiesOfClass(MercuryBossEntity.class,
                AABB.ofSize(position, SEARCH_RADIUS * 2.0D, SEARCH_RADIUS * 2.0D, SEARCH_RADIUS * 2.0D),
                boss -> boss.isAlive() && boss.hasArena());
        return bosses.isEmpty() ? null : bosses.get(0);
    }
}
