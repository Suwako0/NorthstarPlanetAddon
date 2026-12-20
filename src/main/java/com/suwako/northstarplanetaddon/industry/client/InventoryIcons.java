package com.suwako.northstarplanetaddon.industry.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

import java.util.List;

/** Keep Blockbench UV sheets and world transforms independent of inventory sprites. */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class InventoryIcons {
    private static final List<String> MODELS = List.of(
            "acidic_spear", "cloud_hook", "molten_core_sword", "orbital_designator",
            "orbital_flare_pod", "orbital_piercer_rod", "pressure_drill", "pressure_hammer",
            "starcore_cannon", "sulfur_flamethrower", "thunder_crossbow");

    private static ModelResourceLocation icon(String name) {
        return ModelResourceLocation.standalone(IndustryModule.id("item/gui/" + name));
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        MODELS.forEach(name -> event.register(icon(name)));
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (String name : MODELS) {
            BakedModel sprite = models.get(icon(name));
            if (sprite == null) continue;
            models.computeIfPresent(ModelResourceLocation.inventory(IndustryModule.id(name)),
                    (key, model) -> new BakedModelWrapper<BakedModel>(model) {
                        @Override
                        public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
                            return (context == ItemDisplayContext.GUI ? sprite : originalModel)
                                    .applyTransform(context, poses, leftHand);
                        }
                    });
        }
    }

    private InventoryIcons() {}
}
