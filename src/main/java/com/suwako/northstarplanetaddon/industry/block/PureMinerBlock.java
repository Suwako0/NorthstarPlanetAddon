package com.suwako.northstarplanetaddon.industry.block;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import com.suwako.northstarplanetaddon.industry.blockentity.PureMinerBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.menu.PureMinerMenu;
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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 纯净集矿器（需求 3.1.4）。
 *
 * <p>单体 1×1×1 方块；{@code FACING} = 物品输出侧，动力从<b>侧面</b>接入。</p>
 *
 * <p><b>旋转轴必须与接轴面同轴</b>：Create 的传动传播读的是 {@link #getRotationAxis(BlockState)}，
 * 而「侧面」是 FACING 的垂直方向。如果接轴面在 X 轴方向而 {@code getRotationAxis} 返回
 * {@code Axis.Y}，轴会以为自己在竖直方向上旋转，传播与应力方向都会错。因此两者统一由
 * {@link #rotationAxisOf(BlockState)} 推导：FACING 的水平垂直轴。</p>
 *
 * <p>整台机器只有一个方块实体：物品、缓存、动力臂锚点都在这一格。钻头是静态方块模型的一部分，
 * 不再由额外的 BER 叠加，避免 1×1×1 方块里出现两套钻头。</p>
 */
public class PureMinerBlock extends DirectionalKineticBlock implements IBE<PureMinerBlockEntity>, UiMachine {

    public PureMinerBlock(Properties properties) {
        super(properties);
    }

    /** 侧面接轴：FACING 的垂直方向（两格高时代的「侧面」语义保留）。 */
    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        // 模型上只有一面有应力接口（模型 +X 面的驱动座：east_drive_hub / east_drive_pipe_axle /
        // east_drive_outer_ring 全部贴在 x=15.79..15.95）。转到世界坐标就是 FACING 的顺时针那一面。
        // 原来写成「face.getAxis() == rotationAxisOf(state)」，同轴的两个面（正面与背面）都能接轴 ——
        // 和模型对不上，已改成只认这一个面。
        return face == state.getValue(FACING).getClockWise();
    }

    /** 旋转轴 = FACING 的水平垂直轴（与 {@link #hasShaftTowards} 的接轴面同轴）。 */
    @Override
    public Axis getRotationAxis(BlockState state) {
        return rotationAxisOf(state);
    }

    /** FACING 必需是水平方向，因此 {@code getClockWise()} 安全。 */
    private static Axis rotationAxisOf(BlockState state) {
        return state.getValue(FACING).getClockWise().getAxis();
    }

    /**
     * 单体机器只能水平朝向。玩家朝着脚下/头顶放置时，把 FACING 改成水平反方向，
     * 避免出现 {@code facing=up/down} 这种没有物理意义的朝向。
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            return null;
        }
        if (state.hasProperty(FACING) && state.getValue(FACING).getAxis() == Axis.Y) {
            state = state.setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        return state;
    }

    @Override
    public Class<PureMinerBlockEntity> getBlockEntityClass() {
        return PureMinerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PureMinerBlockEntity> getBlockEntityType() {
        return ModBlockEntities.PURE_MINER.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return getBlockEntityType().create(pos, state);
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
                (containerId, inventory, p) -> new PureMinerMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.pure_miner"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /**
     * 不让这台机器的模型参与「整面剔除」。
     *
     * <p>模型只有 1×1×1 的占地，但四个腿之间是透空的，并不是一个完整的实心立方体。
     * 默认的碰撞/遮挡形状是满方块，贴着墙或床放置时，Minecraft 会把朝向邻块的那一整面
     * 模型的 quad 全部剔掉，看起来就像邻块的贴图「穿透」进了机器。把遮挡形状设为空后，
     * 面剔除会走「不剔除」分支；配合模型向方块中心内缩 0.05，避免与邻块面共面闪烁。</p>
     */
    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }
}
