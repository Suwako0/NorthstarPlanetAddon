package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.OrbitalSiloBlock;
import com.suwako.northstarplanetaddon.industry.block.PureMinerBlock;
import com.suwako.northstarplanetaddon.industry.block.RefuelingDockBlock;
import com.suwako.northstarplanetaddon.industry.block.RocketLoadingPlatformBlock;
import com.suwako.northstarplanetaddon.industry.block.ShuttleControllerBlock;
import com.suwako.northstarplanetaddon.industry.block.TitaniumCentrifugeBlock;
import com.suwako.northstarplanetaddon.industry.block.VacuumPumpBlock;
import com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线方块。 */
public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(IndustryModule.NAMESPACE);

    /**
     * 火箭加注接口：兼作停靠检测锚点与燃料缓存。整块为实心立方体，
     * 火箭以“绝对坐标着陆”落到接口正上方，因此它同时是一个着陆平台。
     */
    public static final DeferredBlock<RefuelingDockBlock> REFUELING_DOCK =
            BLOCKS.register("refueling_dock", () -> new RefuelingDockBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 8.0F)
                    .sound(SoundType.METAL)));

    /** 自动航线控制器：A↔B 航线的配置与状态显示入口。 */
    public static final DeferredBlock<ShuttleControllerBlock> SHUTTLE_CONTROLLER =
            BLOCKS.register("shuttle_controller", () -> new ShuttleControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F)
                    .sound(SoundType.METAL)));

    /**
     * 火箭装卸平台：紧贴自动航线控制器放置，自动绑定（一个控制器只绑一个）。
     * 卸货 / 装货模式在界面里切换；缓存 9 格，所有面都可接漏斗、溜槽或管道。
     */
    public static final DeferredBlock<RocketLoadingPlatformBlock> ROCKET_LOADING_PLATFORM =
            BLOCKS.register("rocket_loading_platform", () -> new RocketLoadingPlatformBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 8.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    // ================================================================== 真空线

    /** 真空装置（需求 2.1）：吸气口朝 FACING，动力从反面接入。 */
    public static final DeferredBlock<VacuumPumpBlock> VACUUM_PUMP =
            BLOCKS.register("vacuum_pump", () -> new VacuumPumpBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    /** 真空传感器：只读显示前方区域的真空状态。 */
    public static final DeferredBlock<VacuumSensorBlock> VACUUM_SENSOR =
            BLOCKS.register("vacuum_sensor", () -> new VacuumSensorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5F, 3.0F)
                    .sound(SoundType.METAL)));

    // ================================================================== 加工线

    /** 钛离心机（需求 3.3）：竖直两格，FACING = 输出侧。 */
    public static final DeferredBlock<TitaniumCentrifugeBlock> TITANIUM_CENTRIFUGE =
            BLOCKS.register("titanium_centrifuge", () -> new TitaniumCentrifugeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    /** 纯净集矿器（需求 3.1）：单体 1×1×1，动力从侧面接入。 */
    public static final DeferredBlock<PureMinerBlock> PURE_MINER =
            BLOCKS.register("pure_miner", () -> new PureMinerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.0F, 7.0F)
                    // 模型不是完整实心立方体（四条腿之间有透空），必须关闭遮挡面裁剪；
                    // 否则贴着墙/床放置时，机器朝向邻块的那一面会被整体剔除，露出后面的方块。
                    .noOcclusion()
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    /** 宇宙合金块（需求 3.2）：金属块，需要正确工具才掉落。 */
    public static final DeferredBlock<Block> COSMIC_ALLOY_BLOCK =
            BLOCKS.register("cosmic_alloy_block", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(5.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    // ================================================================== 轨道发射线

    /** 轨道发射井（1×1×1）：底部接轴、四侧啮合齿轮、顶面露天发射。 */
    public static final DeferredBlock<OrbitalSiloBlock> ORBITAL_SILO =
            BLOCKS.register("orbital_silo", () -> new OrbitalSiloBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.5F, 9.0F)
                    .sound(SoundType.METAL)
                    // 新模型是顶部开口的井体 + 内凹面板，非满立方体：关闭相邻面裁剪
                    .noOcclusion()
                    .requiresCorrectToolForDrops()));

    /** 轨道发射井井壁：与发射井同风格的井壁建材（已加入 #silo_casing 标签，可搭 3×3×3 井壁）。 */
    public static final DeferredBlock<Block> ORBITAL_SILO_WALL =
            BLOCKS.register("orbital_silo_wall", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(4.0F, 8.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    private ModBlocks() {
    }
}
