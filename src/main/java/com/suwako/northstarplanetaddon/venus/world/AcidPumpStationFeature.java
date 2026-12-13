package com.suwako.northstarplanetaddon.venus.world;

import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 酸泵站旧版占位特征（保留注册 ID 以兼容旧存档）。
 *
 * <p>正式版酸泵站已升级为 63×49×49 的 Jigsaw 科技工业结构模板
 * {@code data/northstar_planet_addon/structure/acid_pump_station.nbt}
 * （由 {@code tools/acidpump/gen.mjs} 生成，经
 * {@code worldgen/structure/acid_pump_station.json} 在 {@code acid_flats} 群系生成）。</p>
 */
public class AcidPumpStationFeature extends Feature<NoneFeatureConfiguration> {

    private static final int RADIUS = 6;

    public AcidPumpStationFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        var stone = RuinPalette.FLOOR;
        var metal = RuinPalette.CASE;
        // 泵体：气动压力机器体系已移除，这里用磨制深板岩表现"被遗弃的立式泵"占位。
        var pump = RuinPalette.CASE_DARK;

        RuinBuilder.platform(level, origin, RADIUS, 3, stone);
        RuinBuilder.wallRing(level, origin, RADIUS, 4, metal, Blocks.AIR.defaultBlockState());
        RuinBuilder.tower(level, origin, 2, 5, metal, ModBlocks.SULFUR_CRYSTAL_BLOCK.get().defaultBlockState());

        // 泵体：两格高的压力罐
        level.setBlock(origin.offset(3, 1, 0), pump, 2);
        level.setBlock(origin.offset(3, 2, 0), pump, 2);
        level.setBlock(origin.offset(-3, 1, 0), pump, 2);

        RuinBuilder.chest(level, origin.offset(1, 1, 1), "chests/acid_pump_station", random.nextLong(),
                net.minecraft.core.Direction.SOUTH);
        RuinBuilder.chest(level, origin.offset(-1, 1, 2), "chests/acid_pump_station", random.nextLong(),
                net.minecraft.core.Direction.NORTH);
        RuinBuilder.chest(level, origin.offset(2, 1, -2), "chests/acid_pump_station", random.nextLong(),
                net.minecraft.core.Direction.EAST);
        RuinPalette.detail(level, origin, RADIUS, 3);
        return true;
    }
}
