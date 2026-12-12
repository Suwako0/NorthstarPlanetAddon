package com.suwako.northstarplanetaddon.mercury.item;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.List;

/**
 * 钨锚钉的物品形态（水星设计案 2.4）。
 *
 * <p>钨锚钉是墨丘利战的「路障」：冲刺撞上去会被刹停 + 硬直 2 秒 + 破防，锚钉自己碎掉。
 * 全场同时最多 8 枚（按玩家周围 24 格内的锚钉计数），撞碎后要补 —— 这是墨丘利战的核心乐趣：
 * <b>在 24 格场地里用钉子做迷宫</b>。</p>
 *
 * <h2>为什么按区块段扫（WP-4.2）</h2>
 * <p>原来的实现是 {@code BlockPos.betweenClosedStream(±24, ±8, ±24)} 再逐格 {@code getBlockState}：
 * <b>每次右键 40,817 次方块查询</b>，是这场 Boss 战里最贵的一次单点开销（右键还会被按住连发）。
 * 现在改成两级过滤：</p>
 * <ol>
 *   <li>只遍历<b>已加载</b>的区块（不为了数钉子去加载世界）；</li>
 *   <li>每个 16³ 段先用 {@code maybeHas} 查调色板 —— 不含锚钉的段（绝大多数）一次比较就跳过，
 *       剩下的才逐格验证。</li>
 * </ol>
 * <p>结果完全等价（同样只数 24×8×24 范围里的锚钉），耗时下降一个数量级以上。</p>
 */
public class TungstenAnchorPinItem extends BlockItem {

    /** 同一场地内同时存在的锚钉上限。 */
    public static final int MAX_PINS = 8;

    /** 计数半径（水平 24 格、垂直 8 格）。 */
    private static final int COUNT_RADIUS = 24;
    private static final int COUNT_HEIGHT = 8;

    public TungstenAnchorPinItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** 用途（刹停冲刺 + 破防）与同时存在上限，都写进 tooltip。 */
    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.tungsten_anchor_pin",
                        MAX_PINS)
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide() && context.getPlayer() != null) {
            BlockPos origin = context.getClickedPos();
            int existing = countPins(level, origin);
            if (existing >= MAX_PINS) {
                context.getPlayer().displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.anchor_pin.limit", MAX_PINS)
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
        }
        return super.useOn(context);
    }

    /** 统计 {@code origin} 周围 24×8×24 范围内的钨锚钉数量（只扫已加载区块里的非空段）。 */
    private static int countPins(Level level, BlockPos origin) {
        Block pin = MNABlocks.TUNGSTEN_ANCHOR_PIN.get();
        int minX = origin.getX() - COUNT_RADIUS;
        int maxX = origin.getX() + COUNT_RADIUS;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - COUNT_HEIGHT);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + COUNT_HEIGHT);
        int minZ = origin.getZ() - COUNT_RADIUS;
        int maxZ = origin.getZ() + COUNT_RADIUS;
        if (minY > maxY) {
            return 0;
        }

        int count = 0;
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                // 不为了数钉子而加载区块：最后一个参数 false = 未加载就返回 null。
                if (!(level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) {
                    continue;
                }
                count += countInChunk(chunk, pin, chunkX, chunkZ, minX, maxX, minY, maxY, minZ, maxZ);
            }
        }
        return count;
    }

    /** 在一个区块里逐段过滤：调色板里没有锚钉的段直接跳过。 */
    private static int countInChunk(LevelChunk chunk, Block pin, int chunkX, int chunkZ,
                                    int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        int chunkOriginX = chunkX << 4;
        int chunkOriginZ = chunkZ << 4;
        int count = 0;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            // 调色板级过滤：这一整段都没有锚钉时，4096 次逐格读取全部省掉。
            if (!section.getStates().maybeHas(state -> state.is(pin))) {
                continue;
            }
            int sectionOriginY = chunk.getSectionYFromSectionIndex(index) << 4;
            if (sectionOriginY + 15 < minY || sectionOriginY > maxY) {
                continue;
            }
            for (int localX = 0; localX < 16; localX++) {
                int worldX = chunkOriginX + localX;
                if (worldX < minX || worldX > maxX) {
                    continue;
                }
                for (int localZ = 0; localZ < 16; localZ++) {
                    int worldZ = chunkOriginZ + localZ;
                    if (worldZ < minZ || worldZ > maxZ) {
                        continue;
                    }
                    for (int localY = 0; localY < 16; localY++) {
                        int worldY = sectionOriginY + localY;
                        if (worldY < minY || worldY > maxY) {
                            continue;
                        }
                        BlockState state = section.getBlockState(localX, localY, localZ);
                        if (state.is(pin)) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }
}
