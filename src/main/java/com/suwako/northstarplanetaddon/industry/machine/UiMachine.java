package com.suwako.northstarplanetaddon.industry.machine;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 「有界面的工业原件」统一契约。
 *
 * <h2>右键约定（已移除长按，全部在服务端一次性判定）</h2>
 * <ul>
 *   <li><b>点按 + 手持机械动力扳手</b>：交给扳手 —— 不潜行 = <b>旋转</b>原件，潜行 = <b>拆除</b>原件；</li>
 *   <li><b>点按 + 手持非扳手（含空手）</b>：<b>打开界面</b>；</li>
 *   <li><b>点按 + 潜行 + 手持非扳手</b>：本次右键<b>不接管</b>，交给原版去尝试<b>放置方块</b>；
 *       空手时没有可放置的东西，退回打开界面。</li>
 * </ul>
 *
 * <p><b>为什么扳手不在这里自己转/拆：</b>1.21 的方块右键顺序是
 * 「物品 useOnFirst → 方块 useItemOn → 方块 useWithoutItem → 物品 useOn」。
 * 只要本接口对扳手返回 {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION}，
 * Create 的 {@code WrenchItem#useOn} 就会拿到这次交互：它自己按潜行与否分发
 * {@link IWrenchable#onWrenched}（旋转）与 {@link IWrenchable#onSneakWrenched}（拆除），
 * 音效、{@code BlockEvent.BreakEvent} 保护、动能网络重连都由 Create 负责。</p>
 *
 * <p>潜行时客户端会跳过方块交互（原版用 {@code flag1} 判定），所以「潜行 + 手持物品」这条路径
 * 在正常游玩里根本不会进到这里，原版的放置流程会照常执行。</p>
 */
public interface UiMachine extends IWrenchable {

    /** 打开界面（只在服务端调用；距离由原版的方块交互路径校验）。 */
    void openUi(ServerPlayer player, BlockPos pos);

    /**
     * 界面锚点：默认就是被点击的那一格；
     * 两格高机器覆盖成「下半格」（菜单与方块实体都在下半格）。
     */
    default BlockPos uiAnchor(BlockState state, BlockPos pos) {
        return pos;
    }

    /** 扳手旋转：水平朝向绕 Y 轴转 90°。 */
    @Override
    default BlockState getRotatedBlockState(BlockState state, Direction targetedFace) {
        return rotateHorizontally(state);
    }

    /**
     * 水平朝向绕 Y 轴顺时针转 90°。
     *
     * <p>这些元件都只能水平放置，所以不管扳手点的是哪一面，都按「俯视顺时针」转，
     * 玩家不用记「点侧面才是转」这种隐藏规则。</p>
     *
     * <p><b>朝上 / 朝下的机器也要能转</b>：{@link Direction#getClockWise()} 对竖直方向会抛异常，
     * 以前的实现直接把竖直朝向「原样返回」，于是朝天的机器怎么扳都纹丝不动。
     * 现在把竖直朝向折回水平面（上 → 北、下 → 南），再继续按顺时针序列走：
     * 玩家扳一次就离开竖直朝向，之后是正常的四向循环。</p>
     */
    static BlockState rotateHorizontally(BlockState state) {
        if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction facing = state.getValue(BlockStateProperties.FACING);
            Direction next = switch (facing) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                default -> facing.getClockWise();
            };
            return state.setValue(BlockStateProperties.FACING, next);
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing.getClockWise());
        }
        return state;
    }

    /** 机械动力扳手：用注册名判断，避免编译期依赖 Create 的物品常量。 */
    static boolean isWrench(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && "create".equals(key.getNamespace()) && "wrench".equals(key.getPath());
    }

    /**
     * 右键路由：每个元件的 {@code useItemOn} 直接转发到这里。
     *
     * <p>所有分支都只依赖「手持物 + 是否潜行」，没有计时、没有客户端状态，
     * 所以单人/多人、客户端预测与服务端权威看到的结果一致。</p>
     */
    static ItemInteractionResult handleUseItemOn(UiMachine machine, ItemStack stack, BlockState state,
                                                 Level level, BlockPos pos, Player player) {
        // 扳手在任意一只手都算「手持扳手」：主手空着、副手拿扳手时，主手这次调用要让给副手。
        boolean holdingWrench = isWrench(stack) || (stack.isEmpty() && isWrench(player.getOffhandItem()));
        if (holdingWrench) {
            // 交给 Create 的 WrenchItem#useOn：不潜行 = 旋转，潜行 = 拆除。
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player.isShiftKeyDown() && !stack.isEmpty()) {
            // 潜行 + 手持别的物品：不吃掉这次右键，让原版走「放置方块 / 使用物品」。
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // 不潜行（拿什么都是开界面）；潜行 + 空手没有可放置的东西，同样退回开界面。
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            machine.openUi(serverPlayer, machine.uiAnchor(state, pos));
        }
        return ItemInteractionResult.SUCCESS;
    }
}
