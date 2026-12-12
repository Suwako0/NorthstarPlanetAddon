package com.suwako.northstarplanetaddon.industry.block;

import com.mojang.serialization.MapCodec;
import com.suwako.northstarplanetaddon.industry.blockentity.VacuumSensorBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 真空传感器（需求 2.1 / 3.1.2）。
 *
 * <p>红石信号源，行为参考拉杆：{@link #FACING} 是<b>贴合面</b>（它所贴着的那个方块的方向），
 * 当所在格子处于真空环境时，向贴合的方块输出 15 级信号（{@link #getSignal} / {@link #getDirectSignal}），
 * 否则输出 0。方块外形不足一整格（贴在墙上的一个小探头）。</p>
 */
public class VacuumSensorBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** 处于真空（= 正在输出 15 级信号）。由方块实体在状态变化时写回。 */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public static final MapCodec<VacuumSensorBlock> CODEC = simpleCodec(VacuumSensorBlock::new);

    // 模型是「贴在北面墙上」的探头面板（见 models/block/vacuum_sensor.json），其余朝向按 y 旋转得到。
    // 包围盒必须跟模型实际几何一致：板 1..15 × 1..15 × z 0..1，传感器桶到 z≈4.4，杠杆底端到 z=4。
    private static final VoxelShape SHAPE_NORTH = box(1.0D, 1.0D, 0.0D, 15.0D, 15.0D, 5.0D);
    private static final VoxelShape SHAPE_SOUTH = box(1.0D, 1.0D, 11.0D, 15.0D, 15.0D, 16.0D);
    private static final VoxelShape SHAPE_EAST = box(11.0D, 1.0D, 1.0D, 16.0D, 15.0D, 15.0D);
    private static final VoxelShape SHAPE_WEST = box(0.0D, 1.0D, 1.0D, 5.0D, 15.0D, 15.0D);

    public VacuumSensorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, POWERED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clickedFace = context.getClickedFace();
        // FACING = 贴合面 = 它贴着的那个方块所在的方向。
        Direction facing = clickedFace.getAxis().isHorizontal()
                ? clickedFace.getOpposite()
                : context.getHorizontalDirection();
        BlockState state = defaultBlockState().setValue(FACING, facing).setValue(POWERED, false);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing);
        return level.getBlockState(support).isFaceSturdy(level, support, facing.getOpposite());
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.isClientSide()) {
            return;
        }
        if (!state.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
            return;
        }
        // 邻块变化后立刻复核一次红石状态（探头的贴合方块可能被换掉了）。
        if (level.getBlockEntity(pos) instanceof VacuumSensorBlockEntity sensor) {
            sensor.requestImmediateCheck();
        }
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    /** 处于真空时向所有方向输出 15 级（参考拉杆 / Northstar 氧气检测器）。 */
    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    /**
     * 只有朝向贴合面那一侧给直通信号（参考拉杆：能量从贴合面灌进它所贴着的方块）。
     *
     * <p><b>方向约定</b>：{@code FACING} 是「从传感器指向它贴着的方块」的方向
     * （见 {@link #getStateForPlacement}：{@code clickedFace.getOpposite()}），
     * 而 {@code getDirectSignal} 收到的 {@code direction} 是「从发问的方块指向本方块」，
     * 所以贴合面收到直通信号的条件是 {@code FACING.getOpposite() == direction}。
     * 旧实现写成 {@code FACING == direction}，方向反了 → 传感器只在<a>背面</a>给直通信号，
     * 贴在墙上的红石线取不到电。</p>
     */
    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) && state.getValue(FACING).getOpposite() == direction ? 15 : 0;
    }

    /**
     * 传感器被拆 / 被替换时，如果它正在输出信号，必须让贴合面与自身周围重新求一次红石。
     *
     * <p>否则拆掉通电的传感器后，远处那条被它点亮的红石线会一直亮着（幽灵信号）。</p>
     */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && state.hasProperty(POWERED) && state.getValue(POWERED)) {
            Direction facing = state.getValue(FACING);
            level.updateNeighborsAt(pos, state.getBlock());
            level.updateNeighborsAt(pos.relative(facing), state.getBlock());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VacuumSensorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, ModBlockEntities.VACUUM_SENSOR.get(),
                (tickLevel, tickPos, tickState, blockEntity) -> blockEntity.serverTick());
    }
}
