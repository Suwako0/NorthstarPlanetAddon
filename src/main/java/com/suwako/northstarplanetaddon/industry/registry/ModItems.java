package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.alloy.ModAlloyMaterials;
import com.suwako.northstarplanetaddon.industry.item.CosmicAlloyArmorItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillBitItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 工业线物品（方块物品 + 材料 + 钻头 + 宇宙合金护甲 / 工具）。 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(IndustryModule.NAMESPACE);

    // ================================================================== 方块物品
    public static final DeferredItem<BlockItem> REFUELING_DOCK = ITEMS.registerSimpleBlockItem(ModBlocks.REFUELING_DOCK);
    public static final DeferredItem<BlockItem> SHUTTLE_CONTROLLER = ITEMS.registerSimpleBlockItem(ModBlocks.SHUTTLE_CONTROLLER);
    public static final DeferredItem<BlockItem> ROCKET_LOADING_PLATFORM = ITEMS.registerSimpleBlockItem(ModBlocks.ROCKET_LOADING_PLATFORM);
    public static final DeferredItem<BlockItem> VACUUM_PUMP = ITEMS.registerSimpleBlockItem(ModBlocks.VACUUM_PUMP);
    public static final DeferredItem<BlockItem> VACUUM_SENSOR = ITEMS.registerSimpleBlockItem(ModBlocks.VACUUM_SENSOR);
    public static final DeferredItem<BlockItem> TITANIUM_CENTRIFUGE = ITEMS.registerSimpleBlockItem(ModBlocks.TITANIUM_CENTRIFUGE);
    public static final DeferredItem<BlockItem> PURE_MINER = ITEMS.registerSimpleBlockItem(ModBlocks.PURE_MINER);
    public static final DeferredItem<BlockItem> COSMIC_ALLOY_BLOCK = ITEMS.registerSimpleBlockItem(ModBlocks.COSMIC_ALLOY_BLOCK);

    // ================================================================== 材料
    /** 宇宙合金锭。 */
    public static final DeferredItem<Item> COSMIC_ALLOY_INGOT = simple("cosmic_alloy_ingot");
    /** 宇宙合金粒。 */
    public static final DeferredItem<Item> COSMIC_ALLOY_NUGGET = simple("cosmic_alloy_nugget");
    /** 月球硅质残渣：钛离心机的物品产物。 */
    public static final DeferredItem<Item> LUNAR_SILICATE_RESIDUE = simple("lunar_silicate_residue");

    // ================================================================== 钻头
    public static final DeferredItem<DrillBitItem> IRON_DRILL_BIT = ITEMS.register("iron_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.LOW, 500, new Item.Properties()));
    public static final DeferredItem<DrillBitItem> GOLD_DRILL_BIT = ITEMS.register("gold_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.HIGH, 200, new Item.Properties()));
    public static final DeferredItem<DrillBitItem> COSMIC_ALLOY_DRILL_BIT = ITEMS.register("cosmic_alloy_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.HIGH, 2500, new Item.Properties()));

    // ================================================================== 宇宙合金护甲（耐久 451/656/615/533）
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_HELMET = armor("cosmic_alloy_helmet",
            ArmorItem.Type.HELMET, 451);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_CHESTPLATE = armor("cosmic_alloy_chestplate",
            ArmorItem.Type.CHESTPLATE, 656);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_LEGGINGS = armor("cosmic_alloy_leggings",
            ArmorItem.Type.LEGGINGS, 615);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_BOOTS = armor("cosmic_alloy_boots",
            ArmorItem.Type.BOOTS, 533);

    // ================================================================== 宇宙合金工具
    /** 剑：显示伤害 9（1 + 4 + 等级加成 4），攻速 1.6。 */
    public static final DeferredItem<SwordItem> COSMIC_ALLOY_SWORD = ITEMS.register("cosmic_alloy_sword",
            () -> new SwordItem(ModAlloyMaterials.COSMIC_ALLOY_TIER, new Item.Properties()
                    .attributes(SwordItem.createAttributes(ModAlloyMaterials.COSMIC_ALLOY_TIER, 4, -2.4F))));

    /** 镐：显示伤害 7。 */
    public static final DeferredItem<PickaxeItem> COSMIC_ALLOY_PICKAXE = ITEMS.register("cosmic_alloy_pickaxe",
            () -> new PickaxeItem(ModAlloyMaterials.COSMIC_ALLOY_TIER, new Item.Properties()
                    .attributes(PickaxeItem.createAttributes(ModAlloyMaterials.COSMIC_ALLOY_TIER, 2.0F, -2.8F))));

    /** 斧：显示伤害 11。 */
    public static final DeferredItem<AxeItem> COSMIC_ALLOY_AXE = ITEMS.register("cosmic_alloy_axe",
            () -> new AxeItem(ModAlloyMaterials.COSMIC_ALLOY_TIER, new Item.Properties()
                    .attributes(AxeItem.createAttributes(ModAlloyMaterials.COSMIC_ALLOY_TIER, 6.0F, -3.0F))));

    /** 锹：显示伤害 7.5。 */
    public static final DeferredItem<ShovelItem> COSMIC_ALLOY_SHOVEL = ITEMS.register("cosmic_alloy_shovel",
            () -> new ShovelItem(ModAlloyMaterials.COSMIC_ALLOY_TIER, new Item.Properties()
                    .attributes(ShovelItem.createAttributes(ModAlloyMaterials.COSMIC_ALLOY_TIER, 2.5F, -3.0F))));

    /** 锄：显示伤害 2，攻速 4.0。 */
    public static final DeferredItem<HoeItem> COSMIC_ALLOY_HOE = ITEMS.register("cosmic_alloy_hoe",
            () -> new HoeItem(ModAlloyMaterials.COSMIC_ALLOY_TIER, new Item.Properties()
                    .attributes(HoeItem.createAttributes(ModAlloyMaterials.COSMIC_ALLOY_TIER, -3, 0.0F))));

    // ================================================================== 辅助
    private ModItems() {
    }

    private static DeferredItem<Item> simple(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    private static DeferredItem<ArmorItem> armor(String name, ArmorItem.Type type, int durability) {
        return ITEMS.register(name, () -> new CosmicAlloyArmorItem(ModAlloyMaterials.COSMIC_ALLOY, type,
                new Item.Properties().durability(durability)));
    }
}
