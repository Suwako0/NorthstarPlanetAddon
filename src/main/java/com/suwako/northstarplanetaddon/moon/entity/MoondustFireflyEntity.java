package com.suwako.northstarplanetaddon.moon.entity;

import com.suwako.northstarplanetaddon.moon.MoonModule;
import com.suwako.northstarplanetaddon.moon.registry.NMABlocks;
import com.suwako.northstarplanetaddon.moon.registry.NMAItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.OptionalLong;

/**
 * 月尘萤 / Moondust Firefly — a tiny, harmless ambient insect that hovers over the Moonforest floor
 * and glows at the tip of its abdomen.
 *
 * <p>It deliberately avoids the vanilla pathfinder: its body is about 0.35 blocks long, its wings
 * reach roughly 0.5 blocks, and the Moon forest is full of trunks and flowers. Instead it keeps a home point and a
 * steering target, drifts towards it with a small sinusoidal bob, and only uses block lookups for
 * its perch search and for the day-despawn rule. This also means it keeps flying when a path would
 * report "no route", which is what an ambient mob should do.</p>
 *
 * <p>Life cycle:</p>
 * <ul>
 *     <li>spawns in groups of 3–6 in the Moonforest at light 7 or less, only where the block below
 *         is in {@code #moon_forest_spawnable} and the spawn cell plus the cell above are air;</li>
 *     <li>flies around its home for 200–400 ticks, then looks for a nearby Moon Bloom or
 *         Dreamsleep Grass, lands on it for 60 ticks and takes off again;</li>
 *     <li>a player within 4 blocks startles it 1.5 blocks upward and away for about a second;</li>
 *     <li>during the dimension's fixed daytime it fades out after 200 ticks instead of burning;</li>
 *     <li>a glass bottle captures it and turns it into {@code moondust_firefly_jar};</li>
 *     <li>death scatters eight {@code GLOW} particles and startles other fireflies within 3 blocks.</li>
 * </ul>
 */
public class MoondustFireflyEntity extends Mob implements GeoEntity {

    /** Synced so the client animation controller can switch between the folded-wing idle and flight. */
    private static final EntityDataAccessor<Boolean> DATA_PERCHED = SynchedEntityData.defineId(
            MoondustFireflyEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("fly");

    /** A firefly that has seen daylight for this many ticks quietly disappears (no fire damage). */
    public static final int DAYLIGHT_DESPAWN_TICKS = 200;
    /** 60 ticks on a flower, matching the 3-second mood of the perched idle. */
    private static final int PERCH_TICKS = 60;
    /** Startled for 25 ticks (1.25 s): one quick upward drift, then normal wandering resumes. */
    private static final int STARTLE_TICKS = 25;
    /** Moon Bloom / Dreamsleep Grass search radius around the home point. */
    private static final int PERCH_SEARCH_RADIUS = 8;
    /** Hovering drift speed in blocks per tick (about 1.0 block/s); the startle multiplier is 1.8. */
    private static final double HOVER_SPEED = 0.0525D;

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

    /** Wander centre, set on the first server tick and persisted across chunk reloads. */
    @Nullable
    private BlockPos homePos;
    /** Current steering target while flying; null means "pick a new one". */
    @Nullable
    private Vec3 flightTarget;
    /** Target block above a flower while descending; null when not perching. */
    @Nullable
    private BlockPos perchTarget;

    private int retargetTicks;
    private int startleTicks;
    private int perchCooldown;
    private int perchedTicks;
    private int daylightTicks;

    public MoondustFireflyEntity(EntityType<? extends MoondustFireflyEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.setPathfindingMalus(PathType.WATER, -1.0F);
        this.setPathfindingMalus(PathType.LAVA, -1.0F);
        this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0F);
        this.xpReward = 0;
        this.perchCooldown = 200 + this.random.nextInt(200);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FLYING_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 8.0D)
                .add(Attributes.SAFE_FALL_DISTANCE, 999.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PERCHED, false);
    }

    // ------------------------------------------------------------------ client animation

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        // One controller only. A second controller on the same bones would fight this one and the
        // wings would look frozen whenever both branches tried to drive them.
        controllers.add(new AnimationController<>(this, "main", 4, this::mainController));
    }

    private PlayState mainController(AnimationState<MoondustFireflyEntity> state) {
        if (this.isPerched()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_IDLE);
        } else {
            double speed = 1.0D + Math.min(1.25D, this.getDeltaMovement().length() * 14.0D);
            state.getController().setAnimationSpeed(speed).setAnimation(ANIM_FLY);
        }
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

    // ------------------------------------------------------------------ state helpers

    /** True while sitting on a flower; drives the folded-wing idle clip and freezes movement. */
    public boolean isPerched() {
        return this.entityData.get(DATA_PERCHED);
    }

    private void setPerched(boolean perched) {
        this.entityData.set(DATA_PERCHED, perched);
    }

    /** True during the short upward flit triggered by a nearby player. */
    public boolean isStartled() {
        return this.startleTicks > 0;
    }

    // ------------------------------------------------------------------ server tick

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        if (this.homePos == null) {
            this.homePos = this.blockPosition();
        }

        if (this.isDaytime()) {
            if (++this.daylightTicks >= DAYLIGHT_DESPAWN_TICKS) {
                // Ambient mobs fade out instead of burning; no drops, no death animation.
                this.discard();
                return;
            }
        } else {
            this.daylightTicks = 0;
        }

        // Even a perched firefly flits away when a player walks into its flower.
        Player nearby = this.level().getNearestPlayer(this, 4.0D);
        if (nearby != null && !nearby.isSpectator() && this.startleTicks <= 0) {
            this.startleFrom(nearby);
        }

        if (this.isPerched()) {
            this.tickPerched();
        } else {
            this.tickFlight();
        }

    }

    private void tickFlight() {
        if (this.startleTicks > 0) {
            this.startleTicks--;
        }
        if (this.perchCooldown > 0) {
            this.perchCooldown--;
        }

        // A flower run takes priority over ordinary wandering; it is still steering, not pathfinding.
        if (this.perchTarget != null) {
            Vec3 target = Vec3.atCenterOf(this.perchTarget).add(0.0D, -0.5D, 0.0D);
            if (this.position().distanceToSqr(target) < 0.10D) {
                this.landOnPerch();
                return;
            }
            this.steerTowards(target, 1.0D);
            return;
        }

        if (this.tryStartPerch()) {
            return;
        }

        if (this.flightTarget == null
                || --this.retargetTicks <= 0
                || this.position().distanceToSqr(this.flightTarget) < 0.16D) {
            this.pickWanderTarget();
        }
        this.steerTowards(this.flightTarget, this.startleTicks > 0 ? 1.8D : 1.0D);
    }

    private void tickPerched() {
        this.setDeltaMovement(Vec3.ZERO);
        if (this.perchTarget != null) {
            Vec3 anchor = Vec3.atCenterOf(this.perchTarget);
            this.setPos(anchor.x, anchor.y - 0.5D, anchor.z);
        }
        if (--this.perchedTicks <= 0) {
            this.setPerched(false);
            this.perchTarget = null;
            this.perchCooldown = 200 + this.random.nextInt(200);
            this.flightTarget = this.position().add(0.0D, 0.8D, 0.0D);
            this.retargetTicks = 30;
        }
    }

    private void landOnPerch() {
        if (this.perchTarget == null) {
            return;
        }
        this.setPerched(true);
        this.perchedTicks = PERCH_TICKS;
        this.setDeltaMovement(Vec3.ZERO);
        Vec3 anchor = Vec3.atCenterOf(this.perchTarget);
        // The model's feet sit at y=0 after the 0.55 render scale is applied; put the entity centre
        // just above the flower so it reads as landed rather than floating.
        this.setPos(anchor.x, anchor.y - 0.5D, anchor.z);
        this.playSound(SoundEvents.BEE_LOOP, 0.10F, 2.2F);
    }

    private void pickWanderTarget() {
        BlockPos home = this.homePos == null ? this.blockPosition() : this.homePos;
        double x = home.getX() + 0.5D + (this.random.nextDouble() * 2.0D - 1.0D) * 4.0D;
        double z = home.getZ() + 0.5D + (this.random.nextDouble() * 2.0D - 1.0D) * 4.0D;
        int ground = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(x), Mth.floor(z));
        double base = Math.max(ground + 0.45D, home.getY() + 0.4D);
        double y = base + this.random.nextDouble() * 1.4D;
        this.flightTarget = new Vec3(x, y, z);
        this.retargetTicks = 60 + this.random.nextInt(80);
    }

    private void steerTowards(Vec3 target, double speedMultiplier) {
        Vec3 offset = target.subtract(this.position());
        Vec3 desired;
        if (offset.lengthSqr() < 0.0025D) {
            desired = Vec3.ZERO;
        } else {
            desired = offset.normalize().scale(HOVER_SPEED * speedMultiplier);
        }
        // A small vertical sine makes the hover read as alive even when it is holding position.
        double bob = Math.sin((this.tickCount + (this.getId() & 7)) * 0.22D) * 0.004D;
        desired = desired.add(0.0D, bob, 0.0D);

        Vec3 old = this.getDeltaMovement();
        this.setDeltaMovement(old.scale(0.55D).add(desired.scale(0.45D)));

        if (offset.lengthSqr() > 0.0025D) {
            double dx = target.x - this.getX();
            double dz = target.z - this.getZ();
            float yaw = (float) (Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
            this.setYRot(yaw);
            this.yRotO = yaw;
            this.setYHeadRot(yaw);
            this.yHeadRotO = yaw;
        }
    }

    private void startleFrom(Player player) {
        this.startleTicks = STARTLE_TICKS;
        this.setPerched(false);
        this.perchTarget = null;

        Vec3 away = this.position().subtract(player.position());
        if (away.horizontalDistanceSqr() < 0.01D) {
            away = new Vec3(this.random.nextDouble() - 0.5D, 0.0D, this.random.nextDouble() - 0.5D);
        }
        Vec3 horizontal = new Vec3(away.x, 0.0D, away.z);
        if (horizontal.lengthSqr() < 0.001D) {
            horizontal = new Vec3(1.0D, 0.0D, 0.0D);
        }
        this.flightTarget = this.position()
                .add(horizontal.normalize().scale(1.5D))
                .add(0.0D, 1.5D, 0.0D);
        this.retargetTicks = STARTLE_TICKS + 5;
        this.playSound(SoundEvents.BEE_LOOP, 0.24F, 2.1F);
    }

    /** Called by a dying firefly to make its neighbours flit away too. */
    public void startle() {
        this.setPerched(false);
        this.perchTarget = null;
        this.startleTicks = Math.max(this.startleTicks, STARTLE_TICKS);
        this.flightTarget = this.position().add(
                (this.random.nextDouble() - 0.5D) * 2.0D, 1.6D, (this.random.nextDouble() - 0.5D) * 2.0D);
        this.retargetTicks = STARTLE_TICKS + 5;
    }

    // ------------------------------------------------------------------ perching

    /**
     * Every 200–400 ticks (plus a random per-tick gate, so the search is spread out) the firefly
     * looks for a Moon Bloom or Dreamsleep Grass within eight blocks and flies down to it.
     */
    private boolean tryStartPerch() {
        if (this.perchCooldown > 0 || this.random.nextInt(40) != 0) {
            return false;
        }
        BlockPos home = this.homePos == null ? this.blockPosition() : this.homePos;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                home.offset(-PERCH_SEARCH_RADIUS, -3, -PERCH_SEARCH_RADIUS),
                home.offset(PERCH_SEARCH_RADIUS, 3, PERCH_SEARCH_RADIUS))) {
            BlockState state = this.level().getBlockState(pos);
            if (!state.is(NMABlocks.MOON_BLOOM.get()) && !state.is(NMABlocks.DREAMSLEEP_GRASS.get())) {
                continue;
            }
            BlockPos above = pos.above();
            if (!this.level().getBlockState(above).isAir()) {
                continue;
            }
            double distance = this.position().distanceToSqr(Vec3.atCenterOf(above));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = above.immutable();
            }
        }
        if (best == null) {
            this.perchCooldown = 120;
            return false;
        }
        this.perchTarget = best;
        this.flightTarget = null;
        return true;
    }

    // ------------------------------------------------------------------ day / night

    /**
     * The Moon dimension reports a fixed time (it is an eternal night), so it never despawns there.
     * In a normal day/night dimension the vanilla day half applies instead.
     */
    private boolean isDaytime() {
        OptionalLong fixedTime = this.level().dimensionType().fixedTime();
        if (fixedTime.isPresent()) {
            long time = fixedTime.getAsLong();
            return time >= 0L && time < 12000L;
        }
        return this.level().getDayTime() % 24000L < 12000L;
    }

    // ------------------------------------------------------------------ capture / loot

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.GLASS_BOTTLE)) {
            if (!this.level().isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                ItemStack jar = new ItemStack(NMAItems.MOONDUST_FIREFLY_JAR.get());
                if (!player.getInventory().add(jar)) {
                    player.drop(jar, false);
                }
                this.playSound(SoundEvents.BOTTLE_FILL, 1.0F, 1.7F);
                this.discard();
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(MoonModule.NAMESPACE, "entities/moondust_firefly"));
    }

    @Override
    public void die(DamageSource damageSource) {
        if (this.level() instanceof ServerLevel serverLevel) {
            for (int i = 0; i < 8; i++) {
                serverLevel.sendParticles(ParticleTypes.GLOW,
                        this.getX(), this.getY() + 0.15D, this.getZ(),
                        1, 0.14D, 0.14D, 0.14D, 0.01D);
            }
            for (MoondustFireflyEntity other : serverLevel.getEntitiesOfClass(
                    MoondustFireflyEntity.class, this.getBoundingBox().inflate(3.0D),
                    other -> other != this && other.isAlive())) {
                other.startle();
            }
        }
        super.die(damageSource);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.BEE_LOOP;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEE_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.22F;
    }

    @Override
    public float getVoicePitch() {
        return 1.75F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    // ------------------------------------------------------------------ misc

    @Override
    public boolean isPushable() {
        return false;
    }

    /** The wings reach beyond the 0.3-block hitbox; keep them from popping at the screen edge. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(0.35D);
    }

    /** A 0.3-block insect is otherwise very hard to right-click with a glass bottle. */
    @Override
    public float getPickRadius() {
        return 0.25F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // Wings, not feet: vanilla step sounds would be louder than the whole insect.
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.homePos != null) {
            tag.putLong("HomePos", this.homePos.asLong());
        }
        tag.putInt("PerchCooldown", this.perchCooldown);
        tag.putInt("DaylightTicks", this.daylightTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("HomePos")) {
            this.homePos = BlockPos.of(tag.getLong("HomePos"));
        }
        this.perchCooldown = Math.max(0, tag.getInt("PerchCooldown"));
        this.daylightTicks = Math.max(0, tag.getInt("DaylightTicks"));
    }
}
