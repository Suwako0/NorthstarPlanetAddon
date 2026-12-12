package com.suwako.northstarplanetaddon.mercury.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * 钨加热板（水星设计案 2.4「战斗道具」）。
 *
 * <p>放下的是一块冷板；用打火石 / 火焰弹点火后进入 {@code lit=true} 状态，工作 30 秒后自己熄灭。
 * 它是雅努斯<b>夜面</b>的热源：{@code TemperatureField} 只认「被点着」的加热板，
 * 所以「点火 → 破防 → 打完 → 他切昼面」这条节奏是玩家按出来的，不是自动触发的。</p>
 *
 * <p>点火要付代价（WP-4.2）：火焰弹消耗 1 个、打火石扣 1 点耐久；方块本身在 {@code lit} 时
 * 发出 13 级光照（见 {@code MNABlocks} 的注册），所以它同时是一盏「战场照明」——
 * 夜面的场地本来是全黑的。</p>
 */
public class TungstenHeaterPlateBlock extends Block {

    /** 是否正在工作。 */
    public static final BooleanProperty LIT = BooleanProperty.create("lit");

    /** 工作时间：30 秒（设计案 2.4）。 */
    public static final int HEAT_TICKS = 600;

    public TungstenHeaterPlateBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState().setValue(LIT, false));
    }

    /** 点火方式与「它是雅努斯夜面热源」这条用途，从 tooltip 里就能读到。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.tungsten_heater_plate")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (state.getValue(LIT) || !(stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(LIT, true), Block.UPDATE_ALL);
            level.scheduleTick(pos, this, HEAT_TICKS);
            level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.9F, 0.7F);
            // 点火要付代价（WP-4.2）：火焰弹消耗 1 个，打火石扣 1 点耐久。
            // 原来点火是免费的，一块板可以无限次「点着 → 破防 → 熄了再点」，等于把雅努斯的
            // 15 秒窗口变成常驻。
            consumeIgniter(stack, player, hand);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** 火焰弹消耗 1 个；打火石按工具规则扣 1 点耐久（创造模式不掉耐久）。 */
    private static void consumeIgniter(ItemStack stack, Player player, InteractionHand hand) {
        if (player.getAbilities().instabuild) {
            return;
        }
        if (stack.is(Items.FIRE_CHARGE)) {
            stack.shrink(1);
            return;
        }
        if (stack.is(Items.FLINT_AND_STEEL)) {
            stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
        }
    }

    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) {
            level.setBlock(pos, state.setValue(LIT, false), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.1F);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        double x = pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.7D;
        double y = pos.getY() + 1.02D;
        double z = pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.7D;
        level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0.0D, 0.01D, 0.0D);
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x, y + 0.1D, z, 0.0D, 0.02D, 0.0D);
        }
    }
}
