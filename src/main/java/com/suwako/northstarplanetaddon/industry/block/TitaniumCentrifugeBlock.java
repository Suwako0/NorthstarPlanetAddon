package com.suwako.northstarplanetaddon.industry.block;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.UiMachine;
import com.suwako.northstarplanetaddon.industry.menu.TitaniumCentrifugeMenu;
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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 钛离心机（需求 3.3）。
 *
 * <p><b>单格方块（1×1×1）。</b>早期版本是上下两格高（{@code TwoPartMachineBlock} + 上半格动能中继），
 * 现在改成和真空装置一致的单元件：</p>
 *
 * <ul>
 *   <li>{@code FACING} = 观察窗（正圆舷窗）朝向，也是转子自转轴；</li>
 *   <li>动力从 {@code FACING} 的反面（背面驱动轮毂）接入，旋转轴 = {@code FACING.getAxis()}；</li>
 *   <li>不设最低转速门槛（需求禁止）；</li>
 *   <li>转子 = {@code titanium_centrifuge_rotor.json}，由 {@code TitaniumCentrifugeRenderer} 绘制。</li>
 * </ul>
 */
public class TitaniumCentrifugeBlock extends DirectionalKineticBlock implements IBE<TitaniumCentrifugeBlockEntity>, UiMachine {

    public TitaniumCentrifugeBlock(Properties properties) {
        super(properties);
    }

    /** 只认一个面：{@code FACING} 的反面（背面轮毂）。 */
    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING).getOpposite();
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public Class<TitaniumCentrifugeBlockEntity> getBlockEntityClass() {
        return TitaniumCentrifugeBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends TitaniumCentrifugeBlockEntity> getBlockEntityType() {
        return ModBlockEntities.TITANIUM_CENTRIFUGE.get();
    }

    /** 右键路由：扳手旋转/拆除，非扳手开界面，潜行非扳手交给原版放置。 */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return UiMachine.handleUseItemOn(this, stack, state, level, pos, player);
    }

    /** 打开界面（服务端；{@link UiMachine} 的唯一入口）。 */
    @Override
    public void openUi(ServerPlayer player, BlockPos pos) {
        MenuProvider provider = new SimpleMenuProvider(
                (containerId, inventory, p) -> new TitaniumCentrifugeMenu(containerId, inventory, pos),
                Component.translatable("block.northstar_planet_addon.titanium_centrifuge"));
        player.openMenu(provider, buffer -> buffer.writeBlockPos(pos));
    }
}
