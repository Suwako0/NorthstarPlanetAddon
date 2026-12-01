package com.suwako.northstarplanetaddon.mercury.entity;

import com.suwako.northstarplanetaddon.mercury.boss.BlazingSunfishKingEntity;
import com.suwako.northstarplanetaddon.mercury.boss.JanusEntity;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 液氧冷却弹的投掷体（设计案 2.4「液氧冷却弹」）。
 *
 * <p>命中或落地之后：</p>
 * <ul>
 *   <li>在落点放一块<b>液氧霜</b>（20 秒后融化）—— 它就是雅努斯昼面的冷源；</li>
 *   <li>直击雅努斯且他正处于昼面 → 立即判定一次破防（设计案 4.4：命中本体立即判定一次）；</li>
 *   <li>直击灼阳鱼王 → 冻僵 4 秒（等同破防，但不打断回血）。</li>
 * </ul>
 */
public class CoolantBombEntity extends ThrowableItemProjectile {

    /** 液氧霜持续时间（tick）：20 秒。 */
    public static final int FROST_TICKS = 400;

    public CoolantBombEntity(EntityType<? extends CoolantBombEntity> type, Level level) {
        super(type, level);
    }

    public CoolantBombEntity(ServerLevel level, LivingEntity owner) {
        super(MNAEntityTypes.LIQUID_OXYGEN_BOMB.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.SPLASH_POTION;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.05D;
    }

    @Override
    protected void onHit(HitResult result) {
        if (this.level().isClientSide) {
            return;
        }
        if (result instanceof EntityHitResult hit) {
            Entity target = hit.getEntity();
            if (target instanceof JanusEntity janus && janus.isDayForm()) {
                janus.expose(JanusEntity.EXPOSED_TICKS);
            } else if (target instanceof BlazingSunfishKingEntity king) {
                king.freeze();
            }
        }
        if (this.level() instanceof ServerLevel server) {
            BlockPos place = result instanceof BlockHitResult blockHit
                    ? blockHit.getBlockPos().relative(blockHit.getDirection())
                    : BlockPos.containing(this.position());
            BlockState frost = MNABlocks.LIQUID_OXYGEN_FROST.get().defaultBlockState();
            if (server.getBlockState(place).canBeReplaced() && server.isEmptyBlock(place)) {
                server.setBlockAndUpdate(place, frost);
            }
            server.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.3D, this.getZ(),
                    30, 1.2D, 0.4D, 1.2D, 0.04D);
            server.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2D, this.getZ(),
                    16, 0.8D, 0.2D, 0.8D, 0.02D);
        }
        this.discard();
    }
}
