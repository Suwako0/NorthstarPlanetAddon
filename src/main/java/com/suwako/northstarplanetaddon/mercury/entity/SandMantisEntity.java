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
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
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
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;

/**
 * 伏沙石螂 / Sand Mantis — the dry seabed's buried ambusher.
 *
 * <p>A one-block flat sandstone bug that spends most of its life under the sand, with only a
 * two-pixel ridge of carapace showing. It is the counterpoint to the Scorch Skink: the skink
 * teaches "the surface is empty during a solar storm", the mantis teaches "any flat sand may
 * be a mouth".</p>
 *
 * <h2>Behaviour</h2>
 * <ul>
 *   <li><b>Buried ambush.</b> A fresh spawn starts buried: no movement, no sound, a 0.18-block
 *       hitbox and the sand-coloured camouflage texture, so it reads as a wind-blown ripple.</li>
 *   <li><b>Breaking out.</b> A player within 3 blocks that is standing on the ground makes it
 *       burst out in 9 ticks (the {@code emerge} clip) and open with a first strike of 8.0 +
 *       strong knockback. Any damage also triggers the burst — so "shoot it first" works.</li>
 *   <li><b>Hunt.</b> It chases for 15 seconds (a little faster right after emerging). Its raptorial
 *       forelimbs hit for 6.0 with 0.8 knockback; the animation's contact frame is the only frame
 *       that actually deals damage.</li>
 *   <li><b>Re-bury.</b> When the hunt runs out it digs back into the nearest sand within 4 blocks
 *       (11-tick dig) and waits again.</li>
 *   <li><b>Solar storm.</b> During a storm it refuses to bury and crawls the surface 1.5x faster —
 *       the one ground mob that is <i>more</i> active when the sky is trying to kill you.</li>
 * </ul>
 *
 * <p>Drops {@code sand_mantis_jaw} (the titanium-centrifuge secondary input).</p>
 */
public class SandMantisEntity extends Monster implements GeoEntity {

    private static final ResourceLocation MERCURY_DIMENSION =
            ResourceLocation.fromNamespaceAndPath("northstar", "mercury");

    // ------------------------------------------------------------------ synced state
    /** 0 = buried, 1 = emerging, 2 = active, 3 = digging. Drives behaviour and the animation. */
    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(SandMantisEntity.class, EntityDataSerializers.BYTE);
    /** Ticks left in the current strike (16 ticks = the 0.8 s clip). */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
            SynchedEntityData.defineId(SandMantisEntity.class, EntityDataSerializers.INT);

    public static final byte STATE_BURIED = 0;
    public static final byte STATE_EMERGING = 1;
    public static final byte STATE_ACTIVE = 2;
    public static final byte STATE_DIGGING = 3;

    /** 0.45 s emerge clip. */
    private static final int EMERGE_TICKS = 9;
    /** 0.55 s burrow clip. */
    private static final int DIG_TICKS = 11;
    /** 0.8 s attack clip; the raptorials land on the 7th tick (0.35 s). */
    public static final int ATTACK_TICKS = 16;
    private static final int ATTACK_HIT_TICK = 6;
    private static final int ATTACK_COOLDOWN = 30;
    private static final double ATTACK_RANGE = 2.4D;
    private static final double ATTACK_HIT_RANGE = 3.0D;
    /** The player has to be this close, on the ground, for the ambush to fire. */
    private static final double AMBUSH_RANGE = 3.0D;
    /** 15 seconds of hunting after the burst. */
    private static final int HUNT_TICKS = 300;
    /** Where it looks for a sand patch to vanish into. */
    private static final int BURROW_RADIUS = 4;
    private static final float FIRST_STRIKE_DAMAGE = 8.0F;
    private static final float NORMAL_STRIKE_DAMAGE = 6.0F;

    private static final EntityDimensions BURIED_DIMENSIONS = EntityDimensions.fixed(1.0F, 0.18F);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DIG = RawAnimation.begin().then("burrow", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_BURIED =
            RawAnimation.begin().then("burrow", Animation.LoopType.HOLD_ON_LAST_FRAME);
    private static final RawAnimation ANIM_EMERGE = RawAnimation.begin().then("emerge", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    private int stateTicks;
    private int attackCooldown;
    private int huntTicks;
    /** Path recalc throttle: re-issuing a path every tick is wasted work. */
    private int navCooldown;
    /** The next landed strike is the 8.0 "sand-break" opener. */
    private boolean firstStrike;

    public SandMantisEntity(EntityType<? extends SandMantisEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        this.setPathfindingMalus(PathType.WATER, 0.0F);
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 18.0D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 20.0D)
                .add(Attributes.STEP_HEIGHT, 0.6D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2D)
                .add(Attributes.SAFE_FALL_DISTANCE, 5.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_BURIED);
        builder.define(DATA_ATTACK_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // It only picks fights it started: never target while still buried.
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<Player>(this, Player.class, true) {
            @Override
            public boolean canUse() {
                return !SandMantisEntity.this.isBuried() && super.canUse();
            }
        });
    }

    // ------------------------------------------------------------------ state helpers

    public byte mantisState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setMantisState(byte state) {
        this.entityData.set(DATA_STATE, state);
        if (state == STATE_BURIED) {
            this.setNoGravity(true);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
        } else {
            this.setNoGravity(false);
        }
        this.refreshDimensions();
    }

    public boolean isBuried() {
        // entityData is still null while the Entity constructor runs, before defineSynchedData().
        return this.entityData != null && this.mantisState() == STATE_BURIED;
    }

    /**
     * The buried hitbox is a different size, so both sides have to recompute it when the synced
     * state changes (same pattern vanilla's Phantom uses for its size).
     */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATE.equals(key)) {
            this.refreshDimensions();
            this.setNoGravity(this.isBuried());
        }
    }

    public int attackTicks() {
        return this.entityData.get(DATA_ATTACK_TICKS);
    }

    private void setAttackTicks(int ticks) {
        this.entityData.set(DATA_ATTACK_TICKS, ticks);
    }

    public boolean isMidAction() {
        return this.mantisState() == STATE_EMERGING || this.mantisState() == STATE_DIGGING;
    }

    private boolean isSolarStormActive() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!serverLevel.dimension().location().equals(MERCURY_DIMENSION)) {
            return false;
        }
        return SolarStormManager.state(serverLevel.getServer()).isActive();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return this.isBuried() ? BURIED_DIMENSIONS : super.getDefaultDimensions(pose);
    }

    // ------------------------------------------------------------------ spawning

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.SPAWN_EGG) {
            this.setMantisState(STATE_BURIED);
            this.stateTicks = 0;
            this.firstStrike = false;
        }
        return data;
    }

    // ------------------------------------------------------------------ server tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        switch (this.mantisState()) {
            case STATE_BURIED -> this.tickBuried();
            case STATE_EMERGING -> this.tickEmerging();
            case STATE_DIGGING -> this.tickDigging();
            default -> this.tickActive();
        }
    }

    private void tickBuried() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }

        // The storm is the one thing that flushes it out without being stepped on.
        if (this.isSolarStormActive()) {
            this.breakOut(false);
            return;
        }

        Player trigger = this.level().getNearestPlayer(this, AMBUSH_RANGE);
        if (trigger != null && this.canAmbush(trigger)) {
            this.setTarget(trigger);
            this.breakOut(true);
            return;
        }

        // If the sand underneath is gone (mined, blasted), it has nothing to hide in.
        BlockPos below = this.blockPosition().below();
        if (!this.level().getBlockState(below).isSolid()) {
            this.breakOut(false);
        }
    }

    private boolean canAmbush(Player player) {
        return !player.isSpectator()
                && !player.isCreative()
                && player.onGround()
                && this.hasLineOfSight(player);
    }

    private void tickEmerging() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (--this.stateTicks <= 0) {
            this.setMantisState(STATE_ACTIVE);
            this.huntTicks = HUNT_TICKS;
            this.attackCooldown = 6;
            this.playSound(SoundEvents.SILVERFISH_HURT, 0.6F, 0.7F);
            this.emitSandBurst(14);
        }
    }

    private void tickActive() {
        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }

        if (this.attackTicks() > 0) {
            int left = this.attackTicks() - 1;
            this.setAttackTicks(left);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (left == ATTACK_TICKS - 1 - ATTACK_HIT_TICK) {
                this.landStrike();
            }
            return;
        }

        LivingEntity target = this.getTarget();
        boolean storm = this.isSolarStormActive();

        if (target != null && !target.isAlive()) {
            this.setTarget(null);
            target = null;
        }

        if (!storm) {
            if (target == null || --this.huntTicks <= 0) {
                this.startDigging(false);
                return;
            }
        } else {
            // Storm: stay on the surface and keep crawling, even with nobody around.
            this.huntTicks = HUNT_TICKS;
        }

        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            this.setTarget(null);
            return;
        }

        if (target != null) {
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distanceSqr = this.distanceToSqr(target);
            if (distanceSqr > ATTACK_RANGE * ATTACK_RANGE) {
                if (--this.navCooldown <= 0) {
                    this.navCooldown = 8;
                    double speed = storm ? 1.5D : (this.huntTicks > HUNT_TICKS - 60 ? 1.2D : 1.0D);
                    this.getNavigation().moveTo(target, speed);
                }
            } else if (this.attackCooldown <= 0 && this.hasLineOfSight(target)) {
                this.startAttack();
            } else {
                this.getNavigation().stop();
            }
        } else if (storm) {
            this.getNavigation().stop();
        }
    }

    private void tickDigging() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (--this.stateTicks <= 0) {
            this.setMantisState(STATE_BURIED);
            this.setTarget(null);
            this.emitSandBurst(10);
        }
    }

    // ------------------------------------------------------------------ actions

    /** Bursts out of the sand: 9 ticks of emerge, then the 8.0 opener is armed. */
    public void breakOut(boolean ambush) {
        if (this.mantisState() == STATE_EMERGING || this.isDeadOrDying()) {
            return;
        }
        this.setMantisState(STATE_EMERGING);
        this.stateTicks = EMERGE_TICKS;
        this.firstStrike = ambush;
        this.attackCooldown = 0;
        this.setAttackTicks(0);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SAND_BREAK, 1.0F, ambush ? 0.85F : 1.05F);
        this.emitSandBurst(16);
    }

    /** Digs back under the sand, looking for a sand tile within 4 blocks first. */
    private void startDigging(boolean storm) {
        if (this.isMidAction() || this.isDeadOrDying()) {
            return;
        }
        BlockPos spot = this.findBurrowSpot();
        if (spot != null) {
            this.setPos(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
        }
        this.setMantisState(STATE_DIGGING);
        this.stateTicks = DIG_TICKS;
        this.setAttackTicks(0);
        this.setTarget(null);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SAND_BREAK, 0.9F, 0.8F);
        this.emitSandBurst(10);
    }

    @Nullable
    private BlockPos findBurrowSpot() {
        BlockPos origin = this.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-BURROW_RADIUS, -2, -BURROW_RADIUS),
                origin.offset(BURROW_RADIUS, 2, BURROW_RADIUS))) {
            BlockState below = this.level().getBlockState(pos.below());
            if (below.is(MNABlocks.MERCURY_SAND.get())
                    && this.level().getBlockState(pos).isAir()
                    && this.level().getBlockState(pos.above()).isAir()) {
                double distance = pos.distSqr(origin);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }

    private void startAttack() {
        this.setAttackTicks(ATTACK_TICKS);
        this.attackCooldown = ATTACK_COOLDOWN;
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playSound(SoundEvents.SILVERFISH_AMBIENT, 0.65F, 0.8F);
    }

    /** The only frame that deals damage: a short arc in front of the head. */
    private void landStrike() {
        Vec3 look = this.getLookAngle();
        AABB area = this.getBoundingBox().inflate(ATTACK_HIT_RANGE).expandTowards(look.scale(1.2D));
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : this.level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != this && entity.isAlive() && entity instanceof Player)) {
            Vec3 toTarget = candidate.position().subtract(this.position());
            if (toTarget.horizontalDistanceSqr() > ATTACK_HIT_RANGE * ATTACK_HIT_RANGE) {
                continue;
            }
            if (toTarget.normalize().dot(look) < 0.35D) {
                continue;
            }
            double distance = toTarget.lengthSqr();
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        if (best == null) {
            return;
        }

        float damage = this.firstStrike ? FIRST_STRIKE_DAMAGE : NORMAL_STRIKE_DAMAGE;
        float knockback = this.firstStrike ? 1.0F : 0.6F;
        if (best.hurt(this.damageSources().mobAttack(this), damage)) {
            best.knockback(knockback, -look.x, -look.z);
            if (best instanceof Player player) {
                player.hurtMarked = true;
            }
        }
        this.firstStrike = false;
        this.playSound(SoundEvents.SAND_BREAK, 0.7F, 1.2F);
        this.emitSandBurst(6);
    }

    private void emitSandBurst(int count) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockParticleOption sand = new BlockParticleOption(
                ParticleTypes.BLOCK, MNABlocks.MERCURY_SAND.get().defaultBlockState());
        serverLevel.sendParticles(sand, this.getX(), this.getY() + 0.12D, this.getZ(), count,
                0.45D, 0.08D, 0.45D, 0.03D);
        serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                this.getX(), this.getY() + 0.1D, this.getZ(),
                Math.max(2, count / 4), 0.25D, 0.05D, 0.25D, 0.01D);
    }

    // ------------------------------------------------------------------ damage / death / loot

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isDeadOrDying()) {
            return false;
        }
        boolean damaged = super.hurt(source, amount);
        if (damaged && !this.level().isClientSide()) {
            if (this.mantisState() == STATE_BURIED) {
                // Ranged hits are the documented counter: any damage flushes it out.
                this.breakOut(false);
            }
            if (source.getEntity() instanceof LivingEntity attacker) {
                this.setTarget(attacker);
            }
            this.huntTicks = HUNT_TICKS;
        }
        return damaged;
    }

    @Override
    public boolean isPushable() {
        return !this.isBuried() && super.isPushable();
    }

    /**
     * It is literally made of the ground: daylight must not set it on fire while it waits under
     * the sand, or the whole ambush loop would be a firework every morning.
     */
    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.4D);
    }

    @Override
    public float getPickRadius() {
        return 0.25F;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(MercuryModule.NAMESPACE, "entities/sand_mantis"));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("MantisState", this.mantisState());
        tag.putInt("StateTicks", this.stateTicks);
        tag.putInt("AttackCooldown", this.attackCooldown);
        tag.putInt("HuntTicks", this.huntTicks);
        tag.putBoolean("FirstStrike", this.firstStrike);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        byte state = tag.getByte("MantisState");
        this.stateTicks = tag.getInt("StateTicks");
        this.attackCooldown = Math.max(0, tag.getInt("AttackCooldown"));
        this.huntTicks = Math.max(0, tag.getInt("HuntTicks"));
        this.firstStrike = tag.getBoolean("FirstStrike");
        if (state == STATE_DIGGING || state == STATE_EMERGING) {
            state = STATE_ACTIVE;
        }
        if (state == STATE_ACTIVE && this.huntTicks <= 0) {
            this.huntTicks = HUNT_TICKS;
        }
        this.setMantisState(state);
        this.setAttackTicks(0);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return this.isBuried() ? null : SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.45F;
    }

    @Override
    public float getVoicePitch() {
        return 0.85F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.SAND_STEP, 0.16F, 1.0F);
    }

    // ------------------------------------------------------------------ spawn rule

    /**
     * Natural spawns need a mercury-sand floor with two air blocks above. Because the addon only
     * lays {@code mercury_sand} on the Dry Seabed bed (and in impact craters), this single check
     * keeps the mantis off the hills — exactly the "only the riverbed floor" rule.
     */
    public static <T extends SandMantisEntity> boolean checkSpawnRules(
            EntityType<T> type, ServerLevelAccessor level, MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (!level.getLevel().dimension().location().equals(MERCURY_DIMENSION)) {
            return false;
        }
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        return level.getBlockState(pos.below()).is(MNABlocks.MERCURY_SAND.get());
    }

    // ------------------------------------------------------------------ client animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // One controller only: every state drives the same bone set.
        controllers.add(new AnimationController<>(this, "main", 3, this::mainController));
    }

    private PlayState mainController(AnimationState<SandMantisEntity> state) {
        AnimationController<?> controller = state.getController();

        if (this.deathTime > 0) {
            controller.setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }

        byte current = this.mantisState();
        if (current == STATE_DIGGING) {
            controller.setAnimation(ANIM_DIG);
            return PlayState.CONTINUE;
        }
        if (current == STATE_BURIED) {
            controller.setAnimation(ANIM_BURIED);
            return PlayState.CONTINUE;
        }
        if (current == STATE_EMERGING) {
            controller.setAnimation(ANIM_EMERGE);
            return PlayState.CONTINUE;
        }

        if (this.attackTicks() > 0) {
            controller.setAnimation(ANIM_ATTACK);
            return PlayState.CONTINUE;
        }

        float speed = this.walkAnimation.speed();
        if (speed > 0.06F) {
            controller.setAnimationSpeed(Mth.clamp(0.9D + speed * 1.6D, 0.9D, 2.0D)).setAnimation(ANIM_WALK);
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
