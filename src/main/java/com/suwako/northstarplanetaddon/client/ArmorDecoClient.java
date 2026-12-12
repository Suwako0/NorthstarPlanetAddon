package com.suwako.northstarplanetaddon.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.client.render.ArmorDecoLayer;
import com.suwako.northstarplanetaddon.industry.client.model.CosmicAlloyArmorModel;
import com.suwako.northstarplanetaddon.mars.client.model.MoltenCoreArmorModel;
import com.suwako.northstarplanetaddon.venus.client.model.CloudWalkerArmorModel;
import com.suwako.northstarplanetaddon.venus.client.model.PhosphorosArmorModel;
import com.suwako.northstarplanetaddon.venus.client.model.TubeHeavyArmorModel;
import com.suwako.northstarplanetaddon.venus.client.model.TungstenArmorModel;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 3D 盔甲装饰件的客户端接线：注册模型层 → 烤模型 → 给渲染器挂上 {@link ArmorDecoLayer}。
 *
 * <p>模型层名固定为 {@code northstar_planet_addon:<set>_armor}，贴图统一走
 * {@code textures/models/armor/<set>_armor.png}（128x128）。</p>
 *
 * <p><b>为什么不能再有 {@code layersAttached} 静态守卫</b>：{@code EntityRenderersEvent.AddLayers}
 * 在每次资源重载（F3+T / 换材质包）都会用<b>新的</b>渲染器实例重新触发一次。用一个静态布尔量
 * 记住“已经挂过了”，第二次开始就直接 return，新渲染器上就永远没有这一层 ——
 * 表现正是「按 F3+T 之后 3D 护甲全隐身」。</p>
 *
 * <p>挂载范围：玩家皮肤渲染器、盔甲架、以及所有父模型是 {@link HumanoidModel} 的人形生物
 * （僵尸 / 骷髅 / 村民 / 猪灵……），这样给盔甲架穿套装也能看到 3D 部件。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ArmorDecoClient {

    private static final ModelLayerLocation TUNGSTEN_LAYER = layer("tungsten_armor");
    private static final ModelLayerLocation CLOUD_WALKER_LAYER = layer("cloud_walker_armor");
    private static final ModelLayerLocation TUBE_HEAVY_LAYER = layer("tube_heavy_armor");
    private static final ModelLayerLocation PHOSPHOROS_LAYER = layer("phosphoros_armor");
    private static final ModelLayerLocation MOLTEN_CORE_LAYER = layer("molten_core_armor");
    private static final ModelLayerLocation SULFUR_BACKPACK_LAYER = layer("sulfur_backpack_armor");
    private static final ModelLayerLocation COSMIC_ALLOY_LAYER = layer("cosmic_alloy_armor");

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        CubeDeformation growth = new CubeDeformation(0.5F);
        event.registerLayerDefinition(TUNGSTEN_LAYER, () -> TungstenArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(CLOUD_WALKER_LAYER, () -> CloudWalkerArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(TUBE_HEAVY_LAYER, () -> TubeHeavyArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(PHOSPHOROS_LAYER, () -> PhosphorosArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(MOLTEN_CORE_LAYER, () -> MoltenCoreArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(SULFUR_BACKPACK_LAYER, () ->
                com.suwako.northstarplanetaddon.venus.client.model.SulfurBackpackArmorModel.createArmorLayer(growth));
        event.registerLayerDefinition(COSMIC_ALLOY_LAYER, () -> CosmicAlloyArmorModel.createArmorLayer(growth));
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        EntityModelSet models = event.getEntityModels();

        TungstenArmorModel tungsten = new TungstenArmorModel(models.bakeLayer(TUNGSTEN_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                ModItems.TUNGSTEN_HELMET.get(), ModItems.TUNGSTEN_CHESTPLATE.get(),
                ModItems.TUNGSTEN_LEGGINGS.get(), ModItems.TUNGSTEN_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, tungsten, "tungsten");
        }

        CloudWalkerArmorModel cloudWalker = new CloudWalkerArmorModel(models.bakeLayer(CLOUD_WALKER_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                ModItems.CLOUD_WALKER_HELMET.get(), ModItems.CLOUD_WALKER_CHESTPLATE.get(),
                ModItems.CLOUD_WALKER_LEGGINGS.get(), ModItems.CLOUD_WALKER_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, cloudWalker, "cloud_walker");
        }

        TubeHeavyArmorModel tubeHeavy = new TubeHeavyArmorModel(models.bakeLayer(TUBE_HEAVY_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                ModItems.TUBE_HEAVY_HELMET.get(), ModItems.TUBE_HEAVY_CHESTPLATE.get(),
                ModItems.TUBE_HEAVY_LEGGINGS.get(), ModItems.TUBE_HEAVY_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, tubeHeavy, "tube_heavy");
        }

        PhosphorosArmorModel phosphoros = new PhosphorosArmorModel(models.bakeLayer(PHOSPHOROS_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                ModItems.PHOSPHOROS_HELMET.get(), ModItems.PHOSPHOROS_CHESTPLATE.get(),
                ModItems.PHOSPHOROS_LEGGINGS.get(), ModItems.PHOSPHOROS_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, phosphoros, "phosphoros");
        }

        MoltenCoreArmorModel moltenCore = new MoltenCoreArmorModel(models.bakeLayer(MOLTEN_CORE_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                com.suwako.northstarplanetaddon.mars.registry.ModItems.MOLTEN_CORE_HELMET.get(),
                com.suwako.northstarplanetaddon.mars.registry.ModItems.MOLTEN_CORE_CHESTPLATE.get(),
                com.suwako.northstarplanetaddon.mars.registry.ModItems.MOLTEN_CORE_LEGGINGS.get(),
                com.suwako.northstarplanetaddon.mars.registry.ModItems.MOLTEN_CORE_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, moltenCore, "molten_core");
        }

        var sulfurBackpack = new com.suwako.northstarplanetaddon.venus.client.model.SulfurBackpackArmorModel(
                models.bakeLayer(SULFUR_BACKPACK_LAYER));
        ArmorDecoLayer.register(ModItems.SULFUR_BACKPACK.get(), sulfurBackpack, "sulfur_backpack");

        // 宇宙合金套：整套都是 3D 几何（原版 64x32 护甲层是全透明的），走 ArmorDecoLayer 渲染
        CosmicAlloyArmorModel cosmicAlloy = new CosmicAlloyArmorModel(models.bakeLayer(COSMIC_ALLOY_LAYER));
        for (var piece : new net.minecraft.world.item.Item[] {
                com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_HELMET.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_CHESTPLATE.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_LEGGINGS.get(),
                com.suwako.northstarplanetaddon.industry.registry.ModItems.COSMIC_ALLOY_BOOTS.get() }) {
            ArmorDecoLayer.register(piece, cosmicAlloy, "cosmic_alloy");
        }

        // 同一次事件里一个渲染器只挂一次：玩家渲染器同时出现在 skinMap 与 renderers 两张表里。
        Set<EntityRenderer<?>> attached = Collections.newSetFromMap(new IdentityHashMap<>());

        // 1) 玩家皮肤渲染器（两种皮肤模型各一个）。
        for (var skin : event.getSkins()) {
            attachIfHumanoid(attached, event.getSkin(skin));
        }

        // 2) 所有父模型是人形模型的实体渲染器：盔甲架 + 僵尸/骷髅/村民/猪灵等人形生物。
        for (EntityType<?> type : event.getEntityTypes()) {
            attachIfHumanoid(attached, rendererOf(event, type));
        }
    }

    /** 取某个实体类型的渲染器（泛型参数在事件里的写法比较绕，这里统一收敛成裸类型）。 */
    @SuppressWarnings("unchecked")
    @Nullable
    private static EntityRenderer<?> rendererOf(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        return event.getRenderer((EntityType<? extends Entity>) type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void attachIfHumanoid(Set<EntityRenderer<?>> attached, @Nullable EntityRenderer<?> renderer) {
        if (renderer == null || !attached.add(renderer)) {
            return;
        }
        if (!(renderer instanceof LivingEntityRenderer living)) {
            return;
        }
        if (!(living.getModel() instanceof HumanoidModel)) {
            return;
        }
        living.addLayer(new ArmorDecoLayer(living));
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(
                ResourceLocation.fromNamespaceAndPath(NorthstarPlanetAddon.MODID, name), "main");
    }

    private ArmorDecoClient() {
    }
}
