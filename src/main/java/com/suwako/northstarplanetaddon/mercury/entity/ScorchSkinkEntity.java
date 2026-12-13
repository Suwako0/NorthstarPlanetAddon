package com.suwako.northstarplanetaddon.mercury.entity;

import com.suwako.northstarplanetaddon.mercury.MercuryModule;
import com.suwako.northstarplanetaddon.mercury.registry.MNABlocks;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 鐒﹀３铚?/ Scorch Skink 鈥?Mercury's only ground threat.
 *
 * <p>A 0.9-block baked-basalt lizard. It is not a chaser: it sunbathes, and the moment it is
 * hurt it dives into the sand. That is the whole point of the creature 鈥?it teaches the player
 * that <b>the solar storm empties the surface</b>, and that Mercury's ground is only safe when the
 * sky is trying to kill you.</p>
 *
 * <h2>Behaviour</h2>
 * <ul>
 *   <li><b>Sunbathe.</b> Standing still for 60 ticks flattens it into the bask pose; it then heals
 *       one point every 200 ticks (up to 14) and its cracks burn brighter (the renderer swaps to
 *       the bask texture). Moving, being hit or a storm all end it.</li>
 *   <li><b>Flee.</b> It avoids players within 10 blocks. It never chases, so it is not a mob you
 *       have to fight 鈥?it is a mob you have to <i>catch</i>.</li>
 *   <li><b>Cornered scorch.</b> If a player stays within 2.5 blocks for 20 ticks (blocked, no path,
 *       backed into a wall) it rears back and breathes a cone of scorching air: 3 damage plus 1s of
 *       fire in front of it, 100-tick cooldown. That is its only attack.</li>
 *   <li><b>Burrow.</b> Hit once and it digs: 11 ticks of digging animation, then it is buried,
 *       invisible and untouchable for 40 ticks, and surfaces from a sand patch within 4 blocks.</li>
 *   <li><b>Storm retreat.</b> The instant a solar storm starts it burrows and stays down until the
 *       storm ends. The surface really does empty out, which is the design's whole rule.</li>
 * </ul>
 *
 * <p>It drops {@code scorch_shell_plate}, the scorched-carapace material.</p>
 */
public class ScorchSkinkEntity extends Monster implements GeoEntity {

    /** northstar:mercury 鈥?the only dimension it is native to. */
    private static final ResourceLocation MERCURY_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("northstar", "mercury");

    // ------------------------------------------------------------------ synced state
    /** 0 = normal, 1 = digging, 2 = buried, 3 = emerging. Drives both behaviour and the animation. */
    private static final EntityDataAccessor<Byte> DATA_BURROW_STATE =
            SynchedEntityData.defineId(ScorchSkinkEntity.class, EntityDataSerializers.BYTE);
    /** True while it is flattened in the sun; the renderer uses this to swap textures. */
    private static final EntityDataAccessor<Boolean> DATA_BASKING =
            SynchedEntityData.defineId(ScorchSkinkEntity.class, EntityDataSerializers.BOOLEAN);
    /** Ticks left in the scorch-breath attack (16 ticks = the 0.8s clip). */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
            SynchedEntityData.defineId(ScorchSkinkEntity.class, EntityDataSerializers.INT);

    public static final byte STATE_NORMAL = 0;
    public static final byte STATE_DIGGING = 1;
    public static final byte STATE_BURIED = 2;
    public static final byte STATE_EMERGING = 3;

    // ------------------------------------------------------------------ tuning
    /** 0.55s dig clip = 11 ticks. */
    private static final int DIG_TICKS = 11;
    /** How long it stays under the sand after being hit. */
    private static final int BURIED_TICKS = 40;
    /** 0.55s emerge clip = 11 ticks. */
    private static final int EMERGE_TICKS = 11;
    /** 0.8s attack clip = 16 ticks, the cone fires on tick 6 (0.3s). */
    public static final int ATTACK_TICKS = 16;
    private static final int ATTACK_HIT_TICK = 6;
    private static final int ATTACK_COOLDOWN = 100;
    /** Ticks a player has to stay inside 2.5 blocks before it decides it is cornered. */
    private static final int CORNERED_TICKS = 20;
    private static final double CORNERED_RANGE = 2.5D;
    /** Fully flattened after 60 ticks of standing still. */
    private static final int BASK_TICKS = 60;
    private static final int BASK_HEAL_INTERVAL = 200;
    /** How far it looks for a sand patch to surface from. */
    private static final int EMERGE_RADIUS = 4;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_BASK = RawAnimation.begin().thenLoop("bask");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DIG = RawAnimation.begin().then("burrow", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_BURIED =
            RawAnimation.begin().then("burrow", Animation.LoopType.HOLD_ON_LAST_FRAME);
    private static final RawAnimation ANIM_EMERGE = RawAnimation.begin().then("emerge", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int burrowTicks;
    private int attackCooldown;
    private int corneredTicks;
    private int baskTicks;
    private int healTicks;
    /** True when the current burrow was triggered by a solar storm (stay down until it ends). */
    private boolean stormBurrow;
    /** Where it was standing when it started digging; the fallback surface point. */
    @Nullable
    private BlockPos digOrigin;

    public ScorchSkinkEntity(EntityType<? extends ScorchSkinkEntity> type, Level level) {
        super(type, level);
        this.xpReward = 3;
        this.setPathfindingMalus(PathType.WATER, 0.0F);
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.UNPASSABLE_RAIL, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 14.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D)
                .add(Attributes.SAFE_FALL_DISTANCE, 6.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BURROW_STATE, STATE_NORMAL);
        builder.define(DATA_BASKING, false);
        builder.define(DATA_ATTACK_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        // It has no attack goal at all: the fight is the player trying to catch it.
        // Deliberately slower than a sprinting player (0.9 of its 0.30 speed): a skink that outruns
        // the player is a skink you can never catch, and its cornered scorch would never fire.
        this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Player.class, 10.0F, 0.9D, 1.0D));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    // ------------------------------------------------------------------ state helpers

    public byte burrowState() {
        return this.entityData.get(DATA_BURROW_STATE);
    }

    private void setBurrowState(byte state) {
        this.entityData.set(DATA_BURROW_STATE, state);
    }

    public boolean isBasking() {
        return this.entityData.get(DATA_BASKING);
    }

    private void setBasking(boolean basking) {
        this.entityData.set(DATA_BASKING, basking);
    }

    public int attackTicks() {
        return this.entityData.get(DATA_ATTACK_TICKS);
    }

    private void setAttackTicks(int ticks) {
        this.entityData.set(DATA_ATTACK_TICKS, ticks);
    }

    public boolean isBusy() {
        return this.burrowState() != STATE_NORMAL;
    }

    /** True while the storm the creature reacts to is running over Mercury. */
    private boolean isSolarStormActive() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!serverLevel.dimension().location().equals(MERCURY_DIMENSION)) {
            return false;
        }
        return SolarStormManager.state(serverLevel.getServer()).isActive();
    }

    // ------------------------------------------------------------------ server tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        switch (this.burrowState()) {
            case STATE_DIGGING -> this.tickDigging();
            case STATE_BURIED -> this.tickBuried();
            case STATE_EMERGING -> this.tickEmerging();
            default -> this.tickNormal();
        }
    }

    private void tickNormal() {
        if (this.attackTicks() > 0) {
            int left = this.attackTicks() - 1;
            this.setAttackTicks(left);
            if (left == ATTACK_TICKS - 1 - ATTACK_HIT_TICK) {
                this.breatheScorch();
            }
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }

        // A storm empties the surface: dive first, question later.
        if (this.isSolarStormActive()) {
            this.startDigging(true);
            return;
        }

        Player nearby = this.level().getNearestPlayer(this, CORNERED_RANGE);
        boolean cornered = nearby != null && !nearby.isSpectator() && !nearby.isCreative()
                && this.hasLineOfSight(nearby);
        if (cornered) {
            this.corneredTicks++;
            if (this.corneredTicks >= CORNERED_TICKS && this.attackCooldown <= 0) {
                this.startAttack();
                return;
            }
        } else {
            this.corneredTicks = 0;
        }

        // Sunbathe: standing perfectly still with nothing hunting it.
        boolean still = this.getDeltaMovement().horizontalDistanceSqr() < 4.0E-4D
                && !this.isInWater()
                && this.onGround();
        boolean canBask = still && this.corneredTicks == 0 && this.getTarget() == null;
        this.baskTicks = canBask ? this.baskTicks + 1 : 0;
        this.setBasking(canBask && this.baskTicks > BASK_TICKS);

        if (this.isBasking()) {
            if (++this.healTicks >= BASK_HEAL_INTERVAL) {
                this.healTicks = 0;
                if (this.getHealth() < this.getMaxHealth()) {
                    this.heal(1.0F);
                }
            }
            if (this.tickCount % 30 == 0) {
                this.emitBaskParticles();
            }
        } else {
            this.healTicks = 0;
        }
    }

    private void tickDigging() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (--this.burrowTicks <= 0) {
            this.becomeBuried();
        }
    }

    private void tickBuried() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.stormBurrow) {
            if (!this.isSolarStormActive()) {
                this.beginEmerge();
            }
            return;
        }
        if (--this.burrowTicks <= 0) {
            this.beginEmerge();
        }
    }

    private void tickEmerging() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (--this.burrowTicks <= 0) {
            this.setBurrowState(STATE_NORMAL);
            this.setInvisible(false);
            this.noPhysics = false;
            this.setBasking(false);
            this.baskTicks = 0;
            this.attackCooldown = 40;
        }
    }

    // ------------------------------------------------------------------ attack

    private void startAttack() {
        this.setAttackTicks(ATTACK_TICKS);
        this.attackCooldown = ATTACK_COOLDOWN;
        this.corneredTicks = 0;
        this.setBasking(false);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.BLAZE_SHOOT, 0.7F, 1.35F);
    }

    /**
     * The only thing it does with its mouth: a 3-block cone of superheated air. Entities in front
     * of the head take 3 damage and one second of fire; the cone is a dot product, so a player
     * standing beside it is safe.
     */
    private void breatheScorch() {
        Vec3 look = this.getLookAngle();
        Vec3 mouth = this.position()
                .add(0.0D, 0.28D, 0.0D)
                .add(look.x * 0.6D, 0.0D, look.z * 0.6D);

        if (this.level() instanceof ServerLevel serverLevel) {
            for (int step = 1; step <= 6; step++) {
                double spread = 0.18D * step;
                for (int side = -1; side <= 1; side++) {
                    Vec3 dir = look.scale(step * 0.55D).add(
                            -look.z * spread * side, 0.06D * step, look.x * spread * side);
                    Vec3 at = mouth.add(dir);
                    serverLevel.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 1, 0.05D, 0.05D, 0.05D, 0.01D);
                    if (step % 2 == 1) {
                        serverLevel.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
                    }
                }
            }
        }

        AABB area = this.getBoundingBox().inflate(3.4D).expandTowards(look.scale(1.5D));
        List<LivingEntity> targets = this.level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != this && entity.isAlive() && !(entity instanceof ScorchSkinkEntity));
        for (LivingEntity target : targets) {
            Vec3 toTarget = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).subtract(mouth);
            if (toTarget.lengthSqr() > 3.2D * 3.2D) {
                continue;
            }
            if (toTarget.normalize().dot(look) < 0.55D) {
                continue;
            }
            if (target.hurt(this.damageSources().mobAttack(this), 3.0F)) {
                target.setRemainingFireTicks(20);
                target.knockback(0.25D, -look.x, -look.z);
            }
        }
        this.playSound(SoundEvents.FIRECHARGE_USE, 0.8F, 1.1F);
    }

    // ------------------------------------------------------------------ burrowing

    /**
     * Dives into the sand. The first 11 ticks are the visible dig; after that it is under the
     * ground, invisible, non-collidable and unreachable until it surfaces.
     *
     * @param storm {@code true} when the solar storm triggered it: it then stays down until the
     *              storm ends instead of starting a 40-tick timer
     */
    private void startDigging(boolean storm) {
        if (this.isBusy() || this.isDeadOrDying()) {
            return;
        }
        this.stormBurrow = storm || this.isSolarStormActive();
        this.setBurrowState(STATE_DIGGING);
        this.burrowTicks = DIG_TICKS;
        this.digOrigin = this.blockPosition();
        this.setBasking(false);
        this.baskTicks = 0;
        this.corneredTicks = 0;
        this.setAttackTicks(0);
        this.setTarget(null);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SAND_BREAK, 0.9F, 0.85F);
        this.emitDigParticles(10);
    }

    private void becomeBuried() {
        this.setBurrowState(STATE_BURIED);
        this.burrowTicks = BURIED_TICKS;
        this.setInvisible(true);
        this.noPhysics = true;
        this.setDeltaMovement(Vec3.ZERO);
        // Sink one block: the sky check the solar storm uses (canSeeSky) now reads solid rock.
        this.setPos(this.getX(), this.getY() - 1.0D, this.getZ());
        this.emitDigParticles(14);
    }

    private void beginEmerge() {
        this.setBurrowState(STATE_EMERGING);
        this.burrowTicks = EMERGE_TICKS;
        BlockPos surface = this.findEmergeSpot();
        if (surface != null) {
            this.setPos(surface.getX() + 0.5D, surface.getY(), surface.getZ() + 0.5D);
        } else if (this.digOrigin != null) {
            this.setPos(this.digOrigin.getX() + 0.5D, this.digOrigin.getY(), this.digOrigin.getZ() + 0.5D);
        }
        this.setInvisible(false);
        this.noPhysics = false;
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SAND_BREAK, 0.8F, 1.05F);
        this.emitDigParticles(12);
    }

    /**
     * Finds a mercury-sand tile within {@link #EMERGE_RADIUS} blocks that has two blocks of air
     * above it 鈥?the only place it can surface from. Returns the air position, not the sand.
     */
    @Nullable
    private BlockPos findEmergeSpot() {
        BlockPos origin = this.digOrigin != null ? this.digOrigin : this.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-EMERGE_RADIUS, -2, -EMERGE_RADIUS),
                origin.offset(EMERGE_RADIUS, 2, EMERGE_RADIUS))) {
            BlockState below = this.level().getBlockState(pos.below());
            if (!below.is(MNABlocks.MERCURY_SAND.get())) {
                continue;
            }
            if (!this.level().getBlockState(pos).isAir() || !this.level().getBlockState(pos.above()).isAir()) {
                continue;
            }
            double distance = pos.distSqr(origin);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    private void emitDigParticles(int count) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockParticleOption sand = new BlockParticleOption(
                ParticleTypes.BLOCK, MNABlocks.MERCURY_SAND.get().defaultBlockState());
        serverLevel.sendParticles(sand, this.getX(), this.getY() + 0.1D, this.getZ(), count,
                0.35D, 0.05D, 0.35D, 0.02D);
        serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.1D, this.getZ(),
                Math.max(2, count / 3), 0.2D, 0.05D, 0.2D, 0.008D);
    }

    private void emitBaskParticles() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        serverLevel.sendParticles(ParticleTypes.SMALL_FLAME,
                this.getX(), this.getY() + 0.34D, this.getZ(), 2, 0.36D, 0.02D, 0.36D, 0.002D);
        serverLevel.sendParticles(ParticleTypes.ASH,
                this.getX(), this.getY() + 0.3D, this.getZ(), 1, 0.4D, 0.05D, 0.4D, 0.005D);
    }

    // ------------------------------------------------------------------ damage / death / loot

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isBusy()) {
            // While digging or buried it is unreachable 鈥?that is the escape, not a bug.
            return false;
        }
        boolean damaged = super.hurt(source, amount);
        if (damaged && !this.level().isClientSide() && this.isAlive()) {
            this.startDigging(false);
        }
        return damaged;
    }

    /** Buried means under the sand: no suffocation, no scorching read, no collisions. */
    @Override
    public boolean isInWall() {
        return this.burrowState() != STATE_BURIED && super.isInWall();
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "entities/scorch_skink"));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("AttackCooldown", this.attackCooldown);
        tag.putBoolean("StormBurrow", this.stormBurrow);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.attackCooldown = Math.max(0, tag.getInt("AttackCooldown"));
        this.stormBurrow = tag.getBoolean("StormBurrow");
        // Never load a buried creature as buried: the ground it was in may be gone.
        this.setBurrowState(STATE_NORMAL);
        this.setInvisible(false);
        this.noPhysics = false;
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.TURTLE_AMBIENT_LAND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.TURTLE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.35F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 220;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.SAND_STEP, 0.18F, 1.0F);
    }

    // ------------------------------------------------------------------ misc

    /** Small body, but the splayed legs stick out 鈥?keep them from popping in at the screen edge. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.3D);
    }

    @Override
    public float getPickRadius() {
        return 0.2F;
    }

    @Override
    public boolean isPushable() {
        return !this.isBusy();
    }

    /** Spawn rule: only on solid Mercury ground, never while the storm is running. */
    public static <T extends ScorchSkinkEntity> boolean checkSpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos,
            net.minecraft.util.RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!level.getLevel().dimension().location().equals(MERCURY_DIMENSION)) {
            return false;
        }
        if (SolarStormManager.state(level.getLevel().getServer()).isActive()) {
            return false;
        }
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        BlockPos below = pos.below();
        return level.getBlockState(below).isSolidRender(level, below);
    }

    // ------------------------------------------------------------------ client animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // One controller only: a second one driving the same bones would freeze whichever body part
        // the first controller does not touch.
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<ScorchSkinkEntity> state) {
        AnimationController<?> controller = state.getController();

        if (this.deathTime > 0) {
            controller.setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }

        byte burrow = this.burrowState();
        if (burrow == STATE_DIGGING) {
            controller.setAnimation(ANIM_DIG);
            return PlayState.CONTINUE;
        }
        if (burrow == STATE_BURIED) {
            controller.setAnimation(ANIM_BURIED);
            return PlayState.CONTINUE;
        }
        if (burrow == STATE_EMERGING) {
            controller.setAnimation(ANIM_EMERGE);
            return PlayState.CONTINUE;
        }

        if (this.attackTicks() > 0) {
            controller.setAnimationSpeed(1.0D).setAnimation(ANIM_ATTACK);
            return PlayState.CONTINUE;
        }

        float speed = this.walkAnimation.speed();
        if (speed > 0.06F) {
            controller.setAnimationSpeed(Mth.clamp(0.85D + speed * 1.6D, 0.85D, 2.0D)).setAnimation(ANIM_WALK);
            return PlayState.CONTINUE;
        }
        if (this.isBasking()) {
            controller.setAnimation(ANIM_BASK);
            return PlayState.CONTINUE;
        }
        controller.setAnimation(ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public double getTick(Object object) {
        return this.tickCount;
    }
}

