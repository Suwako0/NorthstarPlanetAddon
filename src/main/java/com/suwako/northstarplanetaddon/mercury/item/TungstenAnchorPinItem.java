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

/**
 * 钨锚钉的物品形态（水星设计案 2.4）。
 *
 * <p>钨锚钉是墨丘利战的「路障」：冲刺撞上去会被刹停 + 硬直 2 秒 + 破防，锚钉自己碎掉。
 * 全场同时最多 8 枚（按玩家周围 24 格内的锚钉计数），撞碎后要补 —— 这是墨丘利战的核心乐趣：
 * <b>在 24 格场地里用钉子做迷宫</b>。</p>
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

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!level.isClientSide() && context.getPlayer() != null) {
            BlockPos origin = context.getClickedPos();
            Block pin = MNABlocks.TUNGSTEN_ANCHOR_PIN.get();
            int existing = (int) BlockPos.betweenClosedStream(
                            origin.offset(-COUNT_RADIUS, -COUNT_HEIGHT, -COUNT_RADIUS),
                            origin.offset(COUNT_RADIUS, COUNT_HEIGHT, COUNT_RADIUS))
                    .filter(pos -> level.getBlockState(pos).is(pin))
                    .count();
            if (existing >= MAX_PINS) {
                context.getPlayer().displayClientMessage(Component.translatable(
                        "message.northstar_planet_addon.anchor_pin.limit", MAX_PINS)
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
        }
        return super.useOn(context);
    }
}
