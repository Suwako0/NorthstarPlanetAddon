package com.suwako.northstarplanetaddon.industry.block;

import com.lightning.northstar.contraption.rocket.RocketContraptionEntity;
import com.mojang.serialization.MapCodec;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.ShuttleControllerBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.menu.ShuttleControllerMenu;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.controller.ShuttleStateMachine;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleRouteSavedData;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleState;
import com.suwako.northstarplanetaddon.industry.shuttle.integration.NorthstarRocketAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
 * 自动航线控制器 / Shuttle Controller。
 *
 * <p>之所以是一个独立方块而不是 Northstar 火箭核心的扩展页：{@code RocketStationMenu}
 * 继承自 Create 的 {@code MenuBase<RocketStationHolder>}，扩展点与数据槽都被占用，
 * 强行加页签需要改动 Northstar 菜单类；规格书 §3.1 明确允许这种退路。</p>
 *
 * <p>控制器<b>不</b>参与状态机推进：它只是航线数据的配置与显示窗口。</p>
 *
 * <p>右键与其他工业元件统一（不再有长按）：手持非扳手 = 打开界面；手持扳手 = 旋转 / 潜行拆除。</p>
 */
public class ShuttleControllerBlock extends BaseEntityBlock implements UiMachine {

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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return UiMachine.handleUseItemOn(this, stack, state, level, pos, player);
    }

    @Override
    public void openUi(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof ShuttleControllerBlockEntity controller)) {
            return;
        }
        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new ShuttleControllerMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.shuttle_controller"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
        controller.sendStatusToViewers();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        // 控制器被破坏/替换时处理航线：方块没了就没有界面可以再关掉它。
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            MinecraftServer server = serverLevel.getServer();
            ShuttleRouteSavedData data = ShuttleRouteSavedData.get(server);
            ShuttleRouteData route = data.byController(GlobalPos.of(level.dimension(), pos));
            if (route != null) {
                // 先记下「飞行中」这个事实：下面会把状态改成 DISABLED，改完就看不出来了。
                boolean inFlight = route.state().inFlightLike() || isFlightInProgress(server, route);
                if (inFlight && !route.state().inFlightLike()) {
                    // WP-9（9.2.1）：状态字段说「不在飞」、实体其实还在飞时，先把状态刷成 IN_FLIGHT。
                    // 否则下一 tick ShuttleStateMachine 看到
                    // `pendingCleanupAfterLanding() && !state().inFlightLike()` 就会立刻 discardRoute，
                    // 强加载票据跟着消失，落在半空的火箭再也没人管（也不会在落地后自动清理）。
                    route.setState(ShuttleState.IN_FLIGHT);
                    data.markDirty();
                }

                // 顺便把装卸平台绑定解除：控制器没了，平台不该继续声称"被绑定"。
                // 注意**不要**在这里清 route.loadingPlatformPos()：清理时要靠它释放平台那一格的
                // 强加载票据，清早了就再也找不到那个区块了（成了永久占用）。
                GlobalPos platform = route.loadingPlatformPos();
                if (platform != null) {
                    RocketLoadingPlatformRegistry.get(server).unbind(platform, GlobalPos.of(level.dimension(), pos));
                }

                if (inFlight) {
                    // 火箭还在飞 / 原生倒计时中：立刻删数据会让它落到另一个维度后再没人管，
                    // 强加载票据也一起消失（实体可能跟着丢）。记标记，等落地后由状态机清理。
                    route.setPendingCleanupAfterLanding(true);
                    route.setEnabled(false);
                    data.markDirty();
                    IndustryModule.LOGGER.warn(
                            "[industry] 航线 {} 的控制器在飞行途中被拆除：保留航线数据与强加载，待火箭落地后自动清理",
                            route.routeId());
                } else {
                    // 地面状态：立刻清理 —— 释放强加载票据、解除接口绑定、清火箭快照、删除航线数据。
                    ShuttleStateMachine.discardRoute(server, data, route);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * 状态字段说“不在飞”，但真实火箭可能还挂在 Northstar 的倒计时/飞行里
     * （例如玩家点重试把状态刷回 DISABLED）。这里以实体实际状态为准再确认一次。
     */
    private static boolean isFlightInProgress(MinecraftServer server, ShuttleRouteData route) {
        RocketContraptionEntity rocket = NorthstarRocketAdapter.findByUuid(server, route.rocketIdentity());
        return rocket != null && !NorthstarRocketAdapter.isLanded(rocket);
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
                (tickLevel, tickPos, tickState, blockEntity) -> blockEntity.serverTick());
    }
}
