package com.suwako.northstarplanetaddon.venus.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import com.suwako.northstarplanetaddon.venus.client.model.NepheleModel;
import com.suwako.northstarplanetaddon.venus.client.renderer.AcidJellyRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.AphroditeRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.BrassDeaconRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.CloudRayRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.FrostStalkerRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.HephaestusRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.LavaWormRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.MushroomMothRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.NepheleRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.SporeWalkerRenderer;
import com.suwako.northstarplanetaddon.venus.client.renderer.ThunderChickRenderer;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 客户端渲染器与模型层注册（mod bus，仅客户端）。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        // 涅斐勒 / 阿佛洛狄忒 / 酸潮水母 / 云帆鳐都已改为 GeckoLib 模型
        // （nephele / aphrodite / acid_jelly / cloud_ray .geo.json），不再注册 LayerDefinition。
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.NEPHELE.get(), NepheleRenderer::new);
        event.registerEntityRenderer(ModEntities.HEPHAESTUS.get(), HephaestusRenderer::new);
        event.registerEntityRenderer(ModEntities.APHRODITE.get(), AphroditeRenderer::new);
        event.registerEntityRenderer(ModEntities.CLOUD_RAY.get(), CloudRayRenderer::new);
        event.registerEntityRenderer(ModEntities.ACID_JELLY.get(), AcidJellyRenderer::new);
        event.registerEntityRenderer(ModEntities.SPORE_WALKER.get(), SporeWalkerRenderer::new);
        // 菌伞蛾：正式 GeckoLib 模型（22 骨 / 104 立方体 / 256×256 贴图），不再复用原版蜜蜂
        event.registerEntityRenderer(ModEntities.MUSHROOM_MOTH.get(), MushroomMothRenderer::new);
        // 霜甲潜行者：正式 GeckoLib 模型（35 骨 / 135 方块 / 256×256 贴图 + 甲缝发光层），不再复用原版蜘蛛
        event.registerEntityRenderer(ModEntities.FROST_STALKER.get(), FrostStalkerRenderer::new);
        // 雷羽雏鸟：正式 GeckoLib 模型（圆胖小鸟 + 尾后三根长雷羽），不再复用原版蝙蝠渲染器
        event.registerEntityRenderer(ModEntities.THUNDER_CHICK.get(), ThunderChickRenderer::new);
        // 熔管蠕虫：正式 GeckoLib 模型（9 节骨链 / 92 方块 / 128×128 贴图 + 体节缝发光层），不再复用原版蠹虫
        event.registerEntityRenderer(ModEntities.LAVA_WORM.get(), LavaWormRenderer::new);
        // 黄铜执事：正式 GeckoLib 模型（23 骨 / 141 方块 / 256×256 贴图，右手挂压力锤、后腰上弦曲柄），
        // 不再复用原版卫道士渲染器
        event.registerEntityRenderer(ModEntities.BRASS_DEACON.get(), BrassDeaconRenderer::new);
        // 投掷的酸蚀矛：直接用物品模型渲染（缩小到约 1.2 格，免得飞出去像根电线杆）
        event.registerEntityRenderer(ModEntities.THROWN_ACID_SPEAR.get(),
                context -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(context, 0.5F, false));
        // 水母吐出的酸囊：同样用物品模型（acid_sac）
        event.registerEntityRenderer(ModEntities.ACID_GLOB.get(),
                context -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(context, 0.7F, true));
    }

    private ClientSetup() {
    }
}
