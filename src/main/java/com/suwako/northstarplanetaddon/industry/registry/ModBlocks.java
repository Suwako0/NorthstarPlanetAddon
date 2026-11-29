package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.RefuelingDockBlock;
import com.suwako.northstarplanetaddon.industry.block.ShuttleControllerBlock;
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

    private ModBlocks() {
    }
}
