package com.suwako.northstarplanetaddon.industry.block;

import com.mojang.serialization.MapCodec;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.menu.RefuelingDockMenu;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleStateMachine;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RefuelingDockRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleEndpointSide;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 火箭加注接口 / Rocket Refueling Dock。
 *
 * <p>整块为实心立方体：自动航线的目的地是“接口坐标的绝对坐标着陆”，
 * 火箭会落在接口正上方，因此它同时充当着陆平台。</p>
 *
 * <p>右键（与其余工业元件统一，不再有长按）：手持非扳手 = 打开界面（别名、缓存燃料、
 * 端点归属、火箭识别状态），手持扳手 = 旋转 / 潜行拆除。
 * <b>端点绑定不在方块上右键完成</b>，而是在自动航线控制器的界面里直接选择本接口。</p>
 */
public class RefuelingDockBlock extends BaseEntityBlock implements UiMachine {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<RefuelingDockBlock> CODEC = simpleCodec(RefuelingDockBlock::new);

    public RefuelingDockBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return UiMachine.handleUseItemOn(this, stack, state, level, pos, player);
    }

    @Override
    public void openUi(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof RefuelingDockBlockEntity dock)) {
            return;
        }
        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new RefuelingDockMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.refueling_dock"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
        dock.sendStatus(player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        // 接口被拆掉：注销登记表条目。
        // 若航线火箭正在飞行，不能立刻把状态打成 DISABLED 或清空端点 —— 否则强加载瞬间消失，
        // 火箭跨维度后可能落进未加载区块丢失；改为先关闭自动循环，等火箭落地后由状态机释放票据并清理该端点。
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            GlobalPos here = GlobalPos.of(level.dimension(), pos);
            var server = serverLevel.getServer();
            RefuelingDockRegistry registry = RefuelingDockRegistry.get(server);
            RefuelingDockRegistry.DockRecord record = registry.remove(here);
            if (record != null && record.routeId() != null) {
                ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
                ShuttleRouteData route = data.byId(record.routeId());
                if (route != null) {
                    if (route.state().inFlightLike()) {
                        route.setEnabled(false);
                        route.setStopAfterReturn(false);
                        data.markDirty();
                        IndustryModule.LOGGER.warn(
                                "[industry] 航线 {} 的加注接口 {} 在飞行途中被拆除：保留飞行追踪与强加载，待火箭落地后清理该端点",
                                route.routeId(), pos);
                    } else {
                        // 清空端点坐标之前必须先释放该端点的强加载票据，否则票据永久泄漏。
                        ShuttleStateMachine.releaseEndpointChunkLoading(server, route, here);
                        for (ShuttleEndpointSide side : new ShuttleEndpointSide[]{ShuttleEndpointSide.A, ShuttleEndpointSide.B}) {
                            if (here.equals(route.endpoint(side))) {
                                route.setEndpoint(side, null);
                            }
                        }
                        route.setEnabled(false);
                        route.setState(ShuttleState.DISABLED);
                        data.markDirty();
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RefuelingDockBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                           BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, ModBlockEntities.REFUELING_DOCK.get(),
                (tickLevel, tickPos, tickState, blockEntity) -> blockEntity.serverTick());
    }
}
