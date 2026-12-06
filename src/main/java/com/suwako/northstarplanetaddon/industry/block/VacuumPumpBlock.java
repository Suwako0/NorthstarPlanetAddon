package com.suwako.northstarplanetaddon.industry.block;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity;
import com.suwako.northstarplanetaddon.industry.menu.VacuumPumpMenu;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 真空装置（需求 2.1）。
 *
 * <p>动力从 {@code FACING} 的反面接入；{@code FACING} 就是吸气口朝向。
 * 旋转轴 = {@code FACING.getAxis()}。</p>
 *
 * <p>{@link #POWERED} 是<b>开关</b>状态（只由方块实体在开关切换时写回）：模型/贴图靠它区分开/关
 * （需求 3.1.1「方块模型/贴图必须区分开关开启和关闭两种状态」）。它不是动力状态 —— 没有动力时
 * 开关仍然是开的。</p>
 */
public class VacuumPumpBlock extends DirectionalKineticBlock implements IBE<VacuumPumpBlockEntity>, UiMachine {

    /** 开关（true = 允许抽真空）。与动力/运行状态无关。 */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public VacuumPumpBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING).getOpposite();
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    /**
     * 邻块变化只在「可能影响腔体」时提前重扫：变化位置落在当前真空区域内，或正好是吸气口那一格。
     * 其余邻块变化不触发 BFS，避免密集红石环境里每 tick 扫一次。
     */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.isClientSide()) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof VacuumPumpBlockEntity pump) {
            pump.onNeighborChanged(neighborPos);
        }
    }

    @Override
    public Class<VacuumPumpBlockEntity> getBlockEntityClass() {
        return VacuumPumpBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends VacuumPumpBlockEntity> getBlockEntityType() {
        return ModBlockEntities.VACUUM_PUMP.get();
    }

    /**
     * 右键路由（不再有长按）：
     * <ul>
     *   <li>手持扳手：不潜行 = 旋转，潜行 = 拆除（交给 Create 的扳手物品）；</li>
     *   <li>手持非扳手：打开界面；</li>
     *   <li>潜行 + 手持非扳手：交给原版尝试放置方块。</li>
     * </ul>
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return UiMachine.handleUseItemOn(this, stack, state, level, pos, player);
    }

    /** 打开界面（服务端；{@link UiMachine} 的唯一入口）。 */
    @Override
    public void openUi(ServerPlayer player, BlockPos pos) {
        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new VacuumPumpMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.vacuum_pump"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
    }
}
