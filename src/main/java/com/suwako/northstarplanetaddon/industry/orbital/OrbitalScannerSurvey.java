package com.suwako.northstarplanetaddon.industry.orbital;

import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 轨道声呐勘探柱的「遗迹 + 矿脉」探测。
 *
 * <ul>
 *   <li><b>矿脉</b>：在勘探柱周围已加载区块内逐格读取方块，把矿石按 4×4×4 空间网格聚类，
 *       一个网格内矿石数量达到配置阈值即视为一条矿脉，按距离取最近的若干条；</li>
 *   <li><b>遗迹</b>：调用原版 {@code StructureManager} 读取周围已加载区块的结构锚点
 *       （{@code StructureStart}），按结构包围盒中心与勘探柱的距离排序；</li>
 *   <li>只读<b>已加载区块</b>（{@code level.hasChunk}），不会触发区块加载或强制生成，
 *       所以即使勘探柱落在荒野也不会卡服。</li>
 * </ul>
 *
 * <p>本类只在服务端调用。</p>
 */
public final class OrbitalScannerSurvey {

    /** 矿脉聚类的空间网格边长（格）。 */
    private static final int VEIN_CELL_SIZE = 4;

    /** NeoForge 通用矿石标签；数据包未定义该标签时每格都不会命中，注册名兜底仍生效。 */
    private static final TagKey<Block> COMMON_ORES = BlockTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "ores"));

    /** 一条矿脉：聚类中心坐标 + 矿石方块 + 该聚类内的矿石数量 + 实际矿石方块坐标列表（供透视高亮）。 */
    public record OreVein(BlockPos pos, Block block, int count, List<BlockPos> blocks) {
        public OreVein(BlockPos pos, Block block, int count) {
            this(pos, block, count, List.of(pos));
        }
    }

    /** 一处遗迹（世界生成结构）：中心坐标 + 结构注册名 + 与勘探柱的直线距离（格）。 */
    public record RuinSpot(BlockPos pos, ResourceLocation structureId, double distance) {
    }

    /** 一次完整勘探结果（不可变）。 */
    public record Result(List<OreVein> veins, List<RuinSpot> ruins) {
        public static final Result EMPTY = new Result(List.of(), List.of());

        public boolean isEmpty() {
            return this.veins.isEmpty() && this.ruins.isEmpty();
        }
    }

    private OrbitalScannerSurvey() {
    }

    public static Result survey(ServerLevel level, Vec3 center) {
        return new Result(scanOreVeins(level, center), scanRuins(level, center));
    }

    // ------------------------------------------------------------------ 矿脉

    /**
     * 扫描勘探柱周围已加载区块里的矿石方块，按 4×4×4 网格聚类成矿脉。
     * 只读已加载区块，不会触发区块加载/生成。
     */
    public static List<OreVein> scanOreVeins(ServerLevel level, Vec3 center) {
        double radius = IndustryConfig.orbitalScannerOreScanRadius();
        double vertical = IndustryConfig.orbitalScannerOreScanVerticalRange();
        int minBlocks = IndustryConfig.orbitalScannerOreVeinMinBlocks();
        int maxResults = IndustryConfig.orbitalScannerOreVeinMaxResults();

        int centerX = Mth.floor(center.x);
        int centerY = Mth.floor(center.y);
        int centerZ = Mth.floor(center.z);
        int horizontal = Math.max(1, Mth.floor(radius));
        int minX = centerX - horizontal;
        int maxX = centerX + horizontal;
        int minZ = centerZ - horizontal;
        int maxZ = centerZ + horizontal;
        int minY = Math.max(level.getMinBuildHeight(), centerY - Math.max(1, Mth.floor(vertical)));
        int maxY = Math.min(level.getMaxBuildHeight() - 1, centerY + Math.max(1, Mth.floor(vertical)));

        Map<VeinCell, VeinAccumulator> cells = new HashMap<>();
        int chunkMinX = minX >> 4;
        int chunkMaxX = maxX >> 4;
        int chunkMinZ = minZ >> 4;
        int chunkMaxZ = maxZ >> 4;
        int radiusSqr = horizontal * horizontal;
        for (int chunkX = chunkMinX; chunkX <= chunkMaxX; chunkX++) {
            for (int chunkZ = chunkMinZ; chunkZ <= chunkMaxZ; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                int fromX = Math.max(minX, chunkX << 4);
                int toX = Math.min(maxX, (chunkX << 4) + 15);
                int fromZ = Math.max(minZ, chunkZ << 4);
                int toZ = Math.min(maxZ, (chunkZ << 4) + 15);
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int x = fromX; x <= toX; x++) {
                    int dx = x - centerX;
                    for (int z = fromZ; z <= toZ; z++) {
                        int dz = z - centerZ;
                        if (dx * dx + dz * dz > radiusSqr) {
                            continue;
                        }
                        for (int y = minY; y <= maxY; y++) {
                            pos.set(x, y, z);
                            BlockState state = chunk.getBlockState(pos);
                            if (!isOre(state)) {
                                continue;
                            }
                            Block block = state.getBlock();
                            VeinCell key = new VeinCell(block,
                                    Math.floorDiv(x, VEIN_CELL_SIZE),
                                    Math.floorDiv(y, VEIN_CELL_SIZE),
                                    Math.floorDiv(z, VEIN_CELL_SIZE));
                            cells.computeIfAbsent(key, ignored -> new VeinAccumulator()).add(x, y, z);
                        }
                    }
                }
            }
        }

        List<OreVein> result = new ArrayList<>();
        for (Map.Entry<VeinCell, VeinAccumulator> entry : cells.entrySet()) {
            VeinAccumulator accumulator = entry.getValue();
            if (accumulator.count < minBlocks) {
                continue;
            }
            BlockPos pos = new BlockPos(
                    Math.round(accumulator.sumX / (float) accumulator.count),
                    Math.round(accumulator.sumY / (float) accumulator.count),
                    Math.round(accumulator.sumZ / (float) accumulator.count));
            result.add(new OreVein(pos, entry.getKey().block(), accumulator.count,
                    List.copyOf(accumulator.blocks)));
        }
        result.sort(Comparator.comparingDouble(
                vein -> Vec3.atCenterOf(vein.pos()).distanceToSqr(center)));
        return List.copyOf(result.subList(0, Math.min(maxResults, result.size())));
    }

    /** 是不是矿石方块：先看 {@code c:ores} 标签，再用注册名兜底（矿石名含 {@code ore}，另加远古残骸）。 */
    private static boolean isOre(BlockState state) {
        if (state.is(COMMON_ORES)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = id.getPath();
        return path.contains("ore") || path.equals("ancient_debris");
    }

    /** 按矿石类型返回透视高亮颜色（便于一眼区分高价值矿脉）。 */
    public static int highlightColorFor(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        String path = id.getPath();
        if (path.contains("diamond") || path.contains("titanium") || path.contains("lapis") || path.contains("cobalt")) {
            return 0x5CE6FF;
        }
        if (path.contains("emerald") || path.contains("uranium") || path.contains("acid") || path.contains("jade")) {
            return 0x52E06A;
        }
        if (path.contains("redstone") || path.contains("ruby") || path.contains("cinnabar")) {
            return 0xFF5454;
        }
        if (path.contains("ancient_debris") || path.contains("cosmic") || path.contains("amethyst") || path.contains("quartz")) {
            return 0xC88CFF;
        }
        if (path.contains("gold") || path.contains("copper") || path.contains("sulfur") || path.contains("amber")) {
            return 0xFFC845;
        }
        if (path.contains("iron") || path.contains("tungsten") || path.contains("zinc") || path.contains("tin") || path.contains("silver")) {
            return 0xF0D8A8;
        }
        if (path.contains("coal") || path.contains("oil")) {
            return 0xA8B6CC;
        }
        return 0xFFC13B;
    }

    private record VeinCell(Block block, int cellX, int cellY, int cellZ) {
    }

    private static final class VeinAccumulator {
        private static final int MAX_RECORDED_BLOCKS = 24;
        private int count;
        private int sumX;
        private int sumY;
        private int sumZ;
        private final List<BlockPos> blocks = new ArrayList<>();

        private void add(int x, int y, int z) {
            this.count++;
            this.sumX += x;
            this.sumY += y;
            this.sumZ += z;
            if (this.blocks.size() < MAX_RECORDED_BLOCKS) {
                this.blocks.add(new BlockPos(x, y, z));
            }
        }
    }

    // ------------------------------------------------------------------ 遗迹

    /**
     * 扫描勘探柱周围已加载区块里的世界生成结构（{@code StructureStart}）。
     * 只读已加载区块，不触发区块生成；同一结构同一锚点只报一次。
     */
    public static List<RuinSpot> scanRuins(ServerLevel level, Vec3 center) {
        double radius = IndustryConfig.orbitalScannerRuinScanRadius();
        int maxResults = IndustryConfig.orbitalScannerRuinMaxResults();
        int centerChunkX = Mth.floor(center.x) >> 4;
        int centerChunkZ = Mth.floor(center.z) >> 4;
        int chunkRadius = Math.max(1, (int) Math.ceil(radius / 16.0D));
        StructureManager structureManager = level.structureManager();
        Registry<Structure> structureRegistry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Map<Long, RuinSpot> found = new HashMap<>();
        Set<Long> scanned = new HashSet<>();
        for (int offsetX = -chunkRadius; offsetX <= chunkRadius; offsetX++) {
            for (int offsetZ = -chunkRadius; offsetZ <= chunkRadius; offsetZ++) {
                int chunkX = centerChunkX + offsetX;
                int chunkZ = centerChunkZ + offsetZ;
                if (!level.hasChunk(chunkX, chunkZ)) {
                    continue;
                }
                ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
                for (StructureStart start : structureManager.startsForStructure(chunkPos, structure -> true)) {
                    if (start == null || !start.isValid()) {
                        continue;
                    }
                    Structure structure = start.getStructure();
                    ResourceLocation id = structureRegistry.getKey(structure);
                    if (id == null) {
                        continue;
                    }
                    long key = ((long) id.hashCode() << 32) ^ (start.getChunkPos().toLong() & 0xFFFFFFFFL);
                    if (!scanned.add(key)) {
                        continue;
                    }
                    BlockPos pos = start.getBoundingBox().getCenter();
                    double horizontalDistance = Math.hypot(
                            pos.getX() + 0.5D - center.x, pos.getZ() + 0.5D - center.z);
                    if (horizontalDistance > radius) {
                        continue;
                    }
                    double distance = Vec3.atCenterOf(pos).distanceTo(center);
                    found.put(key, new RuinSpot(pos, id, distance));
                }
            }
        }
        List<RuinSpot> result = new ArrayList<>(found.values());
        result.sort(Comparator.comparingDouble(RuinSpot::distance));
        return List.copyOf(result.subList(0, Math.min(maxResults, result.size())));
    }

    /** 结构的本地化名称：优先 {@code structure.<ns>.<path>}，没有翻译就退回路径名。 */
    public static Component structureName(ResourceLocation structureId) {
        return Component.translatableWithFallback(
                "structure." + structureId.getNamespace() + "." + structureId.getPath(),
                structureId.getPath());
    }
}
