package com.suwako.northstarplanetaddon.venus.world;

import com.suwako.northstarplanetaddon.venus.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * 云海着陆安全保底（WP-6.4）。
 *
 * <p>云海维度是「空中撒岛」的生成方式（{@code cloud_island} 的 height_range 180–300），
 * 岛屿之间是纯空气。任何把玩家/火箭丢进这个维度的路径（首次抵达截留、穿云下潜被弹回、
 * 升空返航、坠落纠正）都必须先保证落点脚下有东西，否则一次传送就是一次掉虚空。</p>
 *
 * <p>规则：</p>
 * <ol>
 *   <li>以目标点为中心，按<b>由内向外的方环</b>搜索半径 {@value #SEARCH_RADIUS} 格内已有的
 *       {@code cloud_stone} 岛面（用 {@link Heightmap.Types#WORLD_SURFACE} 取列顶，只认
 *       「顶面是云岩 + 上面留得出 2 格站立空间」），命中即用；</li>
 *   <li>一个都没有 → 强制在 {@code (x, 180, z)} 生成一座 9×9 云石着陆台（含铁栏围栏与
 *       四角硫晶标记灯），并清空上方 4 格；</li>
 *   <li>传送后清零 {@code fallDistance} 与速度、补 {@code hurtMarked}，并给 5~10 秒缓降。</li>
 * </ol>
 *
 * <p>为了避免一次着陆把几十个区块拉进生成队列，半径 &gt; {@value #MAX_GENERATE_RADIUS} 的列
 * 只检查<b>已加载</b>区块，不触发区块生成。</p>
 */
public final class VenusSafeLanding {

    public static final int SEARCH_RADIUS = 48;
    public static final int FALLBACK_Y = 180;
    /** 超过这个半径的候选列不允许触发区块生成。 */
    private static final int MAX_GENERATE_RADIUS = 8;
    private static final int PAD_RADIUS = 4;
    private static final int MIN_SEARCH_Y = 96;
    private static final int MAX_SEARCH_Y = 320;

    private VenusSafeLanding() {
    }

    /** 找一座已有岛面，找不到就造一座；返回玩家应当站立的坐标（脚下是方块）。 */
    public static BlockPos findOrCreate(ServerLevel level, BlockPos around) {
        BlockPos found = findExisting(level, around);
        if (found != null) {
            return found;
        }
        return buildPlatform(level, around.getX(), around.getZ());
    }

    /** 只找不造；找不到返回 {@code null}。 */
    @Nullable
    public static BlockPos findExisting(ServerLevel level, BlockPos around) {
        int centerX = around.getX();
        int centerZ = around.getZ();
        for (int ring = 0; ring <= SEARCH_RADIUS; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    // 只走这一圈的边框，避免重复检查内部
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    BlockPos surface = surfaceAt(level, centerX + dx, centerZ + dz, ring <= MAX_GENERATE_RADIUS);
                    if (surface != null) {
                        return surface;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos surfaceAt(ServerLevel level, int x, int z, boolean mayGenerate) {
        if (!mayGenerate && !level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        if (top < MIN_SEARCH_Y || top > MAX_SEARCH_Y) {
            return null;
        }
        BlockPos ground = new BlockPos(x, top, z);
        if (!level.getBlockState(ground).is(ModBlocks.CLOUD_STONE.get())) {
            return null;
        }
        // 站立空间：上方 2 格必须无碰撞
        BlockPos stand = ground.above();
        if (!level.getBlockState(stand).getCollisionShape(level, stand).isEmpty()
                || !level.getBlockState(stand.above()).getCollisionShape(level, stand.above()).isEmpty()) {
            return null;
        }
        return stand;
    }

    /** 强制生成 9×9 云石着陆台（含围栏与标记灯），返回中央站立点。 */
    public static BlockPos buildPlatform(ServerLevel level, int centerX, int centerZ) {
        BlockState cloudStone = ModBlocks.CLOUD_STONE.get().defaultBlockState();
        BlockState fence = Blocks.IRON_BARS.defaultBlockState();
        BlockState lamp = ModBlocks.SULFUR_CRYSTAL_BLOCK.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        for (int dx = -PAD_RADIUS; dx <= PAD_RADIUS; dx++) {
            for (int dz = -PAD_RADIUS; dz <= PAD_RADIUS; dz++) {
                BlockPos surface = new BlockPos(centerX + dx, FALLBACK_Y, centerZ + dz);
                level.setBlock(surface.below(), cloudStone, 2);
                level.setBlock(surface, cloudStone, 2);
                // 上方 4 格清空，别把玩家塞进已有结构里
                for (int dy = 1; dy <= 4; dy++) {
                    level.setBlock(surface.above(dy), air, 2);
                }
                boolean edge = Math.abs(dx) == PAD_RADIUS || Math.abs(dz) == PAD_RADIUS;
                if (edge) {
                    // 每边留一个缺口当通道，其余围起来
                    boolean gate = (dx == 0 && dz == PAD_RADIUS) || (dx == 0 && dz == -PAD_RADIUS);
                    if (!gate) {
                        level.setBlock(surface.above(), fence, 2);
                    }
                }
            }
        }
        // 四角标记灯
        for (int[] corner : new int[][]{{-PAD_RADIUS, -PAD_RADIUS}, {PAD_RADIUS, -PAD_RADIUS},
                {-PAD_RADIUS, PAD_RADIUS}, {PAD_RADIUS, PAD_RADIUS}}) {
            level.setBlock(new BlockPos(centerX + corner[0], FALLBACK_Y + 2, centerZ + corner[1]), lamp, 2);
        }
        return new BlockPos(centerX, FALLBACK_Y + 1, centerZ);
    }

    /**
     * 火箭降落云海时的着陆平台保底：如果目标列脚下没有已有岛面，就在 {@code FALLBACK_Y}
     * 造一座无围栏的 13×13 宽平云石停机坪，并清空上方 16 格空气，防止火箭坠入云海虚空或被围栏卡住。
     */
    public static void ensureRocketLandingPad(ServerLevel level, int centerX, int centerZ) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, centerX, centerZ) - 1;
        if (top >= MIN_SEARCH_Y && top <= MAX_SEARCH_Y) {
            BlockPos ground = new BlockPos(centerX, top, centerZ);
            if (!level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()) {
                return;
            }
        }
        int padRadius = 6;
        BlockState cloudStone = ModBlocks.CLOUD_STONE.get().defaultBlockState();
        BlockState lamp = ModBlocks.SULFUR_CRYSTAL_BLOCK.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dx = -padRadius; dx <= padRadius; dx++) {
            for (int dz = -padRadius; dz <= padRadius; dz++) {
                BlockPos surface = new BlockPos(centerX + dx, FALLBACK_Y, centerZ + dz);
                level.setBlock(surface.below(), cloudStone, 2);
                level.setBlock(surface, cloudStone, 2);
                for (int dy = 1; dy <= 16; dy++) {
                    level.setBlock(surface.above(dy), air, 2);
                }
            }
        }
        for (int[] corner : new int[][]{{-padRadius, -padRadius}, {padRadius, -padRadius},
                {-padRadius, padRadius}, {padRadius, padRadius}}) {
            level.setBlock(new BlockPos(centerX + corner[0], FALLBACK_Y + 1, centerZ + corner[1]), lamp, 2);
        }
    }

    /** 同维度安全传送：清零速度与坠落距离，补 hurtMarked，并给缓降。 */
    public static void teleportWithin(ServerLevel level, ServerPlayer player, BlockPos target) {
        player.teleportTo(level, target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D,
                player.getYRot(), player.getXRot());
        settle(player, 100);
    }

    /** 跨维度安全传送（云海 ↔ 地表）。 */
    public static void teleportTo(ServerPlayer player, ServerLevel destination, double x, double y, double z,
                                  int slowFallingTicks) {
        player.teleportTo(destination, x, y, z, player.getYRot(), player.getXRot());
        settle(player, slowFallingTicks);
    }

    private static void settle(ServerPlayer player, int slowFallingTicks) {
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        player.fallDistance = 0.0F;
        // 服务端改速度后必须置 hurtMarked 才会把速度同步给客户端（全局约定第 2 条）
        player.hurtMarked = true;
        if (slowFallingTicks > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, slowFallingTicks, 0, false, false, false));
        }
    }

    /**
     * 地表目的地：目标列最高非空面之上 {@code clearanceAboveSurface} 格。
     *
     * <p>WP-9（9.1.1 第 4 条）：旧实现传的是<b>绝对高度</b>（固定 250），低洼地形的列顶只有
     * 60~70 格时玩家被放在 250 高空，{@code 600 tick}（30 秒）缓降根本撑不到落地就失效，直接摔死。
     * 现在改成「相对列顶的高度差」，落点永远是脚下几十格内的空气，
     * 并且至少留 2 格站立空间，不会把人塞进山体。</p>
     */
    public static double surfaceArrivalY(ServerLevel level, int x, int z, int clearanceAboveSurface) {
        int columnTop = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        double target = columnTop + Math.max(2, clearanceAboveSurface);
        return Math.min(target, level.getMaxBuildHeight() - 4);
    }

    /** 用云端（未加载）维度做一次落点体检时的调试输出。 */
    public static Map<String, Object> describe(ServerLevel level, BlockPos pos) {
        Map<String, Object> info = new HashMap<>();
        info.put("pos", pos);
        info.put("chunkLoaded", level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4));
        info.put("top", level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()));
        return info;
    }
}
