package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水星两个 Boss 场地的<b>建造助手</b>（设计案 2.2）。
 *
 * <p>这不是世界生成：设计案要求的 {@code messenger_path} / {@code janus_temple} 结构本该走
 * {@code RuinBuilder}，但那套结构 JSON 要先有美术与布局定稿。这里先用指令搭出来，
 * 让战斗能测、方块能验收；等结构定稿后再把同一套形状搬进 RuinBuilder，玩法代码不用改。</p>
 *
 * <ul>
 *   <li><b>晨昏线竞技场</b>：半径 24 的圆形硬地面 + 3 格高围墙（围墙是墨丘利「撞墙硬直」的支点）；</li>
 *   <li><b>双面神殿</b>：24×24×20、上下两层 —— 上层露天（受昼夜 / 风暴影响），下层封闭（安全但没窗口）。</li>
 * </ul>
 *
 * <p>两种场地砖都是不可破坏方块（{@code strength(-1, 3600000)}），并挂在 {@code boss_arena} 方块标签上。</p>
 */
public final class MercuryArenaBuilder {

    /** 晨昏线竞技场半径（设计案 2.2：≥ 24）。 */
    public static final int MESSENGER_RADIUS = 24;

    /** 围墙高度（3 格，够撞、不够挡视线）。 */
    public static final int MESSENGER_WALL_HEIGHT = 3;

    private MercuryArenaBuilder() {
    }

    /** 以 {@code center} 的地面为基准搭晨昏线竞技场（地面在 center 下方一格）。 */
    public static void buildMessengerArena(ServerLevel level, BlockPos center) {
        BlockState floor = MNABlocks.MESSENGER_ARENA_TILE.get().defaultBlockState();
        BlockState wall = MNABlocks.MESSENGER_ARENA_TILE.get().defaultBlockState();
        int radiusSq = MESSENGER_RADIUS * MESSENGER_RADIUS;

        for (int dx = -MESSENGER_RADIUS; dx <= MESSENGER_RADIUS; dx++) {
            for (int dz = -MESSENGER_RADIUS; dz <= MESSENGER_RADIUS; dz++) {
                int distanceSq = dx * dx + dz * dz;
                if (distanceSq > radiusSq) {
                    continue;
                }
                BlockPos floorPos = center.offset(dx, -1, dz);
                level.setBlockAndUpdate(floorPos, floor);
                // 清空场地上方 4 格，防止树木 / 地形把冲刺路线堵死
                for (int dy = 0; dy < 4; dy++) {
                    BlockPos air = center.offset(dx, dy, dz);
                    if (!level.getBlockState(air).isAir()) {
                        level.setBlockAndUpdate(air, Blocks.AIR.defaultBlockState());
                    }
                }
                // 外圈 3 格高围墙（只要最外两圈，避免把地面整圈挖空）
                if (distanceSq >= (MESSENGER_RADIUS - 1) * (MESSENGER_RADIUS - 1)) {
                    for (int dy = 0; dy < MESSENGER_WALL_HEIGHT; dy++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz), wall);
                    }
                }
            }
        }
    }

    /** 以 {@code center} 的地面为基准搭双面神殿：下层封闭、上层露天。 */
    public static void buildJanusTemple(ServerLevel level, BlockPos center) {
        BlockState brick = MNABlocks.JANUS_TEMPLE_BRICK.get().defaultBlockState();
        int half = 12;
        int lowerHeight = 8;
        int upperRail = 3;

        // 下层地面 + 四面墙
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                level.setBlockAndUpdate(center.offset(dx, -1, dz), brick);
                boolean edge = Math.abs(dx) == half || Math.abs(dz) == half;
                if (edge) {
                    for (int dy = 0; dy < lowerHeight; dy++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz), brick);
                    }
                } else {
                    // 下层封闭室内：清空到墙高
                    for (int dy = 0; dy < lowerHeight; dy++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        // 上层甲板（在 y = center.y + lowerHeight 的位置铺一层），中间留 6×6 的洞当楼梯口
        int deckY = lowerHeight;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {
                    continue;
                }
                level.setBlockAndUpdate(center.offset(dx, deckY, dz), brick);
            }
        }

        // 上层露天：只有一圈 3 格高女儿墙（不封顶 → 受昼夜与太阳风暴影响）
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                if (Math.abs(dx) != half && Math.abs(dz) != half) {
                    continue;
                }
                for (int dy = 1; dy <= upperRail; dy++) {
                    level.setBlockAndUpdate(center.offset(dx, deckY + dy, dz), brick);
                }
            }
        }

        // 下层入口：南面墙开一个 2×3 的门洞
        for (int dy = 0; dy < 3; dy++) {
            level.setBlockAndUpdate(center.offset(0, dy, half), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(center.offset(1, dy, half), Blocks.AIR.defaultBlockState());
        }
        // 确保甲板层在下层是实心的（上面跳过 6×6 洞时补住，只留一处上下通道）
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                    continue;
                }
                if (level.getBlockState(center.offset(dx, deckY, dz)).isAir()) {
                    level.setBlockAndUpdate(center.offset(dx, deckY, dz), brick);
                }
            }
        }
    }
}
