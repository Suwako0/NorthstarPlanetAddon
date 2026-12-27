package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.alloy.ModAlloyMaterials;
import com.suwako.northstarplanetaddon.industry.item.CosmicAlloyArmorItem;
import com.suwako.northstarplanetaddon.industry.item.DimSoulItem;
import com.suwako.northstarplanetaddon.industry.item.OrbitalDesignatorItem;
import com.suwako.northstarplanetaddon.industry.item.OrbitalFlarePodItem;
import com.suwako.northstarplanetaddon.industry.item.OrbitalPiercerRodItem;
import com.suwako.northstarplanetaddon.industry.item.OrbitalSupportPayloadItem;
import com.suwako.northstarplanetaddon.industry.item.SoulItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillBitItem;
import com.suwako.northstarplanetaddon.industry.miner.DrillPoolTier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Rarity;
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
    public static final DeferredItem<BlockItem> ORBITAL_SILO = ITEMS.registerSimpleBlockItem(ModBlocks.ORBITAL_SILO);
    public static final DeferredItem<BlockItem> ORBITAL_SILO_WALL = ITEMS.registerSimpleBlockItem(ModBlocks.ORBITAL_SILO_WALL);

    // ================================================================== 材料
    /** 宇宙合金锭。 */
    public static final DeferredItem<Item> COSMIC_ALLOY_INGOT = simple("cosmic_alloy_ingot");
    /** 宇宙合金粒。 */
    public static final DeferredItem<Item> COSMIC_ALLOY_NUGGET = simple("cosmic_alloy_nugget");
    /** 月球硅质残渣：钛离心机的物品产物。 */
    public static final DeferredItem<Item> LUNAR_SILICATE_RESIDUE = simple("lunar_silicate_residue");

    // ================================================================== 轨道发射系统
    /** 轨道穿甲弹头（唯一高门槛轨道空投弹药）。 */
    public static final DeferredItem<OrbitalPiercerRodItem> ORBITAL_PIERCER_ROD = ITEMS.register("orbital_piercer_rod",
            OrbitalPiercerRodItem::new);
    /** 轨道照明弹（高空伞降照明 + 范围标敌的战术支援载荷）。 */
    public static final DeferredItem<OrbitalFlarePodItem> ORBITAL_FLARE_POD = ITEMS.register("orbital_flare_pod",
            OrbitalFlarePodItem::new);
    /** 轨道集束温压弹（半空分裂大范围清场）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_CLUSTER_MISSILE = ITEMS.register(
            "orbital_cluster_missile", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.RARE,
                    "tooltip.northstar_planet_addon.orbital_cluster_missile"));
    /** 轨道应急庇护舱（天降有氧/抗风暴/抗酸雨回血穹顶）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_SHELTER_POD = ITEMS.register(
            "orbital_shelter_pod", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.UNCOMMON,
                    "tooltip.northstar_planet_addon.orbital_shelter_pod"));
    /** 轨道补给空投舱（跨星物资快递空投箱）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_SUPPLY_POD = ITEMS.register(
            "orbital_supply_pod", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.UNCOMMON,
                    "tooltip.northstar_planet_addon.orbital_supply_pod"));
    /** 轨道气象干预弹（高空播云驱散沙尘暴/太阳风暴/酸雨）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_WEATHER_ROD = ITEMS.register(
            "orbital_weather_rod", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.UNCOMMON,
                    "tooltip.northstar_planet_addon.orbital_weather_rod"));
    /** 轨道声呐勘探柱（声呐脉冲标示附近遗迹/矿脉）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_SCANNER_POD = ITEMS.register(
            "orbital_scanner_pod", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.UNCOMMON,
                    "tooltip.northstar_planet_addon.orbital_scanner_pod"));
    /** 轨道哨戒机枪（空投落地、自动索敌、有限弹链清场）。 */
    public static final DeferredItem<OrbitalSupportPayloadItem> ORBITAL_SENTRY_GUN = ITEMS.register(
            "orbital_sentry_gun", () -> new OrbitalSupportPayloadItem(
                    net.minecraft.world.item.Rarity.RARE,
                    "tooltip.northstar_planet_addon.orbital_sentry_gun"));
    /** 轨道定位信标（呼叫轨道穿甲弹头空投）。 */
    public static final DeferredItem<OrbitalDesignatorItem> ORBITAL_DESIGNATOR = ITEMS.register("orbital_designator",
            OrbitalDesignatorItem::new);

    // ================================================================== 钻头
    public static final DeferredItem<DrillBitItem> IRON_DRILL_BIT = ITEMS.register("iron_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.LOW, 500, new Item.Properties()));
    public static final DeferredItem<DrillBitItem> GOLD_DRILL_BIT = ITEMS.register("gold_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.HIGH, 200, new Item.Properties()));
    public static final DeferredItem<DrillBitItem> COSMIC_ALLOY_DRILL_BIT = ITEMS.register("cosmic_alloy_drill_bit",
            () -> new DrillBitItem(DrillPoolTier.HIGH, 3750, new Item.Properties()));

    // ================================================================== 宇宙合金护甲（耐久 677/984/923/800）
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_HELMET = armor("cosmic_alloy_helmet",
            ArmorItem.Type.HELMET, 677);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_CHESTPLATE = armor("cosmic_alloy_chestplate",
            ArmorItem.Type.CHESTPLATE, 984);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_LEGGINGS = armor("cosmic_alloy_leggings",
            ArmorItem.Type.LEGGINGS, 923);
    public static final DeferredItem<ArmorItem> COSMIC_ALLOY_BOOTS = armor("cosmic_alloy_boots",
            ArmorItem.Type.BOOTS, 800);

    // ================================================================== 魂灵（镶嵌进宇宙合金装备的魂灵插槽）
    /** 梦眠月鹿 → 眠月魂灵。 */
    public static final DeferredItem<SoulItem> SLEEPING_MOON_SOUL = soul("sleeping_moon_soul",
            "entity.northstar_planet_addon.lunar_deer",
            "tooltip.northstar_planet_addon.soul.effect.sleeping_moon");
    /** 墨丘利 → 信使魂灵。 */
    public static final DeferredItem<SoulItem> MESSENGER_SOUL = soul("messenger_soul",
            "entity.northstar_planet_addon.mercurius",
            "tooltip.northstar_planet_addon.soul.effect.messenger");
    /** 雅努斯 → 双面魂灵。 */
    public static final DeferredItem<SoulItem> DUALITY_SOUL = soul("duality_soul",
            "entity.northstar_planet_addon.janus",
            "tooltip.northstar_planet_addon.soul.effect.duality");
    /** 熔核巨像·阿瑞斯 → 熔核魂灵。 */
    public static final DeferredItem<SoulItem> MOLTEN_CORE_SOUL = soul("molten_core_soul",
            "entity.northstar_planet_addon.ares",
            "tooltip.northstar_planet_addon.soul.effect.molten_core");
    /** 涅斐勒，云鲸 → 云鲸魂灵。 */
    public static final DeferredItem<SoulItem> CLOUD_WHALE_SOUL = soul("cloud_whale_soul",
            "entity.northstar_planet_addon.nephele",
            "tooltip.northstar_planet_addon.soul.effect.cloud_whale");
    /** 赫菲斯托斯巨像 → 炉心魂灵。 */
    public static final DeferredItem<SoulItem> FORGE_HEART_SOUL = soul("forge_heart_soul",
            "entity.northstar_planet_addon.hephaestus",
            "tooltip.northstar_planet_addon.soul.effect.forge_heart");
    /** 阿佛洛狄忒，硫之女王 → 硫火魂灵。 */
    public static final DeferredItem<SoulItem> SULFUR_FLAME_SOUL = soul("sulfur_flame_soul",
            "entity.northstar_planet_addon.aphrodite",
            "tooltip.northstar_planet_addon.soul.effect.sulfur_flame");

    // ================================================================== 黯淡的魂灵（BOSS 掉落，经注液器注入月华萃取液觉醒）
    /** 梦眠月鹿 → 黯淡的眠月魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_SLEEPING_MOON_SOUL = dimSoul("dim_sleeping_moon_soul",
            "entity.northstar_planet_addon.lunar_deer", SLEEPING_MOON_SOUL);
    /** 墨丘利 → 黯淡的信使魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_MESSENGER_SOUL = dimSoul("dim_messenger_soul",
            "entity.northstar_planet_addon.mercurius", MESSENGER_SOUL);
    /** 雅努斯 → 黯淡的双面魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_DUALITY_SOUL = dimSoul("dim_duality_soul",
            "entity.northstar_planet_addon.janus", DUALITY_SOUL);
    /** 熔核巨像·阿瑞斯 → 黯淡的熔核魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_MOLTEN_CORE_SOUL = dimSoul("dim_molten_core_soul",
            "entity.northstar_planet_addon.ares", MOLTEN_CORE_SOUL);
    /** 涅斐勒，云鲸 → 黯淡的云鲸魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_CLOUD_WHALE_SOUL = dimSoul("dim_cloud_whale_soul",
            "entity.northstar_planet_addon.nephele", CLOUD_WHALE_SOUL);
    /** 赫菲斯托斯巨像 → 黯淡的炉心魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_FORGE_HEART_SOUL = dimSoul("dim_forge_heart_soul",
            "entity.northstar_planet_addon.hephaestus", FORGE_HEART_SOUL);
    /** 阿佛洛狄忒，硫之女王 → 黯淡的硫火魂灵。 */
    public static final DeferredItem<DimSoulItem> DIM_SULFUR_FLAME_SOUL = dimSoul("dim_sulfur_flame_soul",
            "entity.northstar_planet_addon.aphrodite", SULFUR_FLAME_SOUL);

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

    private static DeferredItem<SoulItem> soul(String name, String bossTranslationKey) {
        return ITEMS.register(name, () -> new SoulItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), bossTranslationKey));
    }

    private static DeferredItem<SoulItem> soul(String name, String bossTranslationKey,
                                               String effectTranslationKey) {
        return ITEMS.register(name, () -> new SoulItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), bossTranslationKey,
                effectTranslationKey));
    }

    private static DeferredItem<DimSoulItem> dimSoul(String name, String bossTranslationKey,
                                                     DeferredItem<SoulItem> awakenedSoul) {
        return ITEMS.register(name, () -> new DimSoulItem(
                new Item.Properties().stacksTo(1).rarity(Rarity.RARE), bossTranslationKey,
                awakenedSoul));
    }
}
