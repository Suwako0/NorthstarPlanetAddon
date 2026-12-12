package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * 水星「温度」战斗语言的最小实现（设计案 2.1 / 4.4 节）。
 *
 * <p>雅努斯靠「两面的平衡」维持形态：昼面碰到冷源、夜面碰到热源，护甲就裂开。
 * 这里不新建温度场，只做一件事 —— <b>读附近的方块，回答「这里够冷 / 够热吗」</b>，
 * 数据源全部是原版方块、北极星既有的液氧，以及本模组那几件工业战斗道具：</p>
 *
 * <ul>
 *   <li>冷源：冰 / 浮冰 / 蓝冰 / 雪块 / 细雪 / 本模组的<b>液氧霜</b> / {@code northstar:liquid_oxygen}</li>
 *   <li>热源：岩浆 / 岩浆块 / 火 / 灵魂火 / 营火 / 被点着的<b>钨加热板</b></li>
 * </ul>
 *
 * <p>扫描范围是半径 {@value #DEFAULT_RADIUS} 格、上下各 2 格：只回答「脚下这一圈」，
 * 调用频率被雅努斯压到 20 tick 一次，1300 个方块的状态读取对服务端可以忽略。</p>
 *
 * <p><b>返回的是来源等级而不是布尔值</b>（WP-4.2 反逃课）：原版冰 / 岩浆随手可放、无限量，
 * 不能让它们和模组的液氧霜 / 钨加热板等价 —— 见 {@link Source}。</p>
 */
public final class TemperatureField {

    /** 雅努斯的判定半径（设计案 4.4：周围 5 格）。 */
    public static final int DEFAULT_RADIUS = 5;

    /** 上下扫描厚度：只关心 Boss 脚下几层，不扫整条垂直轴。 */
    private static final int VERTICAL_RADIUS = 2;

    /** 北极星既有的液态氧方块（软引用：只比较注册名，不 import 北极星的类）。 */
    private static final ResourceLocation NORTHSTAR_LIQUID_OXYGEN =
            ResourceLocation.fromNamespaceAndPath("northstar", "liquid_oxygen");

    private static final Set<ResourceLocation> COLD_IDS = Set.of(
            id("minecraft", "ice"),
            id("minecraft", "packed_ice"),
            id("minecraft", "blue_ice"),
            id("minecraft", "snow_block"),
            id("minecraft", "powder_snow"),
            id("minecraft", "frosted_ice"),
            NORTHSTAR_LIQUID_OXYGEN);

    private static final Set<ResourceLocation> HOT_IDS = Set.of(
            id("minecraft", "lava"),
            id("minecraft", "magma_block"),
            id("minecraft", "fire"),
            id("minecraft", "soul_fire"),
            id("minecraft", "campfire"),
            id("minecraft", "soul_campfire"),
            id("minecraft", "lava_cauldron"));

    private TemperatureField() {
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    /** 周围有没有冷源（雅努斯昼面破防条件）。 */
    public static boolean hasColdSource(Level level, Vec3 center, int radius) {
        return coldSource(level, center, radius) != Source.NONE;
    }

    /** 周围有没有热源（雅努斯夜面破防条件）。 */
    public static boolean hasHeatSource(Level level, Vec3 center, int radius) {
        return heatSource(level, center, radius) != Source.NONE;
    }

    /** 周围的冷源（带来源等级）。 */
    public static Source coldSource(Level level, Vec3 center, int radius) {
        return scan(level, center, radius, false);
    }

    /** 周围的热源（带来源等级）。 */
    public static Source heatSource(Level level, Vec3 center, int radius) {
        return scan(level, center, radius, true);
    }

    /**
     * 温度源的来源等级 —— 反逃课的关键（WP-4.2）。
     *
     * <p>原版的冰 / 岩浆 / 营火是<b>无限量、零成本、随手可放</b>的：如果它们和本模组的
     * 液氧霜 / 钨加热板等价，玩家只需要在场地里摆一块冰就能无限刷雅努斯的 15 秒破防，
     * 「温度错配」这套机制就退化成了「带两块冰」。所以调用方必须能区分两者。</p>
     */
    public enum Source {
        /** 附近没有对应温度源。 */
        NONE,
        /** 只有原版方块（冰 / 岩浆 / 营火……）：只给短破防。 */
        VANILLA,
        /** 本模组的战斗道具（液氧霜 / 点燃的钨加热板 / 北极星液态氧）：给完整破防。 */
        MOD
    }

    /**
     * @param heat true 找热源，false 找冷源
     */
    private static Source scan(Level level, Vec3 center, int radius, boolean heat) {
        BlockPos origin = BlockPos.containing(center);
        boolean vanilla = false;
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-radius, -VERTICAL_RADIUS, -radius),
                origin.offset(radius, VERTICAL_RADIUS, radius))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            // 本模组的两件道具：被点着的钨加热板 = 热源；液氧霜 = 冷源。命中即最强，直接返回。
            if (state.is(MNABlocks.TUNGSTEN_HEATER_PLATE.get())) {
                if (heat && state.getValue(com.suwako.northstarplanetaddon.mercury.block.TungstenHeaterPlateBlock.LIT)) {
                    return Source.MOD;
                }
                continue;
            }
            if (state.is(MNABlocks.LIQUID_OXYGEN_FROST.get())) {
                if (!heat) {
                    return Source.MOD;
                }
                continue;
            }
            ResourceLocation key = state.getBlock().builtInRegistryHolder().key().location();
            if (key.equals(NORTHSTAR_LIQUID_OXYGEN)) {
                if (!heat) {
                    return Source.MOD;
                }
                continue;
            }
            if (heat ? HOT_IDS.contains(key) : COLD_IDS.contains(key)) {
                // 先记下来继续扫：同一片区域里只要有一件模组道具，就按模组道具算。
                vanilla = true;
            }
        }
        return vanilla ? Source.VANILLA : Source.NONE;
    }

    /** 熔岩类与火类：给「热源在 5 格内」的即时提示用（与扫描同源，便于 debug 命令复用）。 */
    public static boolean isHotBlock(BlockState state) {
        return state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.FIRE)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE);
    }
}
