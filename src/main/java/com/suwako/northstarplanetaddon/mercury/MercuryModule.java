package com.suwako.northstarplanetaddon.mercury;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusCloneEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuriusEntity;
import com.suwako.northstarplanetaddon.mercury.boss.MercuryBossEvents;
import com.suwako.northstarplanetaddon.mercury.client.MercuryClient;
import com.suwako.northstarplanetaddon.mercury.command.MercuryBossCommand;
import com.suwako.northstarplanetaddon.mercury.command.SolarStormCommand;
import com.suwako.northstarplanetaddon.mercury.entity.BlazingSunfishEntity;
import com.suwako.northstarplanetaddon.mercury.entity.SandMantisEntity;
import com.suwako.northstarplanetaddon.mercury.entity.ScorchSkinkEntity;
import com.suwako.northstarplanetaddon.mercury.entity.SunfishEntity;
import com.suwako.northstarplanetaddon.mercury.network.SolarStormPayload;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlockEntities;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import com.suwako.northstarplanetaddon.mercury.registry.MNAFeatures;
import com.suwako.northstarplanetaddon.mercury.registry.MNAItems;
import com.suwako.northstarplanetaddon.mercury.registry.MNAMobEffects;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.mercury.world.MercuryBiomeInjector;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import com.suwako.northstarplanetaddon.mercury.world.SunbathManager;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 北极星水星附属（合并后的水星模块）—— 给 Create: Northstar — Redux 的水星加太阳风暴天气、
 * 水星沙与干涸海床群系，太阳鱼 / 炽烈太阳鱼与「沐浴阳光」效果，以及水星的三场 Boss 战：
 * 墨丘利（主 Boss）、雅努斯（主 Boss）、灼阳鱼王（精英）。
 *
 * <p>合并进「北极星星球附属」后，本类不再是模组入口（入口是
 * {@link NorthstarPlanetAddon}），只由它调用 {@link #init(IEventBus)}。这里仍负责四件事：
 * <ul>
 * <li>本模块的注册表（方块 / 方块实体 / 物品 / 实体 / 音效 / 群系特征 / 效果）与它自己的创造模式标签页，</li>
 * <li>在任何维度被创建之前运行的群系注入（{@code ServerAboutToStartEvent}），</li>
 * <li>风暴的服务端刻、{@code /solarstorm} 与 {@code /mercuryboss} 指令、那一个客户端方向的网络包，</li>
 * <li>水星 Boss 的世界侧事件（灼阳鱼王的太阳风暴刷新）。</li>
 * </ul>
 * 四个星球共享同一个注册命名空间 {@link NorthstarPlanetAddon#MODID}，模块之间用
 * {@link #MODULE} 区分创造模式标签页与语言键。</p>
 */
public final class MercuryModule {

    /** 统一的注册命名空间（= 模组 ID）。 */
    public static final String NAMESPACE = NorthstarPlanetAddon.MODID;

    /** 本模块在统一命名空间里的前缀（创造模式标签页 ID、语言键用）。 */
    public static final String MODULE = "mercury";

    public static final Logger LOGGER = LoggerFactory.getLogger(NAMESPACE + "." + MODULE);

    /** 本模块的创造模式标签页 —— 水星附属的全部方块与物品都在这里。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, NAMESPACE);

    public static final Supplier<CreativeModeTab> MERCURY_TAB = CREATIVE_TABS.register(MODULE, () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + NAMESPACE + "." + MODULE))
            .icon(() -> new ItemStack(MNAItems.MERCURY_SAND.get()))
            .displayItems((parameters, output) -> {
                output.accept(MNAItems.MERCURY_SAND.get());
                output.accept(MNAItems.SUNFISH_SLICE.get());
                output.accept(MNAItems.SUNFISH_JAM.get());
                output.accept(MNAItems.SUNFISH_SPAWN_EGG.get());
                output.accept(MNAItems.BLAZING_SUNFISH_SPAWN_EGG.get());
                output.accept(MNAItems.SCORCH_SHELL_PLATE.get());
                output.accept(MNAItems.SCORCH_SKINK_SPAWN_EGG.get());
                output.accept(MNAItems.SAND_MANTIS_JAW.get());
                output.accept(MNAItems.SAND_MANTIS_SPAWN_EGG.get());

                // ------------------------------------------------ 水星 Boss：召唤 / 掉落
                output.accept(MNAItems.MESSENGER_BELL.get());
                output.accept(MNAItems.JANUS_KEY.get());
                output.accept(MNAItems.CADUCEUS_CORE.get());
                output.accept(MNAItems.MESSENGER_FEATHER.get());
                output.accept(MNAItems.JANUS_MASK.get());
                output.accept(MNAItems.JANUS_INSCRIPTION.get());
                output.accept(MNAItems.CORONA_SCALE.get());

                // ------------------------------------------------ 水星 Boss：工业战斗道具 / 方块
                output.accept(MNAItems.TUNGSTEN_ANCHOR_PIN.get());
                output.accept(MNAItems.TUNGSTEN_HEATER_PLATE.get());
                output.accept(MNAItems.LIQUID_OXYGEN_BOMB.get());
                output.accept(MNAItems.REFLECTION_MIRROR.get());
                output.accept(MNAItems.MERCURIUS_ALTAR.get());
                output.accept(MNAItems.JANUS_ALTAR.get());
                output.accept(MNAItems.MESSENGER_ARENA_TILE.get());
                output.accept(MNAItems.JANUS_TEMPLE_BRICK.get());

                // ------------------------------------------------ 水星 Boss：刷怪蛋
                output.accept(MNAItems.MERCURIUS_SPAWN_EGG.get());
                output.accept(MNAItems.JANUS_SPAWN_EGG.get());
                output.accept(MNAItems.BLAZING_SUNFISH_KING_SPAWN_EGG.get());

                // ------------------------------------------------ 水星 Boss 魂灵（黯淡的魂灵由对应 Boss 掉落，注入月华萃取液后觉醒）
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_MESSENGER_SOUL.get());
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.MESSENGER_SOUL.get());
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DIM_DUALITY_SOUL.get());
                output.accept(com.suwako.northstarplanetaddon.industry.registry.ModItems.DUALITY_SOUL.get());
            })
            .build());

    private MercuryModule() {
    }

    /** 由 {@link NorthstarPlanetAddon} 在模组构造期间调用一次。 */
    public static void init(IEventBus modEventBus) {
        MNABlocks.register(modEventBus);
        MNABlockEntities.register(modEventBus);
        MNAItems.register(modEventBus);
        MNAEntityTypes.register(modEventBus);
        MNASounds.register(modEventBus);
        MNAFeatures.register(modEventBus);
        MNAMobEffects.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);

        modEventBus.addListener(MercuryModule::registerPayloads);
        modEventBus.addListener(MercuryModule::registerEntityAttributes);
        modEventBus.addListener(MercuryModule::registerSpawnPlacements);

        // 干涸海床：在任何维度/区块被创建之前，把群系挂进水星的多噪声群系源。
        NeoForge.EVENT_BUS.addListener(MercuryBiomeInjector::onServerAboutToStart);

        // 太阳风暴：每服务器刻推进天气；指令手动触发；水星以外的维度完全不受影响。
        NeoForge.EVENT_BUS.addListener(SolarStormManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(SolarStormCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(MercuryBossCommand::onRegisterCommands);

        // 水星 Boss：灼阳鱼王只在太阳风暴期间现身（每次风暴最多 1 只）。
        NeoForge.EVENT_BUS.addListener(MercuryBossEvents::onServerTick);

        // 场地规则（设计案 2.2）：场地内禁传送逃课、不刷小怪 —— 只在场地里有活着的 Boss 时生效。
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.mercury.boss.MercuryArenaGuard::onTeleport);
        NeoForge.EVENT_BUS.addListener(com.suwako.northstarplanetaddon.mercury.boss.MercuryArenaGuard::onFinalizeSpawn);

        // 沐浴阳光：按玩家刻检查「水星地表 + 露天 + 白天」，满足即给予、不满足立即移除。
        NeoForge.EVENT_BUS.addListener(SunbathManager::onPlayerTick);

        // 一眼可查的一行日志：确认 mods/ 里加载的确实是这一份构建。
        LOGGER.info("[mercury] 北极星水星附属 {} 已装载：太阳风暴、水星沙与干涸海床（northstar:mercury）、"
                        + "水星三 Boss（墨丘利 / 雅努斯 / 灼阳鱼王）。",
                ModList.get().getModContainerById(NorthstarPlanetAddon.MODID)
                        .map(container -> container.getModInfo().getVersion().toString())
                        .orElse("unknown"));

        // 客户端接线。引用留在 dist 判断内部，专用服务器永远不会加载客户端类。
        if (FMLEnvironment.dist.isClient()) {
            MercuryClient.register(modEventBus);
        }
    }

    /** The storm's whole network presence: one boolean, server to client. */
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(
                SolarStormPayload.TYPE, SolarStormPayload.STREAM_CODEC, SolarStormPayload::handleOnClient);
    }

    /** 太阳鱼、炽烈太阳鱼与水星三个 Boss 的属性。 */
    private static void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(MNAEntityTypes.SUNFISH.get(), SunfishEntity.createAttributes().build());
        event.put(MNAEntityTypes.BLAZING_SUNFISH.get(), BlazingSunfishEntity.createAttributes().build());
        event.put(MNAEntityTypes.SCORCH_SKINK.get(), ScorchSkinkEntity.createAttributes().build());
        event.put(MNAEntityTypes.SAND_MANTIS.get(), SandMantisEntity.createAttributes().build());
        event.put(MNAEntityTypes.MERCURIUS.get(), MercuriusEntity.createAttributes().build());
        event.put(MNAEntityTypes.MERCURIUS_CLONE.get(), MercuriusCloneEntity.createAttributes().build());
        event.put(MNAEntityTypes.JANUS.get(), JanusEntity.createAttributes().build());
        event.put(MNAEntityTypes.BLAZING_SUNFISH_KING.get(), BlazingSunfishKingEntity.createAttributes().build());
    }

    /**
     * Both fish spawn in open sky rather than on the ground, so they use an unrestricted placement
     * type with a rule of their own: two blocks of air to appear in. A spawn egg or a spawner bypasses
     * the rule, exactly like vanilla.
     *
     * <p>灼阳鱼王不注册自然刷新 —— 它只由 {@link MercuryBossEvents} 在太阳风暴里生成。</p>
     */
    private static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(
                MNAEntityTypes.SUNFISH.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MercuryModule::checkOpenSkySpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(
                MNAEntityTypes.BLAZING_SUNFISH.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MercuryModule::checkOpenSkySpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        // 焦壳蜥在水星地表爬行；太阳风暴期间它的谓词直接拒绝刷新（风暴是它们的退潮）。
        event.register(
                MNAEntityTypes.SCORCH_SKINK.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ScorchSkinkEntity::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        // 伏沙石螂只在干涸海床的水星沙表层出没；谓词直接读脚下方块。
        event.register(
                MNAEntityTypes.SAND_MANTIS.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                SandMantisEntity::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private static <T extends Entity> boolean checkOpenSkySpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        return level.canSeeSky(pos)
                && level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).isAir();
    }
}
