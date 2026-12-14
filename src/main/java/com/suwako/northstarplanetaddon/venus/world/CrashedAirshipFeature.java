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
 * 坠毁飞艇旧版占位特征（保留注册 ID 以兼容旧存档）。
 *
 * <p>正式版坠毁飞艇已升级为 108×70×55 的 Jigsaw 蒸汽朋克机械残骸结构模板
 * {@code data/northstar_planet_addon/structure/crashed_airship.nbt}
 * （由 {@code tools/crashedairship/gen.mjs} 生成，经
 * {@code worldgen/structure/crashed_airship.json} 在 {@code metal_frost_highlands} 与
 * {@code cloud_archipelago} 群系生成）。全艇 99%+ 采用机械动力、机械动力：北极星与本模组方块搭建，
 * 含坠毁岩峰底座、残破气囊与垂链缆绳、悬空天桥、两层观景舰桥、中甲板蒸汽齿轮核心、尾部拱顶动力舱与两侧 6 叶片旋翼，
 * 内舱与舰桥共配置 4 只战利品箱（3× {@code chests/crashed_airship} + 1× 保底核心箱 {@code chests/crashed_airship_core}）。</p>
 */
public class CrashedAirshipFeature extends Feature<NoneFeatureConfiguration> {

    public CrashedAirshipFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        var hull = RuinPalette.COPPER_WEATHERED;
        var rib = RuinPalette.tungsten();
        var air = Blocks.AIR.defaultBlockState();

        RuinBuilder.clear(level, origin, 8, 6, 4);

        // 主船体：胶囊状
        for (int dx = -7; dx <= 7; dx++) {
            int halfWidth = (Math.abs(dx) > 5) ? 1 : 2;
            for (int dz = -halfWidth; dz <= halfWidth; dz++) {
                level.setBlock(origin.offset(dx, 0, dz), hull, 2);
                level.setBlock(origin.offset(dx, 3, dz), hull, 2);
                if (Math.abs(dz) == halfWidth) {
                    level.setBlock(origin.offset(dx, 1, dz), hull, 2);
                    level.setBlock(origin.offset(dx, 2, dz), hull, 2);
                }
            }
            if (Math.abs(dx) % 3 == 0) {
                level.setBlock(origin.offset(dx, 1, 0), rib, 2);
                level.setBlock(origin.offset(dx, 2, 0), rib, 2);
            }
        }

        // 断裂的尾部（倾斜下沉）
        for (int dx = 8; dx <= 11; dx++) {
            int drop = (dx - 7) / 2;
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(origin.offset(dx, -drop, dz), hull, 2);
                level.setBlock(origin.offset(dx, -drop + 1, dz), air, 2);
            }
        }

        // 破口
        level.setBlock(origin.offset(2, 1, 2), air, 2);
        level.setBlock(origin.offset(2, 2, 2), air, 2);

        RuinBuilder.chest(level, origin.offset(-3, 1, 0), "chests/crashed_airship", random.nextLong(), Direction.EAST);
        RuinBuilder.chest(level, origin.offset(2, 1, -1), "chests/crashed_airship", random.nextLong(), Direction.WEST);
        RuinBuilder.chest(level, origin.offset(5, 1, 1), "chests/crashed_airship_core", random.nextLong(),
                Direction.NORTH);
        RuinPalette.detail(level, origin, 4, 3);
        return true;
    }
}
