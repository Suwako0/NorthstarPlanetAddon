package com.suwako.northstarplanetaddon.venus.world;

import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 熔管城市旧版占位特征（保留注册 ID 以兼容旧存档）。
 *
 * <p>正式版熔管城市已升级为 68×60×68 的 Jigsaw 阿佛洛狄忒·硫之女王 Boss 竞技场要塞结构模板
 * {@code data/northstar_planet_addon/structure/lava_tube_city.nbt}
 * （由 {@code tools/lavatubecity/gen.mjs} 生成，经
 * {@code worldgen/structure/lava_tube_city.json} 在 {@code lava_tube_galleries} 群系生成）。
 * 全建筑 99.9% 采用机械动力、机械动力：北极星与本模组方块搭建，配色贴合 Boss 阿佛洛狄忒的
 * 「深渊黑曜暗紫 + 荧光硫酸酸绿 + 皇家紫晶 + 硫金黄铜」视觉体系：
 * 含 33×33 无遮挡四象限黑曜暗紫 Boss 广场、荧光硫酸护城河与四向石桥、北/西双工业拱门与对称铁栅格机械舱、
 * 四角黄黑警戒龙门架、西北内角通高硫酸瀑布与架空发光酸液管桥、西南/东北双动力主堡塔、
 * 西北核心熔炉尖塔、双座相向高耸黄铜硫金塔式起重机与 7 座紫绿条纹烟囱；
 * 建筑内外共配置 12 只战利品箱（8× {@code chests/lava_tube_city} + 4× 核心 Boss 箱 {@code chests/lava_tube_city_boss}）。</p>
 *
 * <p>阿佛洛狄忒不在此生成：按草案 4.4 节，它由玩家在中央 Boss 广场硫晶召唤核放置「硫心」召唤，
 * 二层北/西城墙高台可在 P2 结茧酸位上升阶段供玩家登高避险。</p>
 */
public class LavaTubeCityFeature extends Feature<NoneFeatureConfiguration> {

    /** 三层平台半径与高度：WP-6.4 要求单层半径不超过 15（原 20）。 */
    private static final int[][] TIERS = {{15, 0}, {11, 6}, {7, 12}};
    /** 四角立柱的位置（跟着最外层半径收进来）。 */
    private static final int CORNER = 13;

    public LavaTubeCityFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        BlockState wall = RuinPalette.CASE_DARK;
        BlockState stone = RuinPalette.CASE;
        BlockState sulfur = RuinPalette.CRYSTAL;
        BlockState air = Blocks.AIR.defaultBlockState();

        // ---------------------------------------------- 三层平台
        for (int[] tier : TIERS) {
            int radius = tier[0];
            int y = tier[1];
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    double distance = Math.sqrt(dx * dx + dz * dz);
                    if (distance > radius) {
                        continue;
                    }
                    level.setBlock(origin.offset(dx, y, dz), stone, 2);
                    if (y > 0) {
                        // 平台下方补一层，避免悬空
                        level.setBlock(origin.offset(dx, y - 1, dz), stone, 2);
                    }
                    // 外环墙体
                    if (distance > radius - 1.0D && Math.floorMod(dx + dz, 6) != 0) {
                        level.setBlock(origin.offset(dx, y + 1, dz), wall, 2);
                        level.setBlock(origin.offset(dx, y + 2, dz), wall, 2);
                    }
                    // 内部清空
                    if (distance < radius - 2.0D) {
                        for (int dy = 1; dy <= 4; dy++) {
                            level.setBlock(origin.offset(dx, y + dy, dz), air, 2);
                        }
                    }
                }
            }
        }

        // ---------------------------------------------- 四角立柱（贯通三层）
        int[][] corners = {{-CORNER, -CORNER}, {CORNER, -CORNER}, {-CORNER, CORNER}, {CORNER, CORNER}};
        for (int[] corner : corners) {
            for (int dy = 1; dy <= 14; dy++) {
                level.setBlock(origin.offset(corner[0], dy, corner[1]), wall, 2);
            }
            level.setBlock(origin.offset(corner[0], 15, corner[1]), sulfur, 2);
        }

        // ---------------------------------------------- 第二层硫晶柱环 + 酸池
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0D;
            int x = (int) Math.round(Math.cos(angle) * 10.0D);
            int z = (int) Math.round(Math.sin(angle) * 10.0D);
            for (int dy = 7; dy <= 9; dy++) {
                level.setBlock(origin.offset(x, dy, z), sulfur, 2);
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 4) {
                    level.setBlock(origin.offset(dx, 6, dz), sulfur, 2);
                }
            }
        }

        // ---------------------------------------------- 第三层中央祭台
        level.setBlock(origin.offset(0, 13, 0), wall, 2);
        level.setBlock(origin.offset(0, 14, 0), sulfur, 2);
        level.setBlock(origin.offset(0, 15, 0), sulfur, 2);

        // ---------------------------------------------- 12 个箱子（每层 4 个）
        int[][] firstTierChests = {{-6, 0}, {6, 0}, {0, -6}, {0, 6}};
        for (int[] c : firstTierChests) {
            RuinBuilder.chest(level, origin.offset(c[0], 1, c[1]), "chests/lava_tube_city",
                    random.nextLong(), Direction.SOUTH);
        }
        int[][] secondTierChests = {{-5, 0}, {5, 0}, {0, -5}, {0, 5}};
        for (int[] c : secondTierChests) {
            RuinBuilder.chest(level, origin.offset(c[0], 7, c[1]), "chests/lava_tube_city",
                    random.nextLong(), Direction.NORTH);
        }
        int[][] thirdTierChests = {{-3, 0}, {3, 0}, {0, -3}, {0, 3}};
        for (int[] c : thirdTierChests) {
            RuinBuilder.chest(level, origin.offset(c[0], 13, c[1]), "chests/lava_tube_city_boss",
                    random.nextLong(), Direction.EAST);
        }
        RuinPalette.detail(level, origin, 6, 4);
        return true;
    }
}
