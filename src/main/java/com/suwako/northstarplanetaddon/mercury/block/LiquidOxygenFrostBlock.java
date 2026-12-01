package com.suwako.northstarplanetaddon.mercury.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 液氧霜（液氧冷却弹的落点，水星设计案 2.4）。
 *
 * <p>它不是装饰：{@code TemperatureField} 把它当作<b>冷源</b>，所以雅努斯昼面站在它 5 格内
 * 就会破防。20 秒后自己融化 —— 冷却弹是一次性的战术资源，不是永久地形改造。</p>
 */
public class LiquidOxygenFrostBlock extends Block {

    /** 融化时间：20 秒（设计案 2.4）。 */
    public static final int MELT_TICKS = 400;

    public LiquidOxygenFrostBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.scheduleTick(pos, this, MELT_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.removeBlock(pos, false);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.6F);
        level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5D, pos.getY() + 0.4D, pos.getZ() + 0.5D,
                12, 0.4D, 0.2D, 0.4D, 0.02D);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(5) != 0) {
            return;
        }
        level.addParticle(ParticleTypes.SNOWFLAKE,
                pos.getX() + random.nextDouble(), pos.getY() + 0.9D + random.nextDouble() * 0.2D,
                pos.getZ() + random.nextDouble(), 0.0D, 0.01D, 0.0D);
        level.addParticle(ParticleTypes.CLOUD,
                pos.getX() + random.nextDouble(), pos.getY() + 0.15D,
                pos.getZ() + random.nextDouble(), 0.0D, 0.005D, 0.0D);
    }
}
