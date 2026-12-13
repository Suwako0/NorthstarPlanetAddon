package com.suwako.northstarplanetaddon.venus.entity;

import com.suwako.northstarplanetaddon.venus.registry.ModEffects;
import com.suwako.northstarplanetaddon.venus.registry.ModEntities;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 酸潮水母吐出的酸囊（{@link AcidJellyEntity} 的远程攻击）。
 *
 * <p>外观直接复用 {@code acid_sac} 的物品模型（{@code ThrownItemRenderer}），命中后：</p>
 * <ul>
 *   <li>直接命中：3 点酸伤 + 腐蚀 160 tick；</li>
 *   <li>落点 1.8 格内其他活物：2 点酸伤 + 腐蚀 80 tick（不会打到自己和同类）；</li>
 *   <li>一圈 {@code ITEM_SLIME} 粒子 + 史莱姆音效。</li>
 * </ul>
 */
public class AcidGlobEntity extends ThrowableItemProjectile {

    /** 直接命中伤害。 */
    public static final float DIRECT_DAMAGE = 3.0F;
    /** 溅射伤害。 */
    public static final float SPLASH_DAMAGE = 2.0F;
    /** 溅射半径。 */
    private static final double SPLASH_RADIUS = 1.8D;

    public AcidGlobEntity(EntityType<? extends AcidGlobEntity> type, Level level) {
        super(type, level);
    }

    public AcidGlobEntity(Level level, LivingEntity shooter) {
        super(ModEntities.ACID_GLOB.get(), shooter, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ACID_SAC.get();
    }

    /** 比箭沉一点，看得出是「一口黏糊糊的酸」而不是直线光束。 */
    @Override
    protected double getDefaultGravity() {
        return 0.035D;
    }

    @Override
    protected void onHit(HitResult result) {
        if (this.level().isClientSide) {
            return;
        }
        ServerLevel server = (ServerLevel) this.level();
        Entity owner = this.getOwner();

        if (result instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity target
                && target != owner && !(target instanceof AcidJellyEntity)) {
            target.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(this.level(), owner),
                    DIRECT_DAMAGE);
            target.addEffect(new MobEffectInstance(ModEffects.CORROSION, 160, 0));
        }

        // 落点溅射
        AABB splash = new AABB(this.position(), this.position()).inflate(SPLASH_RADIUS);
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, splash,
                e -> e != owner && e.isAlive() && !(e instanceof AcidJellyEntity))) {
            victim.hurt(com.suwako.northstarplanetaddon.venus.combat.ModDamageSources.acid(this.level(), owner),
                    SPLASH_DAMAGE);
            victim.addEffect(new MobEffectInstance(ModEffects.CORROSION, 80, 0));
        }

        server.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY(), this.getZ(),
                14, 0.28D, 0.2D, 0.28D, 0.04D);
        server.sendParticles(com.suwako.northstarplanetaddon.fx.TechParticleOptions.acidBubble(
                        0x8BE04A, 0x2E5B1E, 0.3F, 0.12F, 10, 0.02F),
                this.getX(), this.getY(), this.getZ(), 10, 0.3D, 0.2D, 0.3D, 0.03D);
        this.playSound(net.minecraft.sounds.SoundEvents.SLIME_SQUISH, 0.9F, 0.6F);
        this.discard();
    }
}
