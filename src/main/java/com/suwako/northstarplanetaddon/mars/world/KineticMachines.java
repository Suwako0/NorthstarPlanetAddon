package com.suwako.northstarplanetaddon.mars.world;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

/**
 * Create 动力方块（齿轮 / 传动轴 / 动力源）的**软集成**工具。
 *
 * <p>通过类名反射识别 {@code com.simibubi.create.content.kinetics.base.KineticBlockEntity}，
 * 不引用 Create 的类，因此缺少 Create 时只会什么都不做。</p>
 *
 * <p>按需求，恶魔蛾的「机械腐蚀」设定已移除：本类只保留两件事——</p>
 * <ul>
 *     <li>{@link #findNearestKinetic}：让恶魔蛾优先扑向正在运转的机械方块；</li>
 *     <li>{@link #destroyNearby}：阿瑞斯自爆时摧毁战场内的机械方块。</li>
 * </ul>
 *
 * <h2>v1.15（WP-5.3）：不再逐格扫方块实体</h2>
 * <p>旧实现直接对 {@code BlockPos.betweenClosed(min, max)} 逐格调 {@code level.getBlockEntity(pos)}：
 * 半径 8 就是 {@code 17³ = 4913} 次、自爆时的 16 格是 {@code 33³ = 35,937} 次方块实体查询
 *（作者注释里写的 {@code 25³ = 15,625} 还是低估）。现在只遍历半径覆盖到的**已加载区块**、
 * 读区块自己的方块实体表（{@link LevelChunk#getBlockEntities()}），代价从「格数」降到
 * 「区块数 × 每区块方块实体数」，并且不会为了这次查询去加载/生成新区块。</p>
 */
public final class KineticMachines {

    /** 判定为 Create 动力方块的类名。 */
    private static final String KINETIC_BLOCK_ENTITY = "com.simibubi.create.content.kinetics.base.KineticBlockEntity";

    private static Class<?> kineticClass;
    private static boolean kineticLookupDone;

    private KineticMachines() {
    }

    /** 半径内最近的 Create 动力方块（恶魔蛾的取敌目标）。 */
    public static BlockPos findNearestKinetic(ServerLevel level, BlockPos origin, double radius) {
        Class<?> kinetic = kineticClass();
        if (kinetic == null) {
            return null;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockEntity blockEntity : loadedBlockEntities(level, origin, radius)) {
            if (!kinetic.isInstance(blockEntity)) {
                continue;
            }
            BlockPos pos = blockEntity.getBlockPos();
            double distance = pos.distSqr(origin);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    /** 摧毁半径内所有 Create 动力方块（阿瑞斯自爆时把玩家的工厂一起熔铸）。返回摧毁数量。 */
    public static int destroyNearby(ServerLevel level, BlockPos origin, double radius) {
        Class<?> kinetic = kineticClass();
        if (kinetic == null) {
            return 0;
        }
        // 先收集再破坏：destroyBlock 会把方块实体从区块的方块实体表里摘掉，
        // 边遍历那张表边破坏会直接 ConcurrentModificationException。
        List<BlockPos> targets = new ArrayList<>();
        for (BlockEntity blockEntity : loadedBlockEntities(level, origin, radius)) {
            if (kinetic.isInstance(blockEntity)) {
                targets.add(blockEntity.getBlockPos().immutable());
            }
        }
        for (BlockPos pos : targets) {
            level.destroyBlock(pos, true);
        }
        return targets.size();
    }

    /**
     * 半径（以 {@code origin} 为中心的立方体）内**已加载区块**里的全部方块实体。
     *
     * <p>用 {@code getChunkNow} 而不是 {@code getChunk}：前者只返回已经加载好的区块，
     * 后者会把缺失的区块加载/生成出来 —— 一次粒子级的查询不该改变世界。</p>
     */
    private static List<BlockEntity> loadedBlockEntities(ServerLevel level, BlockPos origin, double radius) {
        BlockPos min = BlockPos.containing(origin.getX() - radius, origin.getY() - radius, origin.getZ() - radius);
        BlockPos max = BlockPos.containing(origin.getX() + radius, origin.getY() + radius, origin.getZ() + radius);
        int minChunkX = SectionPos.blockToSectionCoord(min.getX());
        int maxChunkX = SectionPos.blockToSectionCoord(max.getX());
        int minChunkZ = SectionPos.blockToSectionCoord(min.getZ());
        int maxChunkZ = SectionPos.blockToSectionCoord(max.getZ());

        List<BlockEntity> result = new ArrayList<>();
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    BlockPos pos = blockEntity.getBlockPos();
                    if (pos.getX() < min.getX() || pos.getX() > max.getX()
                            || pos.getY() < min.getY() || pos.getY() > max.getY()
                            || pos.getZ() < min.getZ() || pos.getZ() > max.getZ()) {
                        continue;
                    }
                    result.add(blockEntity);
                }
            }
        }
        return result;
    }

    private static Class<?> kineticClass() {
        if (!kineticLookupDone) {
            kineticLookupDone = true;
            try {
                kineticClass = Class.forName(KINETIC_BLOCK_ENTITY);
            } catch (Throwable throwable) {
                MarsModule.LOGGER.info(
                        "Create not present ({}): kinetic machine lookup will be inert", KINETIC_BLOCK_ENTITY);
                kineticClass = null;
            }
        }
        return kineticClass;
    }
}
