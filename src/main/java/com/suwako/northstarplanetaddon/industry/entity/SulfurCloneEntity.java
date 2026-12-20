package com.suwako.northstarplanetaddon.industry.entity;

import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.soul.SulfurFlameSoulEffect;
import com.suwako.northstarplanetaddon.mars.entity.DemonMothEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeSkills;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

import static com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity.*;

public final class SulfurCloneEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(SulfurCloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    // Signed release time: positive for acid, negative for stars, zero when interrupted.
    private static final EntityDataAccessor<Long> CAST =
            SynchedEntityData.defineId(SulfurCloneEntity.class, EntityDataSerializers.LONG);

    public long castRelease() {
        return entityData.get(CAST);
    }

    private static final int RANGE = 32;
    private final AphroditeSkills skills = new AphroditeSkills();
    private Player summoner;
    private long expires;
    private int windup, recovery;
    private boolean barrage;
    private Vec3 aim = Vec3.ZERO;

    public SulfurCloneEntity(EntityType<? extends SulfurCloneEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, .32).add(Attributes.FOLLOW_RANGE, RANGE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(CAST, 0L);
    }

    public void bind(Player owner) {
        summoner = owner;
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        expires = level().getGameTime() + SulfurFlameSoulEffect.LIFETIME;
        for (var key : java.util.List.of(Attributes.MAX_HEALTH, Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS,
                Attributes.SCALE, Attributes.MAX_ABSORPTION)) {
            getAttribute(key).setBaseValue(owner.getAttributeValue(key));
        }
        setHealth(owner.getHealth());
        setAbsorptionAmount(owner.getAbsorptionAmount());
        setLeftHanded(owner.getMainArm() == HumanoidArm.LEFT);
    }

    public Player owner() {
        if (!level().isClientSide) return summoner;
        return entityData.get(OWNER).map(level()::getPlayerByUUID).orElse(null);
    }

    // Render the owner's live equipment. Never place real items on the server-side mob:
    // equipment modifiers would double-count armor and item capabilities could be duplicated.
    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) return ItemStack.EMPTY;
        if (level().isClientSide && getEntityData() != null && slot != EquipmentSlot.BODY) {
            Player owner = owner();
            if (owner != null) return owner.getItemBySlot(slot);
        }
        return super.getItemBySlot(slot);
    }

    public boolean belongsTo(Entity entity) {
        return entity != null && entityData.get(OWNER).filter(entity.getUUID()::equals).isPresent();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.getEntity() instanceof Player || source.getDirectEntity() instanceof Player
                || source.getEntity() instanceof DemonMothEntity moth && moth.isAllySummoned()
                || source.getEntity() instanceof SulfurCloneEntity || super.isInvulnerableTo(source);
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {}

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && isDeadOrDying()) discard();
    }

    @Override
    public void onRemovedFromLevel() {
        if (summoner != null) SulfurFlameSoulEffect.ended(summoner, this);
        super.onRemovedFromLevel();
    }

    @Override
    public void tick() {
        if (!level().isClientSide && (summoner == null || !summoner.isAlive() || summoner.level() != level()
                || summoner.isSpectator() || level().getGameTime() >= expires
                || tickCount >= SulfurFlameSoulEffect.LIFETIME)) {
            discard();
            return;
        }
        super.tick();
    }

    private boolean eligible(LivingEntity e) {
        if (e == null || !e.isAlive() || e.level() != level() || e == this || belongsTo(e)
                || e instanceof SulfurCloneEntity || e instanceof DemonMothEntity moth && moth.isAllySummoned()
                || e instanceof OwnableEntity pet && summoner.getUUID().equals(pet.getOwnerUUID())
                || e.isAlliedTo(summoner) || summoner.isAlliedTo(e) || e.isSpectator()) return false;
        return !(e instanceof Player p) || (!p.isCreative() && summoner.canHarmPlayer(p));
    }

    private boolean threatening(LivingEntity e) {
        return e == summoner.getLastHurtByMob() || e == getLastHurtByMob()
                || e instanceof Mob mob && (mob.getTarget() == summoner || mob.getTarget() == this);
    }

    private boolean victim(LivingEntity e) {
        if (!eligible(e)) return false;
        if (threatening(e)) return true;
        // A neutral monster, dormant encounter or daylight spider isn't hostile just by type.
        if (!(e instanceof Enemy) || e instanceof NeutralMob || e instanceof AbstractBossEntity
                || e instanceof Spider && e.getLightLevelDependentMagicValue() >= .5f) return false;
        return e instanceof Mob mob && mob.canAttack(this);
    }

    /** Some enemies have attack goals but only acquire players, with no hurt-by goal. */
    public void alertVictim(LivingEntity victim) {
        if (victim instanceof Mob mob && mob instanceof Enemy && !(mob instanceof AbstractBossEntity)
                && mob.isAlive() && !mob.isNoAi() && mob.getTarget() == null
                && eligible(mob) && mob.canAttack(this)) {
            mob.setTarget(this);
        }
    }

    private boolean inRange(LivingEntity e) {
        return eligible(e) && distanceToSqr(e) <= RANGE * RANGE;
    }

    private LivingEntity selectTarget() {
        LivingEntity a = summoner.getLastHurtByMob(), b = getLastHurtByMob();
        if (inRange(a) && (!inRange(b) || summoner.tickCount - summoner.getLastHurtByMobTimestamp()
                <= tickCount - getLastHurtByMobTimestamp())) return a;
        if (inRange(b)) return b;
        LivingEntity current = getTarget();
        if (tickCount % 8 != 1 && (current == null || inRange(current) && victim(current))) return current;
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RANGE),
                e -> inRange(e) && victim(e)).stream()
                .min(Comparator.<LivingEntity>comparingInt(e -> threatening(e) ? 0 : 1)
                        .thenComparingDouble(this::distanceToSqr)).orElse(null);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel)level();
        skills.tick(level, this, this::victim);
        if (recovery > 0) recovery--;
        LivingEntity target = selectTarget();
        if (target != getTarget()) {
            setTarget(target);
            if (windup > 0) entityData.set(CAST, 0L);
            windup = 0;
            getNavigation().stop();
        }
        LivingEntity follow = target == null ? summoner : target;
        getLookControl().setLookAt(follow, 40, 40);
        // 先尝试走近。高空/隔岸目标走不到酸雾射程时也能用弹幕还击。
        if (target != null && windup == 0 && recovery == 0 && tickCount % 20 == 0
                && distanceToSqr(target) > 100 && distanceToSqr(target) <= 324) {
            barrage = true;
        }
        if (target == null || distanceToSqr(target) > (barrage ? 18 * 18 : 10 * 10) || !hasLineOfSight(target)) {
            if (windup > 0) entityData.set(CAST, 0L);
            windup = 0;
            if (distanceToSqr(follow) > 9 && tickCount % 10 == 1)
                getNavigation().moveTo(follow, 1.1);
            return;
        }
        getNavigation().stop();
        if (recovery > 0) return;
        if (windup == 0) {
            aim = target.getBoundingBox().getCenter().subtract(getEyePosition()).normalize();
            windup = barrage ? 16 : 18;
            entityData.set(CAST, (level.getGameTime() + windup) * (barrage ? -1 : 1));
            warn(level);
        } else if (--windup == 0) {
            if (barrage) skills.barrage(level, this, getEyePosition(), aim);
            else AphroditeSkills.vent(level, this, aim, getY() + .25, this::victim);
            barrage = !barrage;
            recovery = 44;
        }
    }

    private void warn(ServerLevel level) {
        float yaw = (float)(Math.atan2(-aim.x, aim.z) * Mth.RAD_TO_DEG);
        for (int i = 0; i < (barrage ? 1 : 3); i++) {
            VfxNetwork.phosphorosConeTelegraph(level, getX(), getY() + .05, getZ(),
                    yaw + i * 120, barrage ? 18 : (float)AphroditeSkills.P2_VENT_REACH,
                    barrage ? 76 : 58, windup + 2,
                    barrage ? COLOR_PHOSPHOROS_CYAN : COLOR_SULFUR_CHARTREUSE,
                    barrage ? COLOR_PHOSPHOROS_GOLD : COLOR_TARNISHED_GOLD);
        }
    }
}
