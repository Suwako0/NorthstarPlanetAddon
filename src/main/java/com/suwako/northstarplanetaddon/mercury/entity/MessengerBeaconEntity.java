package com.suwako.northstarplanetaddon.mercury.entity;

import com.suwako.northstarplanetaddon.mercury.registry.MNAEntityTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 墨丘利的信标投掷体（设计案 3.3「信标投掷」）。
 *
 * <p>三枚抛物线信标落地后各生成一片半径 3 的迟缓区（原版 {@link AreaEffectCloud}，
 * 不需要新实体也不需要自定义网络包）。直击造成 4 点伤害。</p>
 *
 * <p>渲染走原版的 {@code ThrownItemRenderer}：手里拿的东西是<b>末影之眼</b>（占位），
 * 真模型与贴图和 Boss 本体一起等参考图。</p>
 */
public class MessengerBeaconEntity extends ThrowableItemProjectile {

    /** 直击伤害（设计案 3.3：4）。 */
    public static final float DIRECT_DAMAGE = 4.0F;

    /** 迟缓区半径（3×3 格）。 */
    private static final float CLOUD_RADIUS = 3.0F;
    /** 迟缓区存在时间：5 秒。 */
    private static final int CLOUD_DURATION = 100;
    /** 迟缓效果：缓慢 II，持续 3 秒。 */
    private static final int SLOW_TICKS = 60;

    public MessengerBeaconEntity(EntityType<? extends MessengerBeaconEntity> type, Level level) {
        super(type, level);
    }

    public MessengerBeaconEntity(ServerLevel level, LivingEntity owner) {
        super(MNAEntityTypes.MESSENGER_BEACON.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.ENDER_EYE;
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
        if (result instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity target) {
            Entity owner = this.getOwner();
            target.hurt(this.damageSources().thrown(this, owner == null ? this : owner), DIRECT_DAMAGE);
        }
        if (this.level() instanceof ServerLevel server) {
            AreaEffectCloud cloud = new AreaEffectCloud(server, this.getX(), this.getY(), this.getZ());
            cloud.setRadius(CLOUD_RADIUS);
            cloud.setDuration(CLOUD_DURATION);
            cloud.setWaitTime(0);
            cloud.setParticle(ParticleTypes.ITEM_SLIME);
            cloud.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1, false, true));
            if (this.getOwner() instanceof LivingEntity owner) {
                cloud.setOwner(owner);
            }
            server.addFreshEntity(cloud);
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.2D, this.getZ(),
                    24, 1.0D, 0.2D, 1.0D, 0.02D);
        }
        this.discard();
    }
}
