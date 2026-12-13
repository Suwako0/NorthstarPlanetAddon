package com.suwako.northstarplanetaddon.moon.entity;

import com.suwako.northstarplanetaddon.moon.entity.ai.MoonRabbitGoldenCarrotGoal;
import com.suwako.northstarplanetaddon.moon.entity.ai.MoonRabbitPoseGoal;
import com.suwako.northstarplanetaddon.moon.registry.NMAEntityTypes;
import com.suwako.northstarplanetaddon.moon.registry.NMAItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import org.jetbrains.annotations.Nullable;

/**
 * 月兔 / Moon Rabbit — a small, peaceful lunar rabbit that hops across the Moonforest floor and
 * shelters under Moonlight trees. Colour-matched to the pale, moonlit palette of the biome.
 * <p>
 * Interaction model: it begs when you hold a golden carrot, and it trades for one you drop. Both are
 * driven by real goals (priority 0-3) rather than by {@code tick()} poking the navigation, so they
 * never fight panic, tempt or breeding.
 */
public class MoonRabbitEntity extends Animal {

    /** Drives the idle keyframe animation in {@code NMAAnimations}; walking uses animateWalk. */
    public final AnimationState idleAnimationState = new AnimationState();

    /** 月兔拜月 — the occasional mid-Autumn moon gazing pose. */
    public final AnimationState gazeAnimationState = new AnimationState();

    /** Ticks the moon gazing clip lasts; matches {@code MOON_RABBIT_GAZE}'s 3.5 s length. */
    private static final int GAZE_TICKS = 70;

    /** A player holding a golden carrot within this radius makes the rabbit perform its cute pose. */
    public static final double GOLDEN_CARROT_RADIUS = 8.0D;
    /** 2.8 seconds, exactly matching {@code entity_animations/moon_rabbit/golden_carrot_cute.json}. */
    public static final int GOLDEN_CARROT_ACTION_TICKS = 56;
    /** Cooldown between two poses/trades so a nearby player cannot loop them. */
    public static final int GOLDEN_CARROT_COOLDOWN_TICKS = 80;
    /** 2.4 seconds, exactly matching {@code entity_animations/moon_rabbit/golden_carrot_eat.json}. */
    public static final int GOLDEN_CARROT_EAT_TICKS = 48;

    private static final EntityDataAccessor<Boolean> GOLDEN_CARROT_CUTE = SynchedEntityData.defineId(
            MoonRabbitEntity.class, EntityDataSerializers.BOOLEAN);
    /**
     * Remaining eating ticks, synchronised instead of a plain boolean: the client can then start the
     * clip at the right offset after a chunk reload instead of replaying it from frame 0 while the
     * server is already 30 ticks in.
     */
    private static final EntityDataAccessor<Integer> EATING_TICKS = SynchedEntityData.defineId(
            MoonRabbitEntity.class, EntityDataSerializers.INT);

    /** The synced cute pose played while a nearby player holds a golden carrot. */
    public final AnimationState goldenCarrotCuteAnimationState = new AnimationState();
    /** The synced eating pose played after the rabbit takes a golden carrot. */
    public final AnimationState goldenCarrotEatAnimationState = new AnimationState();

    private int idleAnimationTimeout;
    private int gazeCooldown;
    private int gazeUntil;
    /** Last synchronised eating countdown the client saw, used to fast-forward after a reload. */
    private int lastSeenEatTicks;
    /** Server-side countdown of the cute pose; the synced boolean mirrors {@code > 0}. */
    private int goldenCarrotActionTicks;
    private int goldenCarrotCooldown;

    public MoonRabbitEntity(EntityType<? extends MoonRabbitEntity> entityType, Level level) {
        super(entityType, level);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        this.gazeCooldown = this.random.nextInt(200) + 80;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.SAFE_FALL_DISTANCE, 6.0D)
                .add(Attributes.STEP_HEIGHT, 1.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GOLDEN_CARROT_CUTE, false);
        builder.define(EATING_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Panic outranks the pose goal below, so a hurt rabbit always runs even mid-pose.
        this.goalSelector.addGoal(1, new PanicGoal(this, 1.6D));
        this.goalSelector.addGoal(2, new MoonRabbitPoseGoal(this));
        this.goalSelector.addGoal(3, new MoonRabbitGoldenCarrotGoal(this, 1.15D));
        this.goalSelector.addGoal(4, new BreedGoal(this, 0.9D));
        this.goalSelector.addGoal(5, new TemptGoal(this, 1.0D, stack -> stack.is(NMAItems.MOON_BLOOM.get()), false));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide()) {
            this.setupAnimationStates();
            this.updateGoldenCarrotAnimationStates();
        } else {
            this.tickEating();
            this.tickCooldown();
        }
    }

    // ------------------------------------------------------------------ golden carrot state

    /** True while the server-synchronised cute pose is playing. */
    public boolean isGoldenCarrotCuteActionActive() {
        return this.entityData.get(GOLDEN_CARROT_CUTE);
    }

    /** True while the rabbit is consuming a golden carrot. */
    public boolean isEatingGoldenCarrot() {
        return this.entityData.get(EATING_TICKS) > 0;
    }

    /** Remaining eating ticks, synced; the client uses it to fast-forward the clip after a reload. */
    public int getGoldenCarrotEatTicks() {
        return this.entityData.get(EATING_TICKS);
    }

    /** Ticks left of the current cute pose (0 when it is not playing). */
    public int getGoldenCarrotActionTicks() {
        return this.goldenCarrotActionTicks;
    }

    public boolean isGoldenCarrotCooldownActive() {
        return this.goldenCarrotCooldown > 0;
    }

    /** Lets the pose goal start a fresh cute animation. */
    public void beginGoldenCarrotPose() {
        this.goldenCarrotActionTicks = GOLDEN_CARROT_ACTION_TICKS;
        this.entityData.set(GOLDEN_CARROT_CUTE, true);
    }

    /** Called by the pose goal once the pose finishes. */
    public void endGoldenCarrotPose() {
        this.goldenCarrotActionTicks = 0;
        this.entityData.set(GOLDEN_CARROT_CUTE, false);
        this.goldenCarrotCooldown = GOLDEN_CARROT_COOLDOWN_TICKS;
    }

    /** Called by the pose goal each tick it keeps the pose alive. */
    public void tickGoldenCarrotPose() {
        if (this.goldenCarrotActionTicks > 0) {
            this.goldenCarrotActionTicks--;
        }
        if (this.goldenCarrotActionTicks <= 0) {
            this.endGoldenCarrotPose();
        }
    }

    private void tickCooldown() {
        if (this.goldenCarrotCooldown > 0) {
            this.goldenCarrotCooldown--;
        }
    }

    /** Counts the eating window down and pays out once. Safe to call every server tick. */
    private void tickEating() {
        int remaining = this.entityData.get(EATING_TICKS);
        if (remaining <= 0) {
            // Hardening: a desynced flag can never strand the rabbit in the eating pose forever.
            if (remaining != 0) {
                this.entityData.set(EATING_TICKS, 0);
            }
            return;
        }
        remaining--;
        this.entityData.set(EATING_TICKS, remaining);
        if (remaining == 0) {
            // The temporary stack gives the rabbit the standard golden-carrot eating sound/particles
            // without consuming a player's inventory stack.
            this.eat(this.level(), new ItemStack(Items.GOLDEN_CARROT));
            this.spawnAtLocation(this.random.nextFloat() < 0.10F
                    ? new ItemStack(NMAItems.MOON_PEARL.get())
                    : new ItemStack(NMAItems.MOONCAKE.get()), 0.45F);
            this.goldenCarrotCooldown = GOLDEN_CARROT_COOLDOWN_TICKS;
        }
    }

    /** Whether the dropped-item goal may begin a new golden-carrot trade. */
    public boolean canStartGoldenCarrotTrade() {
        return !this.isEatingGoldenCarrot() && !this.isGoldenCarrotCuteActionActive();
    }

    /** Starts the eating pose (also used when a player feeds the rabbit by hand). */
    public void beginEatingGoldenCarrot() {
        this.goldenCarrotActionTicks = 0;
        this.entityData.set(GOLDEN_CARROT_CUTE, false);
        this.entityData.set(EATING_TICKS, GOLDEN_CARROT_EAT_TICKS);
        this.getNavigation().stop();
    }

    /**
     * Takes exactly one golden carrot from a dropped stack, then holds still while the eating
     * animation plays.
     * <p>
     * Only {@link ItemEntity#setItem} is used here. Also calling {@code take()} would fire a second
     * client sync (a {@code TakeItemEntity} packet) on top of the data update, so a stack of two
     * carrots would show as zero on the client while the server kept one — an invisible, phantom
     * trade. The stack is copied before shrinking because {@code ItemStack} has no {@code equals},
     * so mutating the live instance would not mark the synched value dirty.
     */
    public void consumeDroppedGoldenCarrot(ItemEntity itemEntity) {
        if (this.level().isClientSide() || !this.canStartGoldenCarrotTrade()
                || itemEntity.isRemoved() || itemEntity.hasPickUpDelay()
                || !itemEntity.getItem().is(Items.GOLDEN_CARROT)) {
            return;
        }

        ItemStack remaining = itemEntity.getItem().copy();
        remaining.shrink(1);
        itemEntity.setItem(remaining);
        this.onItemPickup(itemEntity);
        if (remaining.isEmpty()) {
            itemEntity.discard();
        }
        this.beginEatingGoldenCarrot();
    }

    /** Right-click hand feeding: the pose the rabbit already begs for must also work by hand. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.GOLDEN_CARROT) && this.canStartGoldenCarrotTrade()) {
            if (!this.level().isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                this.beginEatingGoldenCarrot();
                this.playSound(SoundEvents.RABBIT_AMBIENT, 0.6F, 1.3F);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------ client animation state

    private void updateGoldenCarrotAnimationStates() {
        updateAnimationState(this.goldenCarrotCuteAnimationState, this.isGoldenCarrotCuteActionActive());

        int eatTicks = this.getGoldenCarrotEatTicks();
        boolean wasEating = this.lastSeenEatTicks > 0;
        updateAnimationState(this.goldenCarrotEatAnimationState, eatTicks > 0);
        if (eatTicks > 0 && !wasEating && eatTicks < GOLDEN_CARROT_EAT_TICKS) {
            // Reloaded (or first seen) mid-bite: the client only knows "N ticks left", so jump the
            // one-shot clip to the frame the server is actually on instead of replaying the first chew.
            this.goldenCarrotEatAnimationState.fastForward(GOLDEN_CARROT_EAT_TICKS - eatTicks, 1.0F);
        }
        this.lastSeenEatTicks = eatTicks;
    }

    private void updateAnimationState(AnimationState animationState, boolean active) {
        if (active) {
            animationState.startIfStopped(this.tickCount);
        } else {
            animationState.stop();
        }
    }

    private void setupAnimationStates() {
        if (this.idleAnimationTimeout <= 0) {
            this.idleAnimationTimeout = this.random.nextInt(60) + 100;
            this.idleAnimationState.startIfStopped(this.tickCount);
        } else {
            --this.idleAnimationTimeout;
        }

        // 月兔拜月: every so often the rabbit stops and turns its face to the moon. Frozen while a
        // carrot pose is on screen — otherwise the gaze would be "played" invisibly and pop in at a
        // random phase when the pose ends.
        if (this.isGoldenCarrotCuteActionActive() || this.isEatingGoldenCarrot()) {
            return;
        }
        if (this.gazeUntil > 0) {
            if (this.tickCount >= this.gazeUntil) {
                this.gazeUntil = 0;
                this.gazeAnimationState.stop();
            }
        } else if (--this.gazeCooldown <= 0) {
            this.gazeCooldown = this.random.nextInt(500) + 700;
            this.gazeUntil = this.tickCount + GAZE_TICKS;
            this.gazeAnimationState.startIfStopped(this.tickCount);
        }
    }

    // ------------------------------------------------------------------ vanilla hooks

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(NMAItems.MOON_BLOOM.get());
    }

    /**
     * Every timing field is persisted: they are server-side counters, not synced flags. Without this a
     * chunk unload mid-trade reloads the rabbit as "cute pose, no timer, no cooldown", which re-fires
     * the pose on the very next tick.
     */
    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GoldenCarrotEatTicks", this.getGoldenCarrotEatTicks());
        tag.putInt("GoldenCarrotActionTicks", this.goldenCarrotActionTicks);
        tag.putInt("GoldenCarrotCooldown", this.goldenCarrotCooldown);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int eatTicks = Math.max(0, Math.min(GOLDEN_CARROT_EAT_TICKS, tag.getInt("GoldenCarrotEatTicks")));
        this.entityData.set(EATING_TICKS, eatTicks);
        this.goldenCarrotActionTicks = Math.max(0,
                Math.min(GOLDEN_CARROT_ACTION_TICKS, tag.getInt("GoldenCarrotActionTicks")));
        this.goldenCarrotCooldown = Math.max(0, tag.getInt("GoldenCarrotCooldown"));
        // Synced flags are rebuilt from the counters so both sides agree after a reload.
        this.entityData.set(GOLDEN_CARROT_CUTE, this.goldenCarrotActionTicks > 0);
    }

    @Override
    public @Nullable MoonRabbitEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        return NMAEntityTypes.MOON_RABBIT.get().create(level);
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.RABBIT_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.RABBIT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RABBIT_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // A real footstep; the "jump" squeak belongs to actual jumps (see jumpFromGround).
        super.playStepSound(pos, state);
    }

    @Override
    public void jumpFromGround() {
        super.jumpFromGround();
        this.playSound(SoundEvents.RABBIT_JUMP, 0.35F, 1.0F);
    }
}
