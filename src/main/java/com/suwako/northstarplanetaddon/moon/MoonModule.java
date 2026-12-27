package com.suwako.northstarplanetaddon.moon;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.moon.entity.MoondustFireflyEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonRabbitEntity;
import com.suwako.northstarplanetaddon.moon.entity.MoonShellCrabEntity;
import com.suwako.northstarplanetaddon.moon.registry.NMABlocks;
import com.suwako.northstarplanetaddon.moon.registry.NMAAttachments;
import com.suwako.northstarplanetaddon.moon.registry.NMABlockEntities;
import com.suwako.northstarplanetaddon.moon.registry.NMAEntityTypes;
import com.suwako.northstarplanetaddon.moon.registry.NMAFeatures;
import com.suwako.northstarplanetaddon.moon.registry.NMAFluids;
import com.suwako.northstarplanetaddon.moon.registry.NMAFluidTypes;
import com.suwako.northstarplanetaddon.moon.registry.NMAItems;
import com.suwako.northstarplanetaddon.moon.registry.NMASounds;
import com.suwako.northstarplanetaddon.moon.registry.NMAWoodTypes;
import com.suwako.northstarplanetaddon.moon.world.MoondustFireflyJarLightHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/**
 * 北极星月球附属（合并后的月球模块）—— 给 Create: Northstar - Redux 的月球加月兔、月壳蟹、月鹿、
 * 月林 / 露天温泉两个群系、梦眠草家族与温泉流体。
 *
 * <p>合并进「北极星星球附属」后，本类不再是模组入口（入口是
 * {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon}），只由它调用
 * {@link #init(IEventBus)}。四个星球共享同一个注册命名空间 {@link NorthstarPlanetAddon#MODID}，
 * 模块之间用 {@link #MODULE} 区分创造模式标签页与语言键。</p>
 */
public final class MoonModule {

    /** 统一的注册命名空间（= 模组 ID）。 */
    public static final String NAMESPACE = NorthstarPlanetAddon.MODID;

    /** 本模块在统一命名空间里的前缀（创造模式标签页 ID、语言键用）。 */
    public static final String MODULE = "moon";

    public static final Logger LOGGER = LoggerFactory.getLogger(NAMESPACE + "." + MODULE);

    /**
     * Ground blocks the two new mobs may spawn on. The Moon has no light and the vanilla animal
     * spawn rule requires a bright block, so the Moonforest mobs use this tag instead.
     */
    public static final TagKey<Block> MOON_FOREST_SPAWNABLE = TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(NAMESPACE, "moon_forest_spawnable"));

    /** 本模块的创造模式标签页 —— 月球附属的全部方块与物品都在这里。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, NAMESPACE);

    public static final Supplier<CreativeModeTab> MOON_TAB = CREATIVE_TABS.register(MODULE, () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + NAMESPACE + "." + MODULE))
            .icon(() -> new ItemStack(NMAItems.MOON_BLOOM.get()))
            .displayItems((parameters, output) -> {
                // Soil and plants first, then the wood family, then items and the spawn eggs.
                output.accept(NMAItems.DREAMSLEEP_GRASS.get());
                output.accept(NMAItems.MOON_SOIL.get());
                output.accept(NMAItems.MOON_BLOOM.get());
                output.accept(NMAItems.MOONLIGHT_LOG.get());
                output.accept(NMAItems.MOONLIGHT_WOOD.get());
                output.accept(NMAItems.STRIPPED_MOONLIGHT_LOG.get());
                output.accept(NMAItems.STRIPPED_MOONLIGHT_WOOD.get());
                output.accept(NMAItems.MOONLIGHT_PLANKS.get());
                output.accept(NMAItems.MOONLIGHT_SLAB.get());
                output.accept(NMAItems.MOONLIGHT_STAIRS.get());
                output.accept(NMAItems.MOONLIGHT_FENCE.get());
                output.accept(NMAItems.MOONLIGHT_FENCE_GATE.get());
                output.accept(NMAItems.MOONLIGHT_DOOR.get());
                output.accept(NMAItems.MOONLIGHT_TRAPDOOR.get());
                output.accept(NMAItems.MOONLIGHT_BUTTON.get());
                output.accept(NMAItems.MOONLIGHT_PRESSURE_PLATE.get());
                output.accept(NMAItems.MOONLIGHT_SIGN.get());
                output.accept(NMAItems.MOONLIGHT_HANGING_SIGN.get());
                output.accept(NMAItems.MOONLIGHT_BOAT.get());
                output.accept(NMAItems.MOONLIGHT_LEAVES.get());
                output.accept(NMAItems.MOONLIGHT_SAPLING.get());
                output.accept(NMAItems.DREAMSLEEP_ALTAR.get());
                output.accept(NMAItems.MOON_SPIRIT_ALTAR.get());
                output.accept(NMAItems.MOON_SHELL.get());
                output.accept(NMAItems.MOONCAKE.get());
                output.accept(NMAItems.MOON_SPIRIT_ELIXIR.get());
                output.accept(NMAItems.MOON_PEARL.get());
                output.accept(NMAItems.BROKEN_MOON_PEARL.get());
                output.accept(NMAItems.MOON_DEER_ANTLER.get());
                output.accept(NMAItems.MOON_DEER_AXE.get());
                output.accept(NMAItems.HOT_SPRING_BUCKET.get());
                output.accept(NMAItems.MOONDUST_FIREFLY_JAR.get());
                output.accept(NMAItems.MOON_RABBIT_SPAWN_EGG.get());
                output.accept(NMAItems.MOON_SHELL_CRAB_SPAWN_EGG.get());
                output.accept(NMAItems.MOONDUST_FIREFLY_SPAWN_EGG.get());
                output.accept(NMAItems.LUNAR_DEER_SPAWN_EGG.get());
                // 月球 BOSS 魂灵（黯淡的魂灵由梦眠月鹿掉落，注入月华萃取液后觉醒）
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_SLEEPING_MOON_SOUL.get());
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.SLEEPING_MOON_SOUL.get());
            })
            .build());

    private MoonModule() {
    }

    /** 由 {@link com.suwako.northstarplanetaddon.NorthstarPlanetAddon} 在模组构造期间调用一次。 */
    public static void init(IEventBus modEventBus) {
        // WoodType / BlockSetType must exist before any Moonlight wood block is constructed below
        // (the door, trapdoor, button, pressure plate, fence gate and signs all read them), and
        // before the client builds its sign materials.
        NMAWoodTypes.bootstrap();

        // Fluid types first: every fluid below reaches for its type when it is constructed, and the
        // fluids in turn are needed by the 温泉 liquid block and by the hot spring bucket.
        NMAFluidTypes.register(modEventBus);
        NMAFluids.register(modEventBus);
        NMABlocks.register(modEventBus);
        NMABlockEntities.register(modEventBus);
        NMAAttachments.register(modEventBus);
        NMAItems.register(modEventBus);
        NMAFeatures.register(modEventBus);
        NMASounds.register(modEventBus);
        NMAEntityTypes.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);

        modEventBus.addListener(MoonModule::registerEntityAttributes);
        modEventBus.addListener(MoonModule::registerSpawnPlacements);
        modEventBus.addListener(MoonModule::registerSignBlockEntities);

        // 月尘萤瓶的手持光源：在玩家脚下放一个 10 级 minecraft:light，移动/切手/退出时移除。
        NeoForge.EVENT_BUS.addListener(MoondustFireflyJarLightHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(MoondustFireflyJarLightHandler::onLoggedOut);
        NeoForge.EVENT_BUS.addListener(MoondustFireflyJarLightHandler::onChangedDimension);
        NeoForge.EVENT_BUS.addListener(MoondustFireflyJarLightHandler::onServerStopping);

        // The Moonforest and the Open Hot Spring are attached to Northstar's decoded Moon biome
        // source before any level or chunk is created; the handler targets only the northstar:moon
        // dimension id.
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.moon.world.MoonBiomeInjector::onServerAboutToStart);

        // Soaking in 温泉 regenerates health and keeps entities fed.
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.moon.world.HotSpringSoakHandler::onEntityTick);

        // 月灵丹药的 +2 生命上限：死亡重生 / 换维度后按持久化标记重新贴上属性修饰符。
        NeoForge.EVENT_BUS.addListener(
                com.suwako.northstarplanetaddon.moon.item.MoonSpiritElixirItem::onPlayerClone);

        // One grep-able line that proves which build is actually loaded, so "the jar in mods/ is an old
        // one" is never a silent possibility again.
        LOGGER.info("[moon] 北极星月球附属 {}：已装载，向 northstar:moon 注入月林与露天温泉群系"
                        + "（不需要改过的北极星 jar）。",
                net.neoforged.fml.ModList.get().getModContainerById(NorthstarPlanetAddon.MODID)
                        .map(container -> container.getModInfo().getVersion().toString())
                        .orElse("unknown"));

        // Client-only wiring. The reference stays inside this guarded branch so the client classes
        // are never loaded on a dedicated server.
        if (FMLEnvironment.dist.isClient()) {
            com.suwako.northstarplanetaddon.moon.client.NMAClient.register(modEventBus);
        }
    }

    /**
     * 月华木告示牌沿用原版的 {@code SignBlockEntity} / {@code HangingSignBlockEntity}，因此也不需要
     * 自定义方块实体类型与渲染器 —— 只要把方块登记进原版类型的 {@code validBlocks} 集合。
     *
     * <p>该事件由 NeoForge 在方块注册完成后、任何世界被创建之前发出（模组事件总线）。
     * {@code SignBlock} / {@code CeilingHangingSignBlock} 的 {@code newBlockEntity} 都硬编码了
     * 原版类型，所以只有走这个事件才能让方块实体被识别。</p>
     */
    private static void registerSignBlockEntities(BlockEntityTypeAddBlocksEvent event) {
        event.modify(net.minecraft.world.level.block.entity.BlockEntityType.SIGN,
                NMABlocks.MOONLIGHT_SIGN.get(), NMABlocks.MOONLIGHT_WALL_SIGN.get());
        event.modify(net.minecraft.world.level.block.entity.BlockEntityType.HANGING_SIGN,
                NMABlocks.MOONLIGHT_HANGING_SIGN.get(), NMABlocks.MOONLIGHT_WALL_HANGING_SIGN.get());
    }

    private static void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(NMAEntityTypes.MOON_RABBIT.get(), MoonRabbitEntity.createAttributes().build());
        event.put(NMAEntityTypes.MOON_SHELL_CRAB.get(), MoonShellCrabEntity.createAttributes().build());
        event.put(
                NMAEntityTypes.MOON_DEER.get(),
                com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity.createAttributes().build());
        event.put(NMAEntityTypes.MOONDUST_FIREFLY.get(), MoondustFireflyEntity.createAttributes().build());
    }

    private static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(
                NMAEntityTypes.MOON_RABBIT.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MoonModule::checkMoonForestSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);

        event.register(
                NMAEntityTypes.MOON_SHELL_CRAB.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MoonModule::checkMoonForestSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);

        event.register(
                NMAEntityTypes.MOONDUST_FIREFLY.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MoonModule::checkMoondustFireflySpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /**
     * Spawns on Moonforest ground, regardless of sky light (the Moon is airless and dark).
     * <p>
     * The dimension is checked as well: {@code moon_soil} and {@code dreamsleep_grass} are decorative
     * blocks a player can place anywhere, and the old {@code SPAWNER} shortcut returned {@code true}
     * unconditionally, so a moon-soil flowerbed — or a vanilla spawner anywhere — was enough to leak
     * wild Moon Rabbits and Moon Shell Crabs into the Overworld.
     */
    private static final ResourceLocation MOON_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("northstar", "moon");

    private static <T extends net.minecraft.world.entity.Entity> boolean checkMoonForestSpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (!level.getLevel().dimension().location().equals(MOON_DIMENSION)) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        return below.is(MOON_FOREST_SPAWNABLE);
    }

    /**
     * 月尘萤只落在月林的夜光地面/草上，而且自身与上方必须都是空气；光照必须 ≤7，
     * 所以它不会在玩家插满火把的营地中央刷出来。
     */
    private static <T extends net.minecraft.world.entity.Entity> boolean checkMoondustFireflySpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (!level.getLevel().dimension().location().equals(MOON_DIMENSION)) {
            return false;
        }
        if (!level.getBlockState(pos.below()).is(MOON_FOREST_SPAWNABLE)) {
            return false;
        }
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        return level.getRawBrightness(pos, 0) <= 7;
    }
}
