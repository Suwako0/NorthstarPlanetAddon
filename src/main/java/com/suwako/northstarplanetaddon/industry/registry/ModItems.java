package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线物品（目前只有方块物品）。 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IndustryModule.NAMESPACE);

    public static final DeferredItem<BlockItem> REFUELING_DOCK = ITEMS.registerSimpleBlockItem(ModBlocks.REFUELING_DOCK);
    public static final DeferredItem<BlockItem> SHUTTLE_CONTROLLER = ITEMS.registerSimpleBlockItem(ModBlocks.SHUTTLE_CONTROLLER);

    private ModItems() {
    }
}
