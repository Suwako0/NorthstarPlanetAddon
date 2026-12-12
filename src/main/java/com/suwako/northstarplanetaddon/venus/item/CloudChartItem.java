package com.suwako.northstarplanetaddon.venus.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Map;

/**
 * 云图仪（设计草案 6.3 节）：显示 64 格内结构方向；集齐 12 条云图残页后显示宝箱位置。
 *
 * <p>没有结构定位 API 时的实现：扫描 64 格内的容器（箱子）与遗迹方块
 * （钨块 / 硫晶块，云港遗迹的建材），报告最近目标的方向与距离。
 * 背包里 {@code cloud_map_fragment} ≥ 12 时额外报告精确坐标。</p>
 */
public class CloudChartItem extends Item {

    public static final int SCAN_RADIUS = 64;
    public static final int LOG_THRESHOLD = 12;

    public CloudChartItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        int fragments = 0;
        for (ItemStack inv : player.getInventory().items) {
            if (inv.is(com.suwako.northstarplanetaddon.venus.registry.ModItems.CLOUD_MAP_FRAGMENT.get())) {
                fragments += inv.getCount();
            }
        }

        BlockPos playerPos = player.blockPosition();
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        int containers = 0;

        // WP-6.1：原来用 BlockPos.betweenClosed 扫 129×65×129 = 1,081,665 格并逐格 getBlockState，
        // 一次右键就把主线程卡住几百毫秒。现在只遍历扫描半径覆盖到的**已加载区块**的
        // blockEntities 集合 —— 箱子 / 木桶本身就是方块实体，一个都不漏，而空区块的代价是 0。
        int chunkRadius = (SCAN_RADIUS + 15) / 16;
        int minY = playerPos.getY() - SCAN_RADIUS / 2;
        int maxY = playerPos.getY() + SCAN_RADIUS / 2;
        ChunkPos center = new ChunkPos(playerPos);
        for (int cx = -chunkRadius; cx <= chunkRadius; cx++) {
            for (int cz = -chunkRadius; cz <= chunkRadius; cz++) {
                int chunkX = center.x + cx;
                int chunkZ = center.z + cz;
                if (!level.hasChunk(chunkX, chunkZ)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                for (Map.Entry<BlockPos, ?> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.getY() < minY || pos.getY() > maxY) {
                        continue;
                    }
                    var state = level.getBlockState(pos);
                    if (!state.is(Blocks.CHEST) && !state.is(Blocks.BARREL)) {
                        continue;
                    }
                    containers++;
                    double distance = pos.distSqr(playerPos);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = pos.immutable();
                    }
                }
            }
        }

        // 即使这次没扫到东西也进冷却：扫描本身有成本，连点云图仪等于连点主线程。
        player.getCooldowns().addCooldown(this, 80);

        if (nearest == null) {
            player.displayClientMessage(Component.translatable("message.northstar_planet_addon.chart_none", SCAN_RADIUS)
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.success(stack);
        }

        // WP-9（9.2.3）：方向是「组件」而非服务端求值过的字符串（见 describeDirection）。
        Component direction = describeDirection(playerPos, nearest);
        int distance = (int) Math.sqrt(nearestDistance);
        if (fragments >= LOG_THRESHOLD) {
            player.displayClientMessage(Component.translatable("message.northstar_planet_addon.chart_exact",
                            direction, distance, nearest.getX(), nearest.getY(), nearest.getZ(), containers)
                    .withStyle(ChatFormatting.GOLD), true);
        } else {
            player.displayClientMessage(Component.translatable("message.northstar_planet_addon.chart_hint",
                            direction, distance, containers, LOG_THRESHOLD - fragments)
                    .withStyle(ChatFormatting.AQUA), true);
        }

        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        return InteractionResultHolder.success(stack);
    }

    /**
     * 方向文案：南北 / 东西两段各自从语言文件取，中间直接拼。
     *
     * <p>中文拼出「东北」，英文拼出「NE」，都不需要为 8 个方向各写一条键；
     * 距离太近（&lt; 4 格）时两段都为空，退回语言文件里的「脚下 / here」。</p>
     *
     * <p>WP-9（9.2.3）：返回 {@link Component} 而不是 {@code String}。
     * 旧实现用 {@code Component.translatable(...).getString()} 在<b>服务端</b>求值 ——
     * 服务端没有玩家语言环境，永远拿到 en_us，中文客户端看到的是「NE 32」而不是「东北 32」。
     * 把组件原样塞进外层消息，翻译留到客户端渲染时再做。</p>
     */
    private static Component describeDirection(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        boolean hasNS = Math.abs(dz) >= 4;
        boolean hasEW = Math.abs(dx) >= 4;
        if (!hasNS && !hasEW) {
            return Component.translatable("message.northstar_planet_addon.chart.direction.here");
        }
        Component northSouth = hasNS
                ? Component.translatable(dz > 0
                ? "message.northstar_planet_addon.chart.direction.s"
                : "message.northstar_planet_addon.chart.direction.n")
                : Component.empty();
        Component eastWest = hasEW
                ? Component.translatable(dx > 0
                ? "message.northstar_planet_addon.chart.direction.e"
                : "message.northstar_planet_addon.chart.direction.w")
                : Component.empty();
        return Component.empty().append(northSouth).append(eastWest);
    }
}
