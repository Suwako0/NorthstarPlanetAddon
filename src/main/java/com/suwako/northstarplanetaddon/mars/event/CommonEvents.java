package com.suwako.northstarplanetaddon.mars.event;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.entity.AresEntity;
import com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity;
import com.suwako.northstarplanetaddon.mars.entity.IceGrubEntity;
import com.suwako.northstarplanetaddon.mars.entity.RustScorpionEntity;
import com.suwako.northstarplanetaddon.mars.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

/** mod bus 上的注册类事件：属性与生成规则。 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class CommonEvents {

    @SubscribeEvent
    public static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.DEMON_MOTH.get(), DemonMothEntity.createAttributes().build());
        event.put(ModEntities.ARES.get(), AresEntity.createAttributes().build());
        event.put(ModEntities.RUST_SCORPION.get(), RustScorpionEntity.createAttributes().build());
        event.put(ModEntities.ICE_GRUB.get(), IceGrubEntity.createAttributes().build());
    }

    @SubscribeEvent
    public static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        // 飞行生物：无地形限制，夜晚生成
        event.register(ModEntities.DEMON_MOTH.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CommonEvents::checkDemonMothSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);

        // 地面生物：站在能生成的地面上；白天有 50% 概率被拒（等效于夜间权重更高）。
        event.register(ModEntities.RUST_SCORPION.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CommonEvents::checkRustScorpionSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);

        // 冰壳尺蠖：站在雪 / 冰面上，头顶留一格；白天掷硬币拒绝一半（它白天缩在雪下）。
        event.register(ModEntities.ICE_GRUB.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                IceGrubEntity::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private static boolean checkDemonMothSpawnRules(EntityType<DemonMothEntity> type, ServerLevelAccessor level,
                                                    MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return level.getDifficulty() != Difficulty.PEACEFUL && Monster.isDarkEnoughToSpawn(level, pos, random);
    }

    /**
     * 赤锈巨蝎的生成谓词。
     *
     * <p>不用 {@code Monster.isDarkEnoughToSpawn}：那是原版的「光照够暗」判据，火星的赤色荒原在白天
     * 也够暗，于是白天生成和夜里一样多 —— 与「白天晒甲、夜里活跃」的设定直接冲突。改成
     * 白天掷硬币拒绝一半（等效夜间权重 ×2），并且不限制绝对光照。</p>
     */
    private static boolean checkRustScorpionSpawnRules(EntityType<RustScorpionEntity> type, ServerLevelAccessor level,
                                                       MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (!Mob.checkMobSpawnRules(type, level, spawnType, pos, random)) {
            return false;
        }
        if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND) {
            return true;
        }
        return !level.getLevel().isDay() || random.nextInt(2) == 0;
    }

    private CommonEvents() {
    }
}
