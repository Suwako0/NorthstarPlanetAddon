package com.suwako.northstarplanetaddon.industry.block;

import com.mojang.serialization.MapCodec;
import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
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
 * 自动航线控制器 / Shuttle Controller。
 *
 * <p>之所以是一个独立方块而不是 Northstar 火箭核心的扩展页：{@code RocketStationMenu}
 * 继承自 Create 的 {@code MenuBase<RocketStationHolder>}，扩展点与数据槽都被占用，
 * 强行加页签需要改动 Northstar 菜单类；规格书 §3.1 明确允许这种退路。</p>
 *
 * <p>控制器<b>不</b>参与状态机推进：它只是航线数据的配置与显示窗口。</p>
 */
public class ShuttleControllerBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<ShuttleControllerBlock> CODEC = simpleCodec(ShuttleControllerBlock::new);

    public ShuttleControllerBlock(Properties properties) {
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
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof ShuttleControllerBlockEntity controller)) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.CONSUME;
        }

        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new ShuttleControllerMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.shuttle_controller"));
        serverPlayer.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
        controller.sendStatusToViewers();
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        // 控制器被破坏/替换时暂停航线：方块没了就没有界面可以再关掉它。
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            ShuttleRouteSavedData data = ShuttleRouteSavedData.get(serverLevel.getServer());
            ShuttleRouteData route = data.byController(GlobalPos.of(level.dimension(), pos));
            if (route != null) {
                route.setEnabled(false);
                route.setState(ShuttleState.DISABLED);
                data.markDirty();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShuttleControllerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                           BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, ModBlockEntities.SHUTTLE_CONTROLLER.get(),
                (tickLevel, tickPos, tickState, blockEntity) -> {
                    // 只做 10 tick 一次的状态推送，代价可忽略。
                    if (tickLevel.getGameTime() % 10L == 0L) {
                        blockEntity.serverTick();
                    }
                });
    }
}
