package com.suwako.northstarplanetaddon.industry.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import com.simibubi.create.foundation.block.IBE;
import com.suwako.northstarplanetaddon.industry.blockentity.OrbitalSiloBlockEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 轨道发射井（1×1×1 Create 动力机械方块，规格书 §1.3）。
 *
 * <ul>
 *   <li>底部与四侧可接传动轴 / 啮合齿轮，顶面为发射口（不可接轴）；</li>
 *   <li>只接受标签 {@code #northstar_planet_addon:orbital_payloads} 内的载荷物品
 *       （穿甲弹头 / 照明弹），玩家手持载荷右键也可手动塞入；</li>
 *   <li>必须置于玩家自建的 3×3×3 空心发射井底部正中，且井口（y+3）露天才能发射；</li>
 *   <li>可放置于任意维度。</li>
 * </ul>
 */
public class OrbitalSiloBlock extends KineticBlock implements IBE<OrbitalSiloBlockEntity>, ICogWheel {

    public OrbitalSiloBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return Axis.Y;
    }

    /** 底部与四侧可接传动轴，顶面为发射口。 */
    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face != Direction.UP;
    }

    @Override
    public Class<OrbitalSiloBlockEntity> getBlockEntityClass() {
        return OrbitalSiloBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends OrbitalSiloBlockEntity> getBlockEntityType() {
        return ModBlockEntities.ORBITAL_SILO.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return getBlockEntityType().create(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (player.isShiftKeyDown() || !stack.is(ModTags.Items.ORBITAL_PAYLOADS)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof OrbitalSiloBlockEntity silo)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (silo.tryInsertOnePayloadFromPlayer(stack, player.hasInfiniteMaterials())) {
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.85F, 1.15F);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
