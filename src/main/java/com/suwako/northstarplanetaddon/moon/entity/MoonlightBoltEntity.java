package com.suwako.northstarplanetaddon.moon.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.moon.registry.NMAEntityTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/** A non-gravitating, non-terrain-damaging moonlight projectile fired by the Dreamsleep Moon Deer. */
public final class MoonlightBoltEntity extends ThrowableProjectile {

    private static final int MAX_LIFETIME = 100;
    private float damage = 4.0F;

    public MoonlightBoltEntity(EntityType<? extends MoonlightBoltEntity> type, Level level) {
        super(type, level);
    }

    public MoonlightBoltEntity(Level level, MoonDeerEntity owner, double x, double y, double z, float damage) {
        this(NMAEntityTypes.MOONLIGHT_BOLT.get(), level);
        this.setOwner(owner);
        this.setPos(x, y, z);
        this.damage = damage;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0D;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(
                    TechParticleOptions.glow(0xFFFFFF, 0x86CCFF, 0.18F, 0.03F, 10, 0.0F),
                    this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                    (this.random.nextDouble() - 0.5D) * 0.02D, 0.008D, (this.random.nextDouble() - 0.5D) * 0.02D);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(
                        TechParticleOptions.star(0xFFFFFF, 0xB8E6FF, 0.16F, 0.02F, 14, -0.004F),
                        this.getX() + (this.random.nextDouble() - 0.5D) * 0.16D,
                        this.getY() + this.getBbHeight() * 0.5D + (this.random.nextDouble() - 0.5D) * 0.16D,
                        this.getZ() + (this.random.nextDouble() - 0.5D) * 0.16D,
                        (this.random.nextDouble() - 0.5D) * 0.03D, 0.012D, (this.random.nextDouble() - 0.5D) * 0.03D);
            }
            if (this.tickCount % 6 == 0) {
                this.level().addParticle(
                        TechParticleOptions.crescent(0xF0F8FF, 0x86CCFF, 0.18F, 0.04F, 16, -0.004F),
                        this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                        0.0D, 0.015D, 0.0D);
            }
        }
        if (this.tickCount > MAX_LIFETIME) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity.isAlive() && entity != this.getOwner() && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level() instanceof ServerLevel serverLevel) {
            if (result.getEntity() instanceof LivingEntity target) {
                target.hurt(this.damageSources().indirectMagic(this, this.getOwner()), this.damage);
            }
            emitHitBurst(serverLevel);
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level() instanceof ServerLevel serverLevel) {
            emitHitBurst(serverLevel);
        }
        this.discard();
    }

    private void emitHitBurst(ServerLevel serverLevel) {
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.star(0xFFFFFF, 0x86CCFF, 0.22F, 0.03F, 12, 0.0F),
                this.getX(), this.getY(), this.getZ(), 8, 0.22D, 0.22D, 0.22D, 0.08D);
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.glow(0xF0F8FF, 0xB8E6FF, 0.28F, 0.04F, 10, 0.0F),
                this.getX(), this.getY(), this.getZ(), 4, 0.15D, 0.15D, 0.15D, 0.04D);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        // 先让父类写位置/速度/发射者，再补自己的伤害字段；缺少 super 的那部分会让
        // 存盘重载后的光矢没有任何速度，原地悬停一整个生命周期。
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", this.damage);
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) {
            this.damage = tag.getFloat("Damage");
        }
    }
}
