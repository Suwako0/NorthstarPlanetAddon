package com.suwako.northstarplanetaddon.venus.world;

import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 高压观测塔旧版占位特征（保留注册 ID 以兼容旧存档）。
 *
 * <p>正式版高压观测塔已升级为 51×62×51 的 Jigsaw 机械天文结构模板
 * {@code data/northstar_planet_addon/structure/observation_tower.nbt}
 * （由 {@code tools/obstower/gen.mjs} 生成，经
 * {@code worldgen/structure/observation_tower.json} 在 {@code metal_frost_highlands} 与
 * {@code cloud_archipelago} 群系生成）。塔底仍保留 3 只战利品箱（含气压计、压力阀与保底弹道校准器）
 * 与宽敞召唤大厅，顶层天文穹顶另含 1 只探索战利品箱；玩家在塔底使用「压力阀」即可召唤赫菲斯托斯。</p>
 */
public class ObservationTowerFeature extends Feature<NoneFeatureConfiguration> {

    private static final int HEIGHT = 30;

    public ObservationTowerFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        var metal = RuinPalette.TRIM;
        var stone = RuinPalette.CASE;
        var crystal = RuinPalette.CRYSTAL;

        RuinBuilder.platform(level, origin, 5, 3, stone);
        RuinBuilder.tower(level, origin, 3, HEIGHT, metal, crystal);
        RuinPalette.truss(level, origin, 3, HEIGHT);

        // WP-9（9.2.3）：门洞必须在 truss **之后**才挖。
        // truss 每隔 4 格沿四面墙补一根铜柱，其中 (0,1,3) 正好是门洞的下半格 ——
        // 旧顺序「先挖门 → 再 truss」等于把门又砌回去了，玩家进不了塔、也上不到顶层。
        var air = Blocks.AIR.defaultBlockState();
        level.setBlock(origin.offset(0, 1, 3), air, 2);
        level.setBlock(origin.offset(0, 2, 3), air, 2);
        // 梯子挂在**对面**那条实墙（z=-2，支撑是 z=-3 的北墙，所以朝南），进门直走就能爬。
        var ladder = Blocks.LADDER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.SOUTH);
        for (int y = 1; y <= HEIGHT + 1; y++) {
            level.setBlock(origin.offset(0, y, -2), ladder, 2);
        }

        // 顶层平台（梯子穿出的位置保持空）
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                level.setBlock(origin.offset(dx, HEIGHT + 1, dz), stone, 2);
            }
        }
        level.setBlock(origin.offset(0, HEIGHT + 1, -2), ladder, 2);
        level.setBlock(origin.offset(0, HEIGHT + 2, 0), crystal, 2);

        // 塔底箱子（含气压计）
        RuinBuilder.chest(level, origin.offset(1, 1, 1), "chests/observation_tower", random.nextLong(),
                Direction.SOUTH);
        RuinBuilder.chest(level, origin.offset(-1, 1, 1), "chests/observation_tower", random.nextLong(),
                Direction.SOUTH);
        RuinBuilder.chest(level, origin.offset(1, 1, -1), "chests/observation_tower_calibrator", random.nextLong(),
                Direction.NORTH);
        RuinBuilder.chest(level, origin.offset(-1, 1, -1), "chests/observation_tower", random.nextLong(),
                Direction.NORTH);
        RuinPalette.detail(level, origin, 5, 4);
        return true;
    }
}
