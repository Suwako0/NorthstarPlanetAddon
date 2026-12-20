package com.suwako.northstarplanetaddon.industry.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.client.ponder.IndustryPonderPlugin;
import com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPiercerRenderer;
import com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalSiloRenderer;
import com.suwako.northstarplanetaddon.industry.client.renderer.PureMinerRenderer;
import com.suwako.northstarplanetaddon.industry.client.renderer.TitaniumCentrifugeRenderer;
import com.suwako.northstarplanetaddon.industry.client.renderer.VacuumPumpRenderer;
import com.suwako.northstarplanetaddon.industry.client.screen.PureMinerScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.RefuelingDockScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.RocketLoadingPlatformScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.ShuttleControllerScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.SoulSlotScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.TitaniumCentrifugeScreen;
import com.suwako.northstarplanetaddon.industry.client.screen.VacuumPumpScreen;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModMenus;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * 客户端装配（只在物理客户端加载）。
 *
 * <p>Dedicated Server 永远加载不到这个类：注解的 {@code value = Dist.CLIENT} 让 NeoForge
 * 在服务端跳过整个类，因此不会出现「服务端加载 Screen/渲染类」的崩溃。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class IndustryClientSetup {

    private IndustryClientSetup() {
    }

    /**
     * Ponder（思索）插件登记。
     *
     * <p>与 Northstar / Create 一样在 {@code FMLClientSetupEvent} 里调用
     * {@code PonderIndex.addPlugin}：Ponder 会在之后统一收集插件并编译场景，
     * 因此这里只是“报名”，不需要担心场景文件还没加载。</p>
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        PonderIndex.addPlugin(new IndustryPonderPlugin());
    }

    /**
     * 把「只会被 BER 渲染」的模型登记给模型烘焙器。
     *
     * <p>Minecraft 默认只烘焙被 blockstate / item model 引用到的模型。纯净集矿器拆出来的
     * {@code pure_miner_drill} 只给方块实体渲染器用，不在这里登记的话
     * {@code ModelManager#getModel} 只会拿到 missing 模型（钻头会变成奇怪的占位方块）。</p>
     */
    @SubscribeEvent
    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        event.register(PureMinerRenderer.DRILL_MODEL);
        event.register(VacuumPumpRenderer.ROTOR_MODEL);
        event.register(TitaniumCentrifugeRenderer.ROTOR_MODEL);
        event.register(OrbitalSiloRenderer.ROTOR_MODEL);
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.REFUELING_DOCK.get(), RefuelingDockScreen::new);
        event.register(ModMenus.SHUTTLE_CONTROLLER.get(), ShuttleControllerScreen::new);
        event.register(ModMenus.ROCKET_LOADING_PLATFORM.get(), RocketLoadingPlatformScreen::new);
        event.register(ModMenus.VACUUM_PUMP.get(), VacuumPumpScreen::new);
        event.register(ModMenus.TITANIUM_CENTRIFUGE.get(), TitaniumCentrifugeScreen::new);
        event.register(ModMenus.PURE_MINER.get(), PureMinerScreen::new);
        event.register(ModMenus.SOUL_SLOT.get(), SoulSlotScreen::new);
    }

    /** 月华萃取液的贴图（still + flowing 各一张）：不注册就会退化成水的外观。 */
    @SubscribeEvent
    public static void onRegisterClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
            private static final net.minecraft.resources.ResourceLocation STILL =
                    com.suwako.northstarplanetaddon.industry.IndustryModule.id("block/lunar_extract_still");
            private static final net.minecraft.resources.ResourceLocation FLOWING =
                    com.suwako.northstarplanetaddon.industry.IndustryModule.id("block/lunar_extract_flow");

            @Override
            public net.minecraft.resources.ResourceLocation getStillTexture() {
                return STILL;
            }

            @Override
            public net.minecraft.resources.ResourceLocation getFlowingTexture() {
                return FLOWING;
            }
        }, com.suwako.northstarplanetaddon.industry.registry.ModFluidTypes.LUNAR_EXTRACT.get());
    }
    /** 三台机器的转子 / 钻头动画：原生 BlockEntityRenderer（不碰 Flywheel）。 */
    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.VACUUM_PUMP.get(), VacuumPumpRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TITANIUM_CENTRIFUGE.get(), TitaniumCentrifugeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PURE_MINER.get(), PureMinerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ORBITAL_SILO.get(), OrbitalSiloRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_PIERCER.get(), OrbitalPiercerRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_FLARE.get(), com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalFlareRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_CLUSTER_MISSILE.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPayloadDropRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_SHELTER_POD.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPayloadDropRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_SUPPLY_POD.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPayloadDropRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_WEATHER_ROD.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPayloadDropRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_SCANNER_POD.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalPayloadDropRenderer::new);
        event.registerEntityRenderer(ModEntities.ORBITAL_SENTRY_GUN.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.OrbitalSentryGunRenderer::new);
        event.registerEntityRenderer(ModEntities.SULFUR_CLONE.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.SulfurCloneRenderer::new);
        event.registerEntityRenderer(ModEntities.MESSENGER_SHIELD.get(),
                com.suwako.northstarplanetaddon.industry.client.renderer.MessengerShieldRenderer::new);
    }
}
