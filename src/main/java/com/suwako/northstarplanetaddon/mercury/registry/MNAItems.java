package com.suwako.northstarplanetaddon.mercury.registry;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.item.CoolantBombItem;
import com.suwako.northstarplanetaddon.mercury.item.ReflectionMirrorItem;
import com.suwako.northstarplanetaddon.mercury.item.TungstenAnchorPinItem;
import com.suwako.northstarplanetaddon.mercury.world.SunbathManager;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every item added by the mod, including the block items of {@link MNABlocks}. */
public final class MNAItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MercuryModule.NAMESPACE);

    /**
     * 太阳鱼片与原版生鱼 / 生鲑鱼（{@code Foods.COD} / {@code Foods.SALMON}）完全一致：
     * 回复 2 点饥饿值，饱和度系数 0.1。
     */
    private static final FoodProperties SUNFISH_SLICE_FOOD = new FoodProperties.Builder()
            .nutrition(2)
            .saturationModifier(0.1F)
            .build();

    /**
     * 太阳鱼果烩：回复 5 点饥饿值（2.5 个鸡腿），饱和度加成 0.6，食用后获得 2 分钟沐浴阳光。
     * <p>
     * 设为 {@code alwaysEdible}，让饱食时也能吃下它来取得效果。效果实例走 supplier，
     * 每次食用都新建一个（{@code MobEffectInstance} 的时长是会递减的可变对象），
     * 同时也避免物品注册时就已经去解析尚未绑定的效果 Holder。
     */
    private static final FoodProperties SUNFISH_JAM_FOOD = new FoodProperties.Builder()
            .nutrition(5)
            .saturationModifier(0.6F)
            .alwaysEdible()
            .effect(() -> SunbathManager.foodEffect(), 1.0F)
            .build();

    /** 水星沙的物品形态；创造模式物品栏里的图标也是它。 */
    public static final DeferredItem<BlockItem> MERCURY_SAND =
            ITEMS.registerSimpleBlockItem("mercury_sand", MNABlocks.MERCURY_SAND);

    /** 太阳鱼片：可食用，击杀太阳鱼 / 炽烈太阳鱼的掉落物，也是太阳鱼果烩的原料。 */
    public static final DeferredItem<Item> SUNFISH_SLICE = ITEMS.registerItem(
            "sunfish_slice",
            properties -> new Item(properties.food(SUNFISH_SLICE_FOOD)),
            new Item.Properties());

    /** 太阳鱼果烩：1 个太阳鱼片 + 2 个发光浆果合成的食物，食用后获得 2 分钟沐浴阳光。 */
    public static final DeferredItem<Item> SUNFISH_JAM = ITEMS.registerItem(
            "sunfish_jam",
            properties -> new Item(properties.food(SUNFISH_JAM_FOOD)),
            new Item.Properties());

    /** 太阳鱼刷怪蛋。 */
    public static final DeferredItem<DeferredSpawnEggItem> SUNFISH_SPAWN_EGG = ITEMS.registerItem(
            "sunfish_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.SUNFISH, 0xFFC24A, 0xFFF3C4, properties),
            new Item.Properties());

    /** 炽烈太阳鱼刷怪蛋。 */
    public static final DeferredItem<DeferredSpawnEggItem> BLAZING_SUNFISH_SPAWN_EGG = ITEMS.registerItem(
            "blazing_sunfish_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.BLAZING_SUNFISH, 0xB32D0C, 0xFFE066, properties),
            new Item.Properties());

    /**
     * 焦壳片 — 焦壳蜥背甲脱落下来的一整块烤裂玄武岩，带着冷却的橙色缝口。
     * 目前是材料：耐酸/防腐蚀涂层的替代原料（见小怪图鉴 §6）。
     */
    public static final DeferredItem<Item> SCORCH_SHELL_PLATE = ITEMS.registerSimpleItem(
            "scorch_shell_plate", new Item.Properties());

    /** 焦壳蜥刷怪蛋：焦黑底 + 熔缝橙。 */
    public static final DeferredItem<DeferredSpawnEggItem> SCORCH_SKINK_SPAWN_EGG = ITEMS.registerItem(
            "scorch_skink_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.SCORCH_SKINK, 0x3B2E26, 0xFF7A2A, properties),
            new Item.Properties());

    /**
     * 石螂颚 鈥?the two hooked mandibles of a Sand Mantis, still packed with riverbed sand.
     * Material: the titanium centrifuge takes it as a secondary input (see the bestiary, section 6).
     */
    public static final DeferredItem<Item> SAND_MANTIS_JAW = ITEMS.registerSimpleItem(
            "sand_mantis_jaw", new Item.Properties());

    /** 伏沙石螂刷怪蛋：砂岩壳色 + 黑曜石眼点。 */
    public static final DeferredItem<DeferredSpawnEggItem> SAND_MANTIS_SPAWN_EGG = ITEMS.registerItem(
            "sand_mantis_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.SAND_MANTIS, 0xC9BCA5, 0x1B1B22, properties),
            new Item.Properties());

    // ================================================================== 水星 Boss：召唤钥匙
    /** 信使之铃（设计案 3.6）：在晨昏线祭坛右键召唤墨丘利。 */
    public static final DeferredItem<Item> MESSENGER_BELL = ITEMS.registerItem(
            "messenger_bell", Item::new, new Item.Properties().stacksTo(1));

    /** 双面钥匙（设计案 4.6）：在双面神殿中央祭坛右键召唤雅努斯。 */
    public static final DeferredItem<Item> JANUS_KEY = ITEMS.registerItem(
            "janus_key", Item::new, new Item.Properties().stacksTo(1));

    // ================================================================== 水星 Boss：掉落物
    /** 信使之核 —— 墨丘利的核心掉落（100%）。 */
    public static final DeferredItem<Item> CADUCEUS_CORE = ITEMS.registerItem(
            "caduceus_core", Item::new, new Item.Properties());

    /** 信使之羽 —— 墨丘利掉落 2～4 个（100%）。 */
    public static final DeferredItem<Item> MESSENGER_FEATHER = ITEMS.registerItem(
            "messenger_feather", Item::new, new Item.Properties());

    /** 双面面具 —— 雅努斯核心掉落（100%）。 */
    public static final DeferredItem<Item> JANUS_MASK = ITEMS.registerItem(
            "janus_mask", Item::new, new Item.Properties());

    /** 双面铭文 —— 雅努斯召唤物的关键材料，只从双面神殿宝箱产出。 */
    public static final DeferredItem<Item> JANUS_INSCRIPTION = ITEMS.registerItem(
            "janus_inscription", Item::new, new Item.Properties());

    /** 日冕鳞片 —— 雅努斯（60%）与灼阳鱼王（100%）的掉落。 */
    public static final DeferredItem<Item> CORONA_SCALE = ITEMS.registerItem(
            "corona_scale", Item::new, new Item.Properties());

    // ================================================================== 水星 Boss：工业战斗道具
    /** 钨锚钉：放置方块（同时最多 8 枚），墨丘利撞上即硬直。 */
    public static final DeferredItem<TungstenAnchorPinItem> TUNGSTEN_ANCHOR_PIN =
            ITEMS.registerItem("tungsten_anchor_pin",
                    properties -> new TungstenAnchorPinItem(MNABlocks.TUNGSTEN_ANCHOR_PIN.get(), properties),
                    new Item.Properties());

    /** 钨加热板：放置方块，点火后工作 30 秒。 */
    public static final DeferredItem<BlockItem> TUNGSTEN_HEATER_PLATE =
            ITEMS.registerSimpleBlockItem("tungsten_heater_plate", MNABlocks.TUNGSTEN_HEATER_PLATE);

    /** 液氧冷却弹：投掷物，落点生成液氧霜（冷源 20 秒）。 */
    public static final DeferredItem<CoolantBombItem> LIQUID_OXYGEN_BOMB =
            ITEMS.registerItem("liquid_oxygen_bomb", CoolantBombItem::new, new Item.Properties());

    /** 反射镜：白天手持对准灼阳鱼王，打断风暴庇护 + 破防 8 秒。 */
    public static final DeferredItem<ReflectionMirrorItem> REFLECTION_MIRROR =
            ITEMS.registerItem("reflection_mirror",
                    properties -> new ReflectionMirrorItem(properties.stacksTo(1)),
                    new Item.Properties());

    // ================================================================== 水星 Boss：场地 / 祭坛方块物品
    public static final DeferredItem<BlockItem> MERCURIUS_ALTAR =
            ITEMS.registerSimpleBlockItem("mercurius_altar", MNABlocks.MERCURIUS_ALTAR);

    public static final DeferredItem<BlockItem> JANUS_ALTAR =
            ITEMS.registerSimpleBlockItem("janus_altar", MNABlocks.JANUS_ALTAR);

    public static final DeferredItem<BlockItem> MESSENGER_ARENA_TILE =
            ITEMS.registerSimpleBlockItem("messenger_arena_tile", MNABlocks.MESSENGER_ARENA_TILE);

    public static final DeferredItem<BlockItem> JANUS_TEMPLE_BRICK =
            ITEMS.registerSimpleBlockItem("janus_temple_brick", MNABlocks.JANUS_TEMPLE_BRICK);

    // ================================================================== 水星 Boss：刷怪蛋
    public static final DeferredItem<DeferredSpawnEggItem> MERCURIUS_SPAWN_EGG = ITEMS.registerItem(
            "mercurius_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.MERCURIUS, 0xC9A227, 0xFFF1B8, properties),
            new Item.Properties());

    public static final DeferredItem<DeferredSpawnEggItem> JANUS_SPAWN_EGG = ITEMS.registerItem(
            "janus_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.JANUS, 0xE08A3C, 0x8FB6E8, properties),
            new Item.Properties());

    public static final DeferredItem<DeferredSpawnEggItem> BLAZING_SUNFISH_KING_SPAWN_EGG = ITEMS.registerItem(
            "blazing_sunfish_king_spawn_egg",
            properties -> new DeferredSpawnEggItem(MNAEntityTypes.BLAZING_SUNFISH_KING, 0xB32D0C, 0xFFE066, properties),
            new Item.Properties());

    private MNAItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
