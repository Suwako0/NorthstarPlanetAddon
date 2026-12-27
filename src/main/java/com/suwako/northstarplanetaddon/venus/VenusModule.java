package com.suwako.northstarplanetaddon.venus;

import com.mojang.logging.LogUtils;
import com.suwako.northstarplanetaddon.venus.command.PhosphorosCommands;
import com.suwako.northstarplanetaddon.venus.compat.TaczCompat;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.event.CombatEvents;
import com.suwako.northstarplanetaddon.venus.event.PlayerEvents;
import com.suwako.northstarplanetaddon.venus.registry.ModArmorMaterials;
import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import com.suwako.northstarplanetaddon.venus.registry.ModComponents;
import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import com.suwako.northstarplanetaddon.venus.registry.ModFluids;
import com.suwako.northstarplanetaddon.venus.registry.ModSounds;
import com.suwako.northstarplanetaddon.venus.registry.ModTabs;
import com.suwako.northstarplanetaddon.venus.world.ModFeatures;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * 北极星金星附属（合并后的金星模块，原「机械动力：启明星 / Create: Phosphoros」）——
 * 云海维度、四套护甲、5 把武器、4 把工具、5 个群系、8 个结构与 3 个 Boss，
 * 以及「反枪械宪章」的弹道伤害管线。
 *
 * <p><b>气动 / 压力机器体系已按需求整体移除</b>（10 台机器方块与方块实体、气动网络、
 * 过热、`high_pressure` 配方类型、Create 与 Northstar 的机器桥接）。移除前的实现见
 * {@code .backup/industry-2026*}/ 与历史报告 {@code docs/VENUS-INDUSTRY-STATUS.md}。</p>
 *
 * <p>与 Create / TaCZ 的联动全部走注册名、标签与反射，<b>编译期不依赖它们</b>，
 * 因此本模块可以独立构建。</p>
 *
 * <p>合并进「北极星星球附属」后，本类不再是模组入口（入口是
 * {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon}），只由它调用
 * {@link #init(IEventBus, ModContainer)} 转交注册与配置。四个星球共享同一个注册命名空间
 * {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon#MODID}，模块之间用
 * {@link #MODULE} 区分创造模式标签页与语言键。「启明星」作为本模块的素材 / 装备品牌名保留
 * （启明星核、启明星战甲、启明星祭坛……）。</p>
 */
public final class VenusModule {

    /** 统一的注册命名空间（= 模组 ID）。 */
    public static final String NAMESPACE = com.suwako.northstarplanetaddon.NorthstarPlanetAddon.MODID;

    /** 本模块在统一命名空间里的前缀（创造模式标签页 ID、语言键用）。 */
    public static final String MODULE = "venus";

    public static final Logger LOGGER = LogUtils.getLogger();

    /** 云海维度 ID（数据包在 data/northstar_planet_addon/dimension/venus_clouds.json）。 */
    public static final ResourceLocation VENUS_CLOUDS = id("venus_clouds");

    private VenusModule() {
    }

    /** 由 {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon} 在模组构造期间调用一次。 */
    public static void init(IEventBus modBus, ModContainer container) {
        // ---------------------------------------------------------- 注册表
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModArmorMaterials.ARMOR_MATERIALS.register(modBus);
        ModComponents.DATA_COMPONENTS.register(modBus);
        ModEffects.MOB_EFFECTS.register(modBus);
        ModEntities.ENTITY_TYPES.register(modBus);
        ModSounds.SOUND_EVENTS.register(modBus);
        ModTabs.CREATIVE_MODE_TABS.register(modBus);
        ModFeatures.FEATURES.register(modBus);
        ModFluids.FLUID_TYPES.register(modBus);
        ModFluids.FLUIDS.register(modBus);
        com.suwako.northstarplanetaddon.venus.world.ModWorldgen.BIOME_SOURCES.register(modBus);

        // 生物属性：EntityAttributeCreationEvent 属于 mod bus
        modBus.addListener(ModEntities::registerAttributes);
        // 自然生成放置规则：RegisterSpawnPlacementsEvent 属于 mod bus
        modBus.addListener(VenusModule::registerSpawnPlacements);

        // ---------------------------------------------------------- 配置
        // 文件名带模块前缀，四个星球共用同一个 config/ 目录时不打架。
        container.registerConfig(ModConfig.Type.COMMON, PhosphorosConfig.SPEC,
                "northstar_planet_addon-venus-common.toml");

        // ---------------------------------------------------------- 游戏总线事件
        NeoForge.EVENT_BUS.register(CombatEvents.class);
        NeoForge.EVENT_BUS.register(PlayerEvents.class);
        // 高压钻 3×3 连锁（WP-6.2）：从右键瞬挖改成区块破坏事件监听
        NeoForge.EVENT_BUS.register(com.suwako.northstarplanetaddon.venus.event.PressureDrillEvents.class);
        NeoForge.EVENT_BUS.register(PhosphorosCommands.class);
        NeoForge.EVENT_BUS.addListener(TaczCompat::onServerStarted);
        // 技能特效分发层的服务端排程（多 tick 持续发射）
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.venus.fx.SkillFx::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.venus.fx.SkillFx::onServerStopped);
        // 硫酸季风状态机（WP-6.4）：替代在金星维度恒为 false 的原版天气
        NeoForge.EVENT_BUS.addListener(
                com.suwako.northstarplanetaddon.venus.world.AcidMonsoonManager::onServerTick);

        LOGGER.info("[venus] 北极星金星附属：护甲板 / 弱点 / 弹道伤害管线已装载（反枪械宪章 R1–R5）");
        LOGGER.info("[venus] 气动压力机器体系已移除：仅保留维度、群系、结构、护甲、武器、工具与 Boss");
    }

    /**
     * 自然生成放置规则（WP-6.1）。
     *
     * <p>本模块的生物都是自定义 {@code EntityType}，原版 {@code SpawnPlacements} 里没有它们的条目，
     * 不显式登记的话「放置类型 + 高度图」会落在默认值上，群系 {@code spawners} 里的权重形同虚设：
     * 悬浮生物（酸潮水母 / 云帆鳐 / 菌伞蛾 / 雷羽雏鸟）会被地面高度图判死，钻地生物（熔管蠕虫）
     * 会在半空刷出。这里按各自的活动方式一次性登记清楚。</p>
     */
    private static void registerSpawnPlacements(
            net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        var noRestrictions = net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS;
        var onGround = net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND;
        var motionBlocking = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        var operation = net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE;

        // ------- 悬浮 / 飞行：不受地面高度图限制
        // 酸潮水母有自己的生成条件（金星维度 + 开阔空气 + 下方 12 格内有落脚面），见 AcidJellyEntity#checkSpawnRules
        event.register(ModEntities.ACID_JELLY.get(), noRestrictions, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.AcidJellyEntity::checkSpawnRules, operation);
        // 云帆鳐是高空巡游生物：只在金星维度、地形之上至少 4 格、能看到天空的开阔空域生成。
        // 旧版这里传的是 (…) -> true，等于「任何空气方块都能刷」，云帆鳐会钻进云岛内部与洞穴。
        event.register(ModEntities.CLOUD_RAY.get(), noRestrictions, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.CloudRayEntity::checkSpawnRules, operation);
        // 菌伞蛾是夜行生物：金星维度 + 局部亮度 ≤7 + 12 格内有菌伞，见 MushroomMothEntity#checkSpawnRules。
        // 旧版是 (…) -> true，等于白天屋外也会刷，与「白天躲在菌伞下」的设定相反。
        event.register(ModEntities.MUSHROOM_MOTH.get(), noRestrictions, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.MushroomMothEntity::checkSpawnRules, operation);
        // 雷羽雏鸟是雷暴带的群居鸟：金星维度 + y 40~200 + 开阔空域（能看见天空），
        // 见 ThunderChickEntity#checkSpawnRules。
        // 旧版这里传的是 (…) -> true，等于「任何空气方块都能刷」，它会钻进地底洞穴与云岛内部。
        event.register(ModEntities.THUNDER_CHICK.get(), noRestrictions, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.ThunderChickEntity::checkSpawnRules, operation);

        // ------- 地面爬行 / 步行：沿用原版「脚下方块合法性」判定
        // 孢子行者有自己的生成条件（金星维度 + y 45~190 + 实心承托面 + 阴影里），见 SporeWalkerEntity#checkSpawnRules
        event.register(ModEntities.SPORE_WALKER.get(), onGround, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.SporeWalkerEntity::checkSpawnRules, operation);
        // 霜甲潜行者只刷在金属霜原高地（金星维度 + y≥40 + 实心承托面 + 暗度），见 FrostStalkerEntity#checkSpawnRules
        event.register(ModEntities.FROST_STALKER.get(), onGround, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.FrostStalkerEntity::checkSpawnRules, operation);
        // 熔管蠕虫只刷在熔管长廊（金星维度 + y -60~120 + 两格空气 + 实心承托面 + 亮度 ≤7），
        // 见 LavaWormEntity#checkSpawnRules。旧版挂的是 Mob::checkMobSpawnRules，
        // 等于任何暗处都能刷 —— 云岛、菌林、酸滩都会冒出来，与「熔管层伏击者」的设定相反。
        event.register(ModEntities.LAVA_WORM.get(), onGround, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity::checkSpawnRules, operation);
        // 黄铜执事是云港遗迹的守卫，主要来源是结构生成（CloudHarborFeature#spawnGuard）；
        // 登记放置规则是为了让云海群岛里能稀有地自然刷出站岗的执事
        // （金星维度 + y ≥150 + 两格空气 + 实心承托面 + 群系 cloud_archipelago），
        // 见 BrassDeaconEntity#checkSpawnRules。旧版完全没有登记放置规则，群系 spawners 里也没有它。
        event.register(ModEntities.BRASS_DEACON.get(), onGround, motionBlocking,
                com.suwako.northstarplanetaddon.venus.entity.BrassDeaconEntity::checkSpawnRules, operation);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }
}
