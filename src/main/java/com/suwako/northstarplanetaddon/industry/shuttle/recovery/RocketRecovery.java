package com.suwako.northstarplanetaddon.industry.shuttle.recovery;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleTickHandler;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 火箭快照与恢复。
 *
 * <p><b>为什么要它：</b>火箭是高价值资产，而“实体跨区块卸载/存档往返”这条路径上任何一环出问题都可能让它消失。
 * 本模组不直接删除实体，所以无法 100% 从代码上证明不会丢；这里的做法是
 * <b>每次自动起飞前留一份完整快照</b>，并提供一条恢复命令把整艘火箭原样放回始发站。</p>
 */
public final class RocketRecovery {

    /** 正常情况下火箭实体类型 id（兜底用）。 */
    public static final String ROCKET_ENTITY_ID = "northstar:rocket_contraption";

    public enum Result {
        OK,
        NO_BACKUP,
        ALREADY_PRESENT,
        NO_LEVEL,
        FAILED
    }

    private RocketRecovery() {
    }

    // ------------------------------------------------------------------ 快照

    /**
     * 在自动发射前给整艘火箭存一份快照（含 contraption 的全部方块、储罐、保险库）。
     *
     * @return 快照是否成功写入
     */
    public static boolean snapshotBeforeLaunch(MinecraftServer server, ShuttleRouteData route,
                                               RocketContraptionEntity rocket) {
        try {
            CompoundTag nbt = new CompoundTag();
            rocket.saveWithoutId(nbt);
            int blocks = rocket.getContraption() == null ? 0 : rocket.getContraption().getBlocks().size();
            int bytes = nbt.sizeInBytes();
            if (bytes > 8 * 1024 * 1024) {
                IndustryModule.LOGGER.warn("[industry] 航线 {} 的火箭快照有 {} 字节，会让存档变大；"
                        + "如果不需要恢复能力可以只保留最后一次", route.routeId(), bytes);
            }
            String dimension = rocket.level().dimension().location().toString();
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(rocket.getType()).toString();
            ShuttleRocketBackup.get(server).store(route.routeId(), dimension, type, nbt,
                    server.overworld().getGameTime(), blocks);
            IndustryModule.LOGGER.info("[industry] 航线 {} 已保存火箭快照（{} 个方块，{} 字节）",
                    route.routeId(), blocks, bytes);
            return true;
        } catch (RuntimeException exception) {
            IndustryModule.LOGGER.error("[industry] 航线 {} 保存火箭快照失败：{}",
                    route.routeId(), exception.toString());
            return false;
        }
    }

    public static boolean hasBackup(MinecraftServer server, ShuttleRouteData route) {
        return ShuttleRocketBackup.get(server).has(route.routeId());
    }

    // ------------------------------------------------------------------ 恢复

    /**
     * 从快照把火箭放回<b>始发站（端点 A）加注接口上方</b>，并重新绑定身份。
     *
     * <p>会分配一个全新的实体 UUID：旧 UUID 可能仍存在于某个未加载区块里，
     * 复用会导致“两只火箭”或身份串台。</p>
     */
    public static Result restore(MinecraftServer server, ShuttleRouteData route) {
        ShuttleRocketBackup backup = ShuttleRocketBackup.get(server);
        ShuttleRocketBackup.Entry entry = backup.get(route.routeId());
        if (entry == null) {
            return Result.NO_BACKUP;
        }
        if (route.rocketIdentity() != null
                && NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity()) != null) {
            return Result.ALREADY_PRESENT;
        }

        ServerLevel level = resolveSpawnLevel(server, route, entry);
        if (level == null) {
            return Result.NO_LEVEL;
        }
        BlockPos spawnPos = resolveSpawnPos(level, route, entry);

        // 先把“快照位置”所在区块叫出来，再确认一次旧实体确实不在 ——
        // 否则原火箭要是还躺在某个未加载区块里，恢复会凭空多出一只。
        ServerLevel backupLevel = resolveBackupLevel(server, entry);
        BlockPos backupPos = readPosition(entry.nbt());
        if (backupLevel != null && backupPos != null) {
            backupLevel.getChunkAt(backupPos);
        }
        if (route.rocketIdentity() != null
                && NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity()) != null) {
            return Result.ALREADY_PRESENT;
        }

        // 再把落点区块加载出来：否则实体加进未加载区块，可能在下次存档时丢。
        level.getChunkAt(spawnPos);

        CompoundTag nbt = entry.nbt().copy();
        nbt.putString("id", entry.entityType().isEmpty() ? ROCKET_ENTITY_ID : entry.entityType());
        Vec3 pos = new Vec3(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D);

        Entity entity = EntityType.loadEntityRecursive(nbt, level, loaded -> {
            loaded.moveTo(pos.x, pos.y, pos.z, loaded.getYRot(), loaded.getXRot());
            return loaded;
        });
        if (!(entity instanceof RocketContraptionEntity rocket)) {
            if (entity != null) {
                entity.discard();
            }
            IndustryModule.LOGGER.error("[industry] 航线 {} 火箭恢复失败：快照不是可用的火箭实体", route.routeId());
            return Result.FAILED;
        }

        rocket.setUUID(UUID.randomUUID());
        // 无论快照是不是在飞行中手动拍的，恢复到始发站停机坪时一律重置回地面 WAITING 态。
        NorthstarRocketAdapter.resetFlightState(rocket);
        level.addFreshEntity(rocket);

        ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
        route.setRocketIdentity(rocket.getUUID());
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home != null && home.dimension().equals(level.dimension())) {
            route.setCurrentEndpoint(ShuttleEndpointSide.A);
            route.setNextEndpoint(ShuttleEndpointSide.B);
        }
        route.setError(ShuttleError.NONE);
        route.setState(route.enabled() ? ShuttleState.WAITING_FOR_DOCK : ShuttleState.DISABLED);
        route.setLaunchRequestPending(false);
        route.setStopAfterReturn(false);
        route.resetRuntimeState();
        ShuttleTickHandler.runtimeOf(route.routeId()).reset();
        data.markDirty();

        IndustryModule.LOGGER.warn("[industry] 航线 {} 已从快照恢复火箭 {}（{}，{} 个方块 → {} @ {}）",
                route.routeId(), rocket.getUUID(), entry.entityType(), entry.blockCount(),
                level.dimension().location(), spawnPos);
        return Result.OK;
    }

    @Nullable
    private static ServerLevel resolveBackupLevel(MinecraftServer server, ShuttleRocketBackup.Entry entry) {
        ResourceLocation dimension = ResourceLocation.tryParse(entry.dimension());
        return dimension == null
                ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
    }

    private static ServerLevel resolveSpawnLevel(MinecraftServer server, ShuttleRouteData route,
                                                 ShuttleRocketBackup.Entry entry) {
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home != null) {
            ServerLevel homeLevel = server.getLevel(home.dimension());
            if (homeLevel != null) {
                return homeLevel;
            }
        }
        ResourceLocation dimension = ResourceLocation.tryParse(entry.dimension());
        if (dimension != null) {
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
            if (level != null) {
                return level;
            }
        }
        return server.overworld();
    }

    private static BlockPos resolveSpawnPos(ServerLevel level, ShuttleRouteData route,
                                            ShuttleRocketBackup.Entry entry) {
        GlobalPos home = route.endpoint(ShuttleEndpointSide.A);
        if (home != null && home.dimension().equals(level.dimension())) {
            // 站在始发站加注接口正上方（接口是实心方块，火箭锚点就是它上面那格）。
            return home.pos().above();
        }
        BlockPos fromNbt = readPosition(entry.nbt());
        return fromNbt != null ? fromNbt : level.getSharedSpawnPos();
    }

    @Nullable
    private static BlockPos readPosition(CompoundTag nbt) {
        ListTag pos = nbt.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() != 3) {
            return null;
        }
        return BlockPos.containing(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
    }
}
