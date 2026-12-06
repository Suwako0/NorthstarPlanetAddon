package com.suwako.northstarplanetaddon.industry.machine;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 1×N×1 竖直两格方块的公共基类（钛离心机、纯净集矿器用）。
 *
 * <p>契约（PLAN §2.2）：</p>
 * <ul>
 *   <li>{@code FACING} 来自 {@link DirectionalKineticBlock}，语义由子类定义
 *       （离心机 = 输出侧，集矿器 = 物品输出侧）；</li>
 *   <li>动力轴一律从「背面 / 侧面」接入，具体判定在各子类的 {@code hasShaftTowards}；</li>
 *   <li>上、下两格共用同一个方块与同一个 BlockEntity 类型，只有 {@code HALF} 不同。</li>
 * </ul>
 *
 * <p>两格联动（全部在服务端完成，客户端只看到方块变化）：</p>
 * <ul>
 *   <li>放置：上半格空间不足时拒绝放置；成功时由 {@link #setPlacedBy} 落下上半格；</li>
 *   <li>玩家破坏任一半：两半一起消失，且<b>只掉一份</b>（掉落表里只有 {@code half=lower} 的池，
 *       所以破坏上半格时要「带掉落」地摧毁下半格，破坏下半格时静默移除上半格）；</li>
 *   <li>非玩家破坏（活塞 / 指令 / 爆炸）：{@link #onRemove} 里补掉另一半，避免留下悬空的上半格；</li>
 *   <li>扳手：<b>旋转</b>时两半一起转（{@link #onWrenched}），<b>拆除</b>时统一从下半格拆
 *       （{@link #onSneakWrenched}）——否则点上半格只拆掉半台机器、还拿不到掉落。</li>
 * </ul>
 */
public abstract class TwoPartMachineBlock extends DirectionalKineticBlock {

    /** 上下半格（复用原版的双格属性，状态名为 {@code half}，值 {@code lower}/{@code upper}）。 */
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    protected TwoPartMachineBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF);
        super.createBlockStateDefinition(builder);
    }

    /**
     * 放置：只允许放在「上方一格可替换」的位置，落下的上半格由 {@link #setPlacedBy} 补。
     *
     * <p>两格高的机器只能水平朝向（{@code facing=up/down} 没有物理意义），
     * 所以垂直朝向在这里被改成玩家看向的水平反方向。</p>
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            return null;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        // 上方一格必须存在（不能贴着建筑高度上限放）。
        if (level.isOutsideBuildHeight(pos.above())) {
            return null;
        }
        if (!level.getBlockState(pos.above()).canBeReplaced(context)) {
            return null;
        }
        if (state.hasProperty(FACING) && state.getValue(FACING).getAxis() == Direction.Axis.Y) {
            state = state.setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        return state.setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) {
            return;
        }
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER),
                Block.UPDATE_ALL | Block.UPDATE_NEIGHBORS);
    }

    /**
     * 玩家破坏上半格：把下半格「带掉落」地摧毁（掉落表只有 {@code half=lower} 的池，命中一次）。
     *
     * <p>破坏下半格时这里什么都不做 —— 由 {@link #onRemove} 静默移除上半格，
     * 这样「下半格自己」的掉落仍然由 {@code ServerPlayerGameMode#destroyBlock} 的
     * {@code playerDestroy} 走完整掉落表（若在这里提前移除下半格，那条路径就再也拿不到掉落了）。</p>
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && state.hasProperty(HALF) && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos otherPos = otherHalf(state, pos);
            BlockState otherState = level.getBlockState(otherPos);
            if (otherState.is(this) && otherState.hasProperty(HALF)
                    && otherState.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.destroyBlock(otherPos, !player.isCreative());
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /**
     * 非玩家路径的兜底：方块被替换/被活塞推掉时，同样把另一半一起清掉，不留悬空上半格。
     *
     * <p>{@link SmartBlockEntity#destroy()} 也必须在这里调用 —— Create 的机器靠它释放行为并掉落内部缓存
     * （钛离心机的输入 / 输出槽在 BE 的 {@code destroy()} 里丢出）。</p>
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof SmartBlockEntity smartBlockEntity) {
                smartBlockEntity.destroy();
            }
            if (!level.isClientSide() && state.hasProperty(HALF)) {
                BlockPos otherPos = otherHalf(state, pos);
                BlockState otherState = level.getBlockState(otherPos);
                if (otherState.is(this) && otherState.hasProperty(HALF)
                        && otherState.getValue(HALF) != state.getValue(HALF)) {
                    level.removeBlock(otherPos, false);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /**
     * 扳手旋转：两半必须一起转。
     *
     * <p>默认的 {@link IWrenchable#onWrenched} 只改被点的那一格 —— 对两格高机器会让上下朝向
     * 错开（模型、接轴面、{@code getRotationAxis} 全部不一致）。这里以下半格为锚点，
     * 用 {@link KineticBlockEntity#switchToBlockState} 同时切换两半，顺带让动能网络重新接线。</p>
     */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos lower = lowerPos(state, context.getClickedPos());
        BlockState lowerState = level.getBlockState(lower);
        if (!lowerState.is(this)) {
            return InteractionResult.PASS;
        }
        BlockState rotatedLower = UiMachine.rotateHorizontally(lowerState);
        if (rotatedLower == lowerState) {
            // 朝向竖直时没有可转的 90°：吃掉这次右键，别再落到副手去开界面。
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            KineticBlockEntity.switchToBlockState(level, lower, rotatedLower);
            BlockPos upper = lower.above();
            BlockState upperState = level.getBlockState(upper);
            if (upperState.is(this)) {
                KineticBlockEntity.switchToBlockState(level, upper, UiMachine.rotateHorizontally(upperState));
            }
            IWrenchable.playRotateSound(level, lower);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 扳手拆除：统一按下半格拆。
     *
     * <p>掉落表只有 {@code half=lower} 的池，直接拆上半格会「整台机器消失但不掉物品」；
     * 这里把交互上下文挪到下半格再拆（掉落、{@code BreakEvent}、音效都按 Create 默认拆除的语义），
     * {@link #onRemove} 会顺手清掉上半格。</p>
     */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (isLower(state)) {
            return dismantle(state, context);
        }
        Level level = context.getLevel();
        BlockPos lower = context.getClickedPos().below();
        BlockState lowerState = level.getBlockState(lower);
        if (!lowerState.is(this)) {
            return InteractionResult.PASS;
        }
        UseOnContext lowerContext = new UseOnContext(
                context.getPlayer(),
                context.getHand(),
                new BlockHitResult(context.getClickLocation(), context.getClickedFace(), lower, context.isInside()));
        return dismantle(lowerState, lowerContext);
    }

    /**
     * 与 {@link IWrenchable#onSneakWrenched} 的默认实现一致，只是允许我们指定要拆的那一格
     * （{@code IWrenchable.super} 在「超类已经继承了该接口」时不能写）。
     */
    private static InteractionResult dismantle(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            return InteractionResult.SUCCESS;
        }
        if (player != null && !player.isCreative()) {
            Block.getDrops(state, serverLevel, pos, level.getBlockEntity(pos), player, context.getItemInHand())
                    .forEach(drop -> player.getInventory().placeItemBackInInventory(drop));
        }
        state.spawnAfterBreak(serverLevel, pos, ItemStack.EMPTY, true);
        level.destroyBlock(pos, false);
        IWrenchable.playRemoveSound(level, pos);
        return InteractionResult.SUCCESS;
    }

    /** 同一台机器的另一半坐标。 */
    public static BlockPos otherHalf(BlockState state, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
    }

    /** 属于同一台机器的「下半格」坐标（BE 与渲染统一用下半格做锚点）。 */
    public static BlockPos lowerPos(BlockState state, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
    }

    public static boolean isLower(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER;
    }
}
