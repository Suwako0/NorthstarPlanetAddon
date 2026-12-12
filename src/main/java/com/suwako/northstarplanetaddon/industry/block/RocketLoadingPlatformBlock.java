package com.suwako.northstarplanetaddon.industry.block;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.item.ItemHelper;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.menu.RocketLoadingPlatformMenu;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.shuttle.data.RocketLoadingPlatformRegistry;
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
 * 火箭装卸平台 / Rocket Loading Platform。
 *
 * <p>放在自动航线控制器<b>相邻</b>方块时自动绑定（参见 {@link RocketLoadingPlatformRegistry}），
 * 用来在火箭停靠期间把「物品保险库」里的东西卸进自己的缓存、或把缓存里的物品装进保险库。</p>
 *
 * <p>右键与其它工业元件统一：手持非扳手 = 打开界面（模式 / 等待时长 / 绑定情况 / 进度），
 * 手持扳手 = 旋转 / 潜行拆除。</p>
 */
public class RocketLoadingPlatformBlock extends BaseEntityBlock implements UiMachine {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<RocketLoadingPlatformBlock> CODEC = simpleCodec(RocketLoadingPlatformBlock::new);

    public RocketLoadingPlatformBlock(Properties properties) {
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
        if (!(player.level().getBlockEntity(pos) instanceof RocketLoadingPlatformBlockEntity platform)) {
            return;
        }
        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new RocketLoadingPlatformMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.rocket_loading_platform"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
        platform.sendStatus(player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            // 平台被拆：先把它缓存里的东西吐出来（否则这 9 格物品随方块实体一起消失 = 吞物），
            // 再注销绑定表条目 —— 控制器检测不到平台，自动回到原始流程。
            if (serverLevel.getBlockEntity(pos) instanceof RocketLoadingPlatformBlockEntity platform) {
                ItemHelper.dropContents(serverLevel, pos, platform.cache());
            }
            GlobalPos here = GlobalPos.of(level.dimension(), pos);
            RocketLoadingPlatformRegistry registry = RocketLoadingPlatformRegistry.get(serverLevel.getServer());
            registry.remove(here);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RocketLoadingPlatformBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                           BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, ModBlockEntities.ROCKET_LOADING_PLATFORM.get(),
                (tickLevel, tickPos, tickState, blockEntity) -> blockEntity.serverTick());
    }
}
