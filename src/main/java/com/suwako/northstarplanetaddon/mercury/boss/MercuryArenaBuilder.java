package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * 水星两个 Boss 场地的<b>现场建造助手</b>（设计案 2.2）。
 *
 * <p><b>玩法路径是结构生成，不是这里</b>（WP-4.3）：正式落地版本是两个结构方块 .nbt ——
 * {@code data/northstar_planet_addon/structure/mercury_messenger_arena.nbt} 与
 * {@code mercury_janus_temple.nbt}，由 {@code worldgen/structure} 的 jigsaw 接入
 * {@code #northstar:mercury_biomes}，生成器在 {@code tools/mercury/gen.mjs}。
 * 结构里自带召唤祭坛，所以玩家找到场地就能开打。</p>
 *
 * <p>这个类保留给 {@code /mercuryboss arena messenger|janus} 指令做<b>现场调试</b>
 * （没有结构生成的世界里也能一条命令搭出场地）。形状必须与生成器保持一致：改这里就要改
 * {@code tools/mercury/gen.mjs}，反之亦然。</p>
 *
 * <ul>
 *   <li><b>晨昏线竞技场</b>：半径 24 的圆形硬地面 + 3 格高围墙（围墙是墨丘利「撞墙硬直」的支点）；</li>
 *   <li><b>双面神殿</b>：24×24×20、上下两层 —— 上层露天（受昼夜 / 风暴影响），下层封闭（安全但没窗口）。</li>
 * </ul>
 *
 * <p>两种场地砖都是不可破坏方块（{@code strength(-1, 3600000)}），并挂在 {@code boss_arena} 方块标签上。</p>
 */
public final class MercuryArenaBuilder {

    /** 晨昏线竞技场结构模板 ID。 */
    private static final ResourceLocation MESSENGER_ARENA_TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "mercury_messenger_arena");

    /** 模板内竞技场战斗地坪中心偏移（与 tools/mercury/gen.mjs 中 CX=45, Y_FLOOR=3, CZ=37 对齐）。 */
    private static final int TEMPLATE_CENTER_X = 45;
    private static final int TEMPLATE_FLOOR_Y = 3;
    private static final int TEMPLATE_CENTER_Z = 37;

    /** 双面神殿结构模板 ID（73×56×77，生成器 tools/mercury/gen_janus.mjs）。 */
    private static final ResourceLocation JANUS_TEMPLE_TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "mercury_janus_temple");

    /** 模板内双面神殿中心偏移（CX=36, CZ=36；y=0 基座嵌入地下 1 格使引桥与地面平齐）。 */
    private static final int JANUS_CENTER_X = 36;
    private static final int JANUS_BASE_Y = 1;
    private static final int JANUS_CENTER_Z = 36;

    /**
     * 回退场地也必须带祭坛：正式结构模板里已经自带祭坛
     * （晨昏线祭坛在竞技场正中央，双面祭坛在神殿中央高台）；回退路径以前漏掉了祭坛，
     * 结果在没有结构模板时用指令搭出的场地无法召唤 Boss，下面两处 buildFallback 会在末尾补齐。
     */

    /** 晨昏线竞技场半径（设计案 2.2：≥ 24，回退简易场地用）。 */
    public static final int MESSENGER_RADIUS = 24;

    /** 围墙高度（3 格，够撞、不够挡视线）。 */
    public static final int MESSENGER_WALL_HEIGHT = 3;

    private MercuryArenaBuilder() {
    }

    /**
     * 以 {@code center} 的地面为基准搭晨昏线竞技场（地面在 center 下方一格）。
     * 优先直接放置正式结构模板 {@code mercury_messenger_arena.nbt}，使指令调试与世界生成完全一致；
     * 若结构模板缺失则回退到简易圆柱围墙场地。
     */
    public static void buildMessengerArena(ServerLevel level, BlockPos center) {
        StructureTemplate template = level.getStructureManager().get(MESSENGER_ARENA_TEMPLATE).orElse(null);
        if (template != null) {
            BlockPos origin = center.offset(-TEMPLATE_CENTER_X, -(TEMPLATE_FLOOR_Y + 1), -TEMPLATE_CENTER_Z);
            StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), 2);
            return;
        }
        buildFallbackMessengerArena(level, center);
    }

    private static void buildFallbackMessengerArena(ServerLevel level, BlockPos center) {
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
        // 回退场地也必须带祭坛，位置与正式 NBT 的中央祭坛对应（center 处，即场地中心）。
        level.setBlockAndUpdate(center, MNABlocks.MERCURIUS_ALTAR.get().defaultBlockState());
    }

    /**
     * 以 {@code center} 的地面为基准搭双面神殿：下层封闭庇护所、中层机械动力核心、上层露天决斗场、顶层天穹齿轮环。
     * 优先直接放置正式结构模板 {@code mercury_janus_temple.nbt}，使指令调试与世界生成完全一致；
     * 若结构模板缺失则回退到简易双层方块殿。
     */
    public static void buildJanusTemple(ServerLevel level, BlockPos center) {
        StructureTemplate template = level.getStructureManager().get(JANUS_TEMPLE_TEMPLATE).orElse(null);
        if (template != null) {
            BlockPos origin = center.offset(-JANUS_CENTER_X, -JANUS_BASE_Y, -JANUS_CENTER_Z);
            StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), 2);
            return;
        }
        buildFallbackJanusTemple(level, center);
    }

    private static void buildFallbackJanusTemple(ServerLevel level, BlockPos center) {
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
        // 回退场地没有正式神殿的中央高台：把双面祭坛放在下层大厅中央，走上地面即可开打。
        level.setBlockAndUpdate(center, MNABlocks.JANUS_ALTAR.get().defaultBlockState());
    }
}
