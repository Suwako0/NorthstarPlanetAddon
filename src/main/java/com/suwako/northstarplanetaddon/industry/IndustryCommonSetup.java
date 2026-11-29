package com.suwako.northstarplanetaddon.industry;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 通用侧装配：给加注接口挂上 NeoForge 流体能力。
 *
 * <p>能力只暴露“输入”语义（{@code drain} 恒为空），这样机械动力管道能往接口输液，
 * 但外部管道抽不走正在等待转移的燃料。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class IndustryCommonSetup {

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.REFUELING_DOCK.get(),
                (RefuelingDockBlockEntity be, net.minecraft.core.Direction side) -> be.inputHandler());
    }

    private IndustryCommonSetup() {
    }
}
