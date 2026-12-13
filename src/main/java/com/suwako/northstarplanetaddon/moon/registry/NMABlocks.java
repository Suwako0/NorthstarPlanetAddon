package com.suwako.northstarplanetaddon.moon.registry;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.block.DreamsleepAltarBlock;
import com.suwako.northstarplanetaddon.moon.block.DreamsleepGrassBlock;
import com.suwako.northstarplanetaddon.moon.block.MoonBloomBlock;
import com.suwako.northstarplanetaddon.moon.block.MoonlightSaplingBlock;
import com.suwako.northstarplanetaddon.moon.block.MoonSpiritAltarBlock;
import com.suwako.northstarplanetaddon.moon.block.MoondustFireflyJarBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every block added by the mod. */
public final class NMABlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MoonModule.NAMESPACE);

    /** Brightness of the glowing Moonlight wood family. */
    private static final int LOG_LIGHT = 4;
    private static final int LEAVES_LIGHT = 12;

    /** 梦眠之草 — the soil that covers the floor of the Moonforest. */
    public static final DeferredBlock<DreamsleepGrassBlock> DREAMSLEEP_GRASS = BLOCKS.register("dreamsleep_grass",
            () -> new DreamsleepGrassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GRASS)
                    .strength(0.7F)
                    .sound(SoundType.GRASS)));

    /** 月壤 — the block Dreamsleep Grass grows on top of. */
    public static final DeferredBlock<Block> MOON_SOIL = BLOCKS.registerSimpleBlock("moon_soil",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL));

    /** 月华原木 — faintly glowing trunk of the Moonforest trees. */
    public static final DeferredBlock<RotatedPillarBlock> MOONLIGHT_LOG = BLOCKS.registerBlock("moonlight_log",
            RotatedPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .lightLevel(state -> LOG_LIGHT));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_MOONLIGHT_LOG = BLOCKS.registerBlock("stripped_moonlight_log",
            RotatedPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F)
                    .sound(SoundType.WOOD));

    /**
     * 月华木 — the "bark all round" member of the family. It is a {@link RotatedPillarBlock} rather
     * than a plain {@link Block} so it carries the {@code axis} property: without it the block cannot
     * be stripped in place (the stripped result copies the axis) and it always looks upright.
     */
    public static final DeferredBlock<RotatedPillarBlock> MOONLIGHT_WOOD = BLOCKS.registerBlock("moonlight_wood",
            RotatedPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F)
                    .sound(SoundType.WOOD)
                    .lightLevel(state -> LOG_LIGHT));

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_MOONLIGHT_WOOD = BLOCKS.registerBlock("stripped_moonlight_wood",
            RotatedPillarBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F)
                    .sound(SoundType.WOOD));

    public static final DeferredBlock<Block> MOONLIGHT_PLANKS = BLOCKS.registerSimpleBlock("moonlight_planks",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD));

    // ---------------------------------------------------------------------------------------------
    // 月华木建筑套件。属性逐条对齐原版橡木（oak_*），只是把 WoodType / BlockSetType 换成
    // NMAWoodTypes.MOONLIGHT / MOONLIGHT_SET。全部复用 moonlight_planks 贴图，只有门、活板门
    // 与告示牌有自己的贴图（见 tools/regen-woodset-textures.py）。
    //
    // 声明顺序很重要：楼梯在注册时要读 MOONLIGHT_PLANKS.get().defaultBlockState()，
    // DeferredRegister 用 LinkedHashMap 按声明顺序注册，所以木板必须排在楼梯前面。
    // ---------------------------------------------------------------------------------------------

    /** 月华木台阶。 */
    public static final DeferredBlock<SlabBlock> MOONLIGHT_SLAB = BLOCKS.register("moonlight_slab",
            () -> new SlabBlock(woodProps().strength(2.0F, 3.0F)));

    /** 月华木楼梯。 */
    public static final DeferredBlock<StairBlock> MOONLIGHT_STAIRS = BLOCKS.register("moonlight_stairs",
            () -> new StairBlock(MOONLIGHT_PLANKS.get().defaultBlockState(), woodProps().strength(2.0F, 3.0F)));

    /** 月华木栅栏。 */
    public static final DeferredBlock<FenceBlock> MOONLIGHT_FENCE = BLOCKS.register("moonlight_fence",
            () -> new FenceBlock(woodProps().forceSolidOn().strength(2.0F, 3.0F)));

    /** 月华木栅栏门。 */
    public static final DeferredBlock<FenceGateBlock> MOONLIGHT_FENCE_GATE = BLOCKS.register("moonlight_fence_gate",
            () -> new FenceGateBlock(NMAWoodTypes.MOONLIGHT, woodProps().forceSolidOn().strength(2.0F, 3.0F)));

    /** 月华木门。 */
    public static final DeferredBlock<DoorBlock> MOONLIGHT_DOOR = BLOCKS.register("moonlight_door",
            () -> new DoorBlock(NMAWoodTypes.MOONLIGHT_SET,
                    woodProps().strength(3.0F).noOcclusion().pushReaction(PushReaction.DESTROY)));

    /** 月华木活板门。 */
    public static final DeferredBlock<TrapDoorBlock> MOONLIGHT_TRAPDOOR = BLOCKS.register("moonlight_trapdoor",
            () -> new TrapDoorBlock(NMAWoodTypes.MOONLIGHT_SET,
                    woodProps().strength(3.0F).noOcclusion().isValidSpawn(Blocks::never)));

    /** 月华木按钮 —— 木质按钮按下后保持 30 tick，与原版 woodenButton 一致。 */
    public static final DeferredBlock<ButtonBlock> MOONLIGHT_BUTTON = BLOCKS.register("moonlight_button",
            () -> new ButtonBlock(NMAWoodTypes.MOONLIGHT_SET, 30,
                    woodProps().noCollission().strength(0.5F).pushReaction(PushReaction.DESTROY)));

    /** 月华木压力板。 */
    public static final DeferredBlock<PressurePlateBlock> MOONLIGHT_PRESSURE_PLATE = BLOCKS.register("moonlight_pressure_plate",
            () -> new PressurePlateBlock(NMAWoodTypes.MOONLIGHT_SET,
                    woodProps().forceSolidOn().noCollission().strength(0.5F).pushReaction(PushReaction.DESTROY)));

    /**
     * 月华木告示牌（站立）。方块实体沿用原版 {@code BlockEntityType.SIGN}，
     * 通过 {@code BlockEntityTypeAddBlocksEvent} 把本方块登记进去（见 {@link MoonModule}）。
     */
    public static final DeferredBlock<StandingSignBlock> MOONLIGHT_SIGN = BLOCKS.register("moonlight_sign",
            () -> new StandingSignBlock(NMAWoodTypes.MOONLIGHT, woodProps().forceSolidOn().noCollission().strength(1.0F)));

    /** 月华木告示牌（墙挂）—— 没有自己的战利品表，掉落站立告示牌。 */
    public static final DeferredBlock<WallSignBlock> MOONLIGHT_WALL_SIGN = BLOCKS.register("moonlight_wall_sign",
            () -> new WallSignBlock(NMAWoodTypes.MOONLIGHT,
                    woodProps().forceSolidOn().noCollission().strength(1.0F).dropsLike(MOONLIGHT_SIGN.get())));

    /** 月华木悬挂告示牌（天花板）。方块实体沿用原版 {@code BlockEntityType.HANGING_SIGN}。 */
    public static final DeferredBlock<CeilingHangingSignBlock> MOONLIGHT_HANGING_SIGN = BLOCKS.register("moonlight_hanging_sign",
            () -> new CeilingHangingSignBlock(NMAWoodTypes.MOONLIGHT,
                    woodProps().forceSolidOn().noCollission().strength(1.0F)));

    /** 月华木悬挂告示牌（墙挂）—— 掉落天花板悬挂告示牌。 */
    public static final DeferredBlock<WallHangingSignBlock> MOONLIGHT_WALL_HANGING_SIGN = BLOCKS.register("moonlight_wall_hanging_sign",
            () -> new WallHangingSignBlock(NMAWoodTypes.MOONLIGHT,
                    woodProps().forceSolidOn().noCollission().strength(1.0F).dropsLike(MOONLIGHT_HANGING_SIGN.get())));

    /** 月华树叶 — the glowing canopy of the Moonforest. */
    public static final DeferredBlock<LeavesBlock> MOONLIGHT_LEAVES = BLOCKS.register("moonlight_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(0.2F)
                    .randomTicks()
                    .sound(SoundType.GRASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .lightLevel(state -> LEAVES_LIGHT)));

    /** 月华树苗 — grows into a Moonlight tree, and also handles 2x2 mega growth. */
    public static final DeferredBlock<MoonlightSaplingBlock> MOONLIGHT_SAPLING = BLOCKS.register("moonlight_sapling",
            () -> new MoonlightSaplingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .pushReaction(PushReaction.DESTROY)));

    /** 月之花 — the glowing flower of the Moonforest floor. */
    public static final DeferredBlock<MoonBloomBlock> MOON_BLOOM = BLOCKS.register("moon_bloom",
            () -> new MoonBloomBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .noCollission()
                    .instabreak()
                    .randomTicks()
                    .sound(SoundType.GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ)
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> 6)));

    /** 月尘萤瓶 — the placeable, 10-light-level jar caught with a glass bottle. */
    public static final DeferredBlock<MoondustFireflyJarBlock> MOONDUST_FIREFLY_JAR =
            BLOCKS.registerBlock("moondust_firefly_jar", MoondustFireflyJarBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(0.3F)
                            .sound(SoundType.GLASS)
                            .lightLevel(state -> 10)
                            .noOcclusion()
                            .instabreak()
                            .pushReaction(PushReaction.DESTROY));

    /** 温泉 — the hot spring fluid block that fills the pools of the 露天温泉 biome. */
    public static final DeferredBlock<LiquidBlock> HOT_SPRING = BLOCKS.register("hot_spring",
            () -> new LiquidBlock(NMAFluids.HOT_SPRING.get(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WATER)
                    .replaceable()
                    .noCollission()
                    .strength(100.0F)
                    .pushReaction(PushReaction.DESTROY)
                    .liquid()
                    .noLootTable()));

    /** 梦眠祭坛 — offer one 月明珠 to call the 梦眠月鹿 boss, at the cost of the altar itself. */
    public static final DeferredBlock<DreamsleepAltarBlock> DREAMSLEEP_ALTAR = BLOCKS.register("dreamsleep_altar",
            () -> new DreamsleepAltarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(3.5F, 9.0F)
                    .sound(SoundType.DEEPSLATE)
                    .lightLevel(state -> 7)
                    .noOcclusion()
                    .requiresCorrectToolForDrops()));

    /** 月灵石坛 — 把「月灵丹药」的服用次数还给你；赐福一次后永久失活。 */
    public static final DeferredBlock<MoonSpiritAltarBlock> MOON_SPIRIT_ALTAR = BLOCKS.register("moon_spirit_altar",
            () -> new MoonSpiritAltarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(4.0F, 12.0F)
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .lightLevel(state -> state.getValue(MoonSpiritAltarBlock.ACTIVE) ? 11 : 0)
                    .noOcclusion()
                    .requiresCorrectToolForDrops()));

    private NMABlocks() {
    }

    /**
     * 月华木建筑方块共用的基础属性：木质地图色、低音音符盒乐器、木质音效、可被岩浆点燃。
     * 各方块再按原版橡木的数值叠加 strength / noCollission / noOcclusion 等。
     */
    private static BlockBehaviour.Properties woodProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .instrument(NoteBlockInstrument.BASS)
                .sound(SoundType.WOOD)
                .ignitedByLava();
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
