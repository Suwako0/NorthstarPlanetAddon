package com.suwako.northstarplanetaddon.industry;

import com.simibubi.create.api.stress.BlockStressValues;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.blockentity.OrbitalSiloBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.PureMinerBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 通用侧装配：能力注册 + Create 应力登记。
 *
 * <p>加注接口的能力只暴露“输入”语义（{@code drain} 恒为空），这样机械动力管道能往接口输液，
 * 但外部管道抽不走正在等待转移的燃料。钛离心机的流体能力正好相反：只出不进。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class IndustryCommonSetup {

    private IndustryCommonSetup() {
    }

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        // ---------------------------------------------------------- 自动航线（既有）
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.REFUELING_DOCK.get(),
                (RefuelingDockBlockEntity be, Direction side) -> be.inputHandler());

        // 火箭装卸平台：9 格缓存，所有面都可进可出（安山/黄铜漏斗、漏斗、溜槽、管道都走这一条能力）。
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.ROCKET_LOADING_PLATFORM.get(),
                (com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity be,
                 Direction side) -> be.itemHandler(side));

        // ---------------------------------------------------------- 钛离心机：物品 + 流体（只输出）
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.TITANIUM_CENTRIFUGE.get(),
                (TitaniumCentrifugeBlockEntity be, Direction side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.TITANIUM_CENTRIFUGE.get(),
                (TitaniumCentrifugeBlockEntity be, Direction side) -> be.fluidHandler());

        // ---------------------------------------------------------- 纯净集矿器：物品（钻头槽 + 3 格缓存）
        // 机械动力臂兼容只靠这一条能力，不另写动力臂逻辑（PLAN §2.5）。
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.PURE_MINER.get(),
                (PureMinerBlockEntity be, Direction side) -> be.itemHandler());

        // ---------------------------------------------------------- 轨道发射井：物品（1 格弹头槽，只进不出）
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.ORBITAL_SILO.get(),
                (OrbitalSiloBlockEntity be, Direction side) -> be.itemHandler());
    }

    /**
     * Create 的应力影响登记。
     *
     * <p>数值来自 {@link IndustryConfig}（默认 8 / 16 / 32，<b>待确认</b>）：
     * 实际消耗 = impact × 转速，转速越快消耗越大。</p>
     */
    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            BlockStressValues.IMPACTS.register(ModBlocks.VACUUM_PUMP.get(),
                    () -> IndustryConfig.vacuumPumpStressImpact());
            BlockStressValues.IMPACTS.register(ModBlocks.TITANIUM_CENTRIFUGE.get(),
                    () -> IndustryConfig.centrifugeStressImpact());
            BlockStressValues.IMPACTS.register(ModBlocks.PURE_MINER.get(),
                    () -> IndustryConfig.minerStressImpact());
            BlockStressValues.IMPACTS.register(ModBlocks.ORBITAL_SILO.get(),
                    () -> IndustryConfig.orbitalSiloStressImpact());
        });
    }
}
