package com.suwako.northstarplanetaddon.moon.entity;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.moon.registry.NMAEntityTypes;
import com.suwako.northstarplanetaddon.moon.registry.NMAItems;
import com.suwako.northstarplanetaddon.moon.registry.NMASounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 梦眠月鹿 — a standalone Moonforest boss. It never naturally spawns; summon it deliberately.
 * <p>
 * The fight is entirely entity/particle driven: no regeneration, shields, arena construction,
 * summoned pillars, safe zones or terrain-changing explosions are used.
 */
public class MoonDeerEntity extends Animal implements GeoEntity {

    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private final MoonDeerMotion motionState = new MoonDeerMotion();

    public MoonDeerMotion motionState() {
        return motionState;
    }
    private static final RawAnimation STAGGER = RawAnimation.begin().thenLoop("stagger");
    private static final RawAnimation WEAKENED = RawAnimation.begin().thenLoop("weakened");
    private static final RawAnimation CUT = RawAnimation.begin().then("antler_cut", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation PHASE = hold("phase");
    private static final RawAnimation DEATH = hold("death");

    private static RawAnimation hold(String name) {
        return RawAnimation.begin().then(name, Animation.LoopType.HOLD_ON_LAST_FRAME);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new DeerController(this));
    }

    private static final class DeerController extends AnimationController<MoonDeerEntity> {
        private float partial;

        DeerController(MoonDeerEntity deer) {
            super(deer, "body", 2, deer::selectMotion);
        }

        @Override
        public void process(GeoModel<MoonDeerEntity> model, AnimationState<MoonDeerEntity> state,
                            Map<String, GeoBone> bones, Map<String, BoneSnapshot> snapshots,
                            double tick, boolean crashWhenCantFindBone) {
            // GeckoLib calls adjustTick before handleAnimationState. Using the previous
            // frame's partial here makes the skill jump backwards at every tick boundary.
            partial = state.getPartialTick();
            super.process(model, state, bones, snapshots, tick, crashWhenCantFindBone);
        }

        // Retain GeckoLib's transition clock, but sample running skills on server time.
        // This also seeks straight to the landing on a short entrance or a late join.
        @Override
        protected double adjustTick(double tick) {
            double local = super.adjustTick(tick);
            NMACombatAnimation action = animatable.getCombatAnimation();
            if (getAnimationState() == State.RUNNING && action != NMACombatAnimation.IDLE
                    && getCurrentRawAnimation() == action.clip) {
                return animatable.animationAge(partial);
            }
            return local;
        }
    }

    private PlayState selectMotion(AnimationState<MoonDeerEntity> state) {
        NMACombatAnimation action = getCombatAnimation();
        RawAnimation motion;
        if (isDeadOrDying()) motion = DEATH;
        else if (action != NMACombatAnimation.IDLE) motion = action.clip;
        else if (isStunned()) motion = STAGGER;
        else if (isPhaseInvulnerable()) motion = PHASE;
        else if (swinging || (state.isCurrentAnimation(CUT) && !state.getController().hasAnimationFinished())) motion = CUT;
        else if (isWeakened()) motion = WEAKENED;
        // The model blends the distance-driven stride over this pose, including during melee.
        else motion = IDLE;
        state.getController().transitionLength(action == NMACombatAnimation.IDLE && motion != CUT ? 3 : 1);
        state.getController().setAnimation(motion);
        return PlayState.CONTINUE;
    }

    private static final int PHASE_INVULNERABILITY_TICKS = 20;
    private static final int STUN_TICKS = 60;
    private static final int WEAKNESS_TICKS = 200;
    /** Boss combat acquisition range; Moon Dust uses the same exact 64-block radius. */
    private static final double TARGET_RANGE = 64.0D;
    private static final double MOON_DUST_RANGE = 64.0D;
    private static final int MOON_DUST_WARNING_TICKS = 4;
    private static final float MOON_DUST_DAMAGE = 6.0F;
    private static final double MOON_DUST_PULL_HORIZONTAL = 1.25D;
    private static final double MOON_DUST_PULL_VERTICAL = 0.20D;

    // ------------------------------------------------------------------ 技能时钟
    //
    // 服务端结算帧与 moon_deer.animation.json 共享 20 tick/s 的时间轴。

    /** 冲刺：0–20 蓄力，21–36 冲出。 */
    public static final int DASH_CHARGE_TICKS = 20;
    public static final int DASH_TOTAL_TICKS = 36;
    /** 弹幕齐射：第 16 tick 开火，28 tick 结束。 */
    public static final int BARRAGE_FIRE_TICK = 16;
    public static final int BARRAGE_TOTAL_TICKS = 28;
    /** 月环：第 10 / 28 tick 各结算一次，40 tick 结束。 */
    public static final int RING_INNER_TICK = 10;
    public static final int RING_OUTER_TICK = 28;
    public static final int RING_TOTAL_TICKS = 40;
    /** 月光射线：0–40 蓄力瞄准，41–100 扫射。 */
    public static final int BEAM_WARNING_TICKS = 40;
    public static final int BEAM_SWEEP_TICKS = 60;
    public static final int BEAM_TOTAL_TICKS = BEAM_WARNING_TICKS + BEAM_SWEEP_TICKS;
    /** 月之雨：0–30 预警圈，第 31 tick 落雨，42 tick 结束。 */
    public static final int MOON_RAIN_WARNING_TICKS = 30;
    public static final int MOON_RAIN_STRIKE_TICK = MOON_RAIN_WARNING_TICKS + 1;
    public static final int MOON_RAIN_TOTAL_TICKS = 42;
    /** 影袭：0–16 潜行，17 瞬移到背后，28 结算伤害（留 11 tick 预警），40 结束。 */
    public static final int SHADOW_TELEPORT_TICK = 17;
    public static final int SHADOW_HIT_TICK = 28;
    public static final int SHADOW_TOTAL_TICKS = 40;
    /** 影袭瞬移后离目标多远。 */
    private static final double SHADOW_BEHIND_DISTANCE = 2.4D;
    /**
     * 影袭结算的命中半径（格）：结算那一 tick 目标必须还在这半径内才算打中。
     *
     * <p>WP-9（9.2.2）：没有这一条时，站在预警圈里侧移出去的玩家照样吃伤害 + 失明，
     * 「躲避」在实际手感上完全无效。</p>
     */
    private static final double SHADOW_HIT_RADIUS = 4.5D;
    /** 月尘拉扯：4 tick 预警，随后结算，12 tick 结束。 */
    public static final int MOON_DUST_TOTAL_TICKS = 12;
    /** 梦陨：0–45 升空，46–61 下砸，第 61 tick 或落地时结算，75 tick 结束。 */
    public static final int METEOR_RISE_TICKS = 45;
    public static final int METEOR_IMPACT_TICK = 61;
    public static final int METEOR_TOTAL_TICKS = 75;

    /** 星月梦幻配色表（纯白 + 淡冰蓝 + 梦境蓝）。 */
    private static final int VFX_WHITE = 0xFFFFFF;
    private static final int VFX_STAR_WHITE = 0xF0F8FF;
    private static final int VFX_PALE_BLUE = 0xB8E6FF;
    private static final int VFX_MOON_BLUE = 0x86CCFF;
    private static final int VFX_DREAM_AZURE = 0x62B2FF;
    private static final int VFX_MIST_BLUE = 0xD8F0FF;

    private static final byte STATE_FLAG_STUNNED = 1 << 0;
    private static final byte STATE_FLAG_WEAKENED = 1 << 1;
    private static final byte STATE_FLAG_PHASE_INVULN = 1 << 2;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.northstar_planet_addon.lunar_deer"),
            BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS);
    private final EnumMap<Skill, Integer> cooldowns = new EnumMap<>(Skill.class);

    /**
     * Hit proxies that make the whole silhouette clickable instead of just one box around the
     * torso. The numbers are read straight off the model, in blocks measured from the hooves with
     * the deer facing -z: width x height, then lateral / forward / height offsets. The main box
     * already covers the legs and the torso, so the parts only fill in what sticks out of it.
     */
    /** Empty until the constructor runs, so a part lookup during super() can never NPE. */
    private MoonDeerPart[] parts = new MoonDeerPart[0];

    /**
     * Body language the client model plays. Skills are server-side logic, so the current one has to be
     * synced explicitly for the deer to visibly wind up, cast and recover.
     */
    private static final EntityDataAccessor<Byte> COMBAT_ANIMATION = SynchedEntityData.defineId(
            MoonDeerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SYNCED_PHASE = SynchedEntityData.defineId(
            MoonDeerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SYNCED_STATE_FLAGS = SynchedEntityData.defineId(
            MoonDeerEntity.class, EntityDataSerializers.BYTE);
    private final List<Vec3> rainTargets = new ArrayList<>();
    private final Set<UUID> dashHitTargets = new HashSet<>();
    /** Players that received a visible Moon Dust warning and may be pulled four ticks later. */
    private final Set<UUID> moonDustTargets = new HashSet<>();

    private Phase phase = Phase.NEW_MOON;
    private Skill activeSkill = Skill.NONE;
    private Skill lastSkill = Skill.NONE;
    private int skillTicks;

    private static final EntityDataAccessor<Long> ANIMATION_START =
            SynchedEntityData.defineId(MoonDeerEntity.class, EntityDataSerializers.LONG);
    public static final int RUN_TICKS = 60;
    public static final int LAND_TICKS = 18;
    private Arrival arrival;
    private int arrivalTick;

    private int nextSkillTicks = 45;
    private int phaseInvulnerabilityTicks;
    private int stunnedTicks;
    private int weaknessTicks;
    private int meleeCooldown;
    private boolean meteorUsed;
    /** 梦陨的伤害只结算一次：下砸途中提前落地与到点落地都可能命中同一帧之后。 */
    private boolean meteorImpacted;
    private Vec3 dashDirection = Vec3.ZERO;
    @Nullable
    private UUID lockedTarget;
    @Nullable
    private UUID lastSkillTarget;

    // A descending ribbon of moonlight. The final tangent points at the summoner.
    record Arrival(Vec3 altar, Vec3 outward) {
        Vec3 point(int tick) {
            double t = Math.clamp(tick / (double) RUN_TICKS, 0, 1);
            double u = t + 0.55 * t * t * (1 - t);
            double side = 0.18 * Math.sin(2 * Math.PI * u) * Math.sin(Math.PI * u);
            double height = (1 - u) * outward.length() * 0.26 + 1.6 * Math.sin(Math.PI * u);
            return altar.add(outward.scale(1 - u)).add(-outward.z * side, height, outward.x * side);
        }
    }

    public void beginArrival(Player player) {
        Vec3 away = position().subtract(player.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 0.01) away = Vec3.directionFromRotation(0, player.getYRot());
        for (int distance : new int[]{36, 24, 14}) {
            for (int degrees : new int[]{0, 35, -35, 75, -75, 180}) {
                Arrival route = new Arrival(position(), away.normalize().scale(distance).yRot(degrees * Mth.DEG_TO_RAD));
                if (!clearRoute(route)) continue;
                arrival = route;
                Vec3 start = route.point(0);
                float yaw = arrivalYaw(route.point(1).subtract(start));
                moveTo(start.x, start.y, start.z, yaw, 0);
                yBodyRot = yHeadRot = yaw;
                setCombatAnimation(NMACombatAnimation.ENTRANCE);
                return;
            }
        }
        // In a confined room only perform the landing flourish.
        arrival = new Arrival(position(), Vec3.ZERO);
        arrivalTick = RUN_TICKS;
        setCombatAnimation(NMACombatAnimation.ENTRANCE);
        entityData.set(ANIMATION_START, level().getGameTime() - RUN_TICKS);
    }

    private boolean clearRoute(Arrival route) {
        // Loaded border chunks can render but never advance an entity outside simulation distance.
        if (!(level() instanceof ServerLevel server)) return false;
        Vec3 previous = route.point(0);
        for (int i = 1; i <= RUN_TICKS; i++) {
            Vec3 point = route.point(i);
            if (!server.isPositionEntityTicking(BlockPos.containing(previous))
                    || !clearStep(previous, point)) return false;
            previous = point;
        }
        return true;
    }

    private boolean clearStep(Vec3 start, Vec3 end) {
        var box = getBoundingBox().move(start.subtract(position())).expandTowards(end.subtract(start));
        return box.maxY < level().getMaxBuildHeight() && level().getWorldBorder().isWithinBounds(box)
                && level().hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                                       BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && level().noCollision(this, box);
    }

    private static float arrivalYaw(Vec3 delta) {
        return (float) (Mth.atan2(-delta.x, delta.z) * Mth.RAD_TO_DEG);
    }

    private void tickArrival(ServerLevel server) {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
        if (++arrivalTick <= RUN_TICKS) {
            Vec3 next = arrival.point(arrivalTick);
            Vec3 delta = next.subtract(position());
            if (!clearStep(position(), next)) {
                // A block was placed across the route. Never teleport through it.
                endArrival();
                return;
            }
            setPos(next);
            setYRot(arrivalYaw(delta));
            yBodyRot = yHeadRot = getYRot();
            if (arrivalTick % 2 == 0) {
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.26F, 0.04F, 18, 0.0F),
                        getX(), getY() + 0.15, getZ(), 5, 0.55, 0.08, 0.55, 0.02);
            }
            if (arrivalTick % 5 == 0) playSound(SoundEvents.HORSE_GALLOP, 0.85F, 1.1F);
        }
        // The altar burns away on tick 40. Let the last downward stride settle on its base.
        if (arrivalTick > RUN_TICKS + 5 && arrivalTick <= RUN_TICKS + 10
                && arrival.outward.lengthSqr() > 0) {
            move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -0.2, 0));
        }
        if (arrivalTick == RUN_TICKS + 10) {
            VfxNetwork.lunarSigil(server, getX(), getY() + 0.05, getZ(), 4.5F, 12F, 18, VFX_PALE_BLUE, VFX_WHITE);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.72F);
        }
        if (arrivalTick >= RUN_TICKS + LAND_TICKS) endArrival();
    }

    private void endArrival() {
        arrival = null;
        arrivalTick = 0;
        setCombatAnimation(NMACombatAnimation.IDLE);
    }

    @Override
    public boolean isNoGravity() {
        return arrival != null || super.isNoGravity();
    }

    public float animationAge(float partialTick) {
        return Math.max(0, level().getGameTime() - entityData.get(ANIMATION_START) + partialTick);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANIMATION_START, 0L);
        builder.define(COMBAT_ANIMATION, (byte) NMACombatAnimation.IDLE.ordinal());
        builder.define(SYNCED_PHASE, (byte) Phase.NEW_MOON.ordinal());
        builder.define(SYNCED_STATE_FLAGS, (byte) 0);
    }

    // ------------------------------------------------------------------ 存盘

    /**
     * 存盘：阶段与「梦陨已用过」都必须落盘。
     * <p>
     * 少了这两项，重载存档后 Boss 会退回新月阶段（血量条只有 1000 点里的第一段）并重新拥有梦陨，
     * 玩家可以用「退出再进」白嫖一次终局大招。
     * </p>
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Phase", this.phase.name());
        tag.putBoolean("MeteorUsed", this.meteorUsed);
        if (arrival != null) {
            tag.putInt("ArrivalTick", arrivalTick);
            tag.putDouble("ArrivalX", arrival.outward.x);
            tag.putDouble("ArrivalZ", arrival.outward.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.phase = readPhase(tag);
        this.entityData.set(SYNCED_PHASE, (byte) this.phase.ordinal());
        this.meteorUsed = tag.getBoolean("MeteorUsed");
        // 重载后绝不继承"隐身"和"半个技能"：旧版在影袭途中存档会把 invisible 一起写进 NBT，
        // 读档后月鹿永久隐身、也永远走不到结算伤害那一帧。这里强制回到干净状态。
        this.clearTransientSkillState();
        if (tag.contains("ArrivalTick")) {
            arrivalTick = Mth.clamp(tag.getInt("ArrivalTick"), 0, RUN_TICKS + LAND_TICKS);
            Vec3 outward = new Vec3(tag.getDouble("ArrivalX"), 0, tag.getDouble("ArrivalZ"));
            Vec3 offset = new Arrival(Vec3.ZERO, outward).point(arrivalTick);
            arrival = new Arrival(position().subtract(offset), outward);
            setCombatAnimation(NMACombatAnimation.ENTRANCE);
            entityData.set(ANIMATION_START, level().getGameTime() - arrivalTick);
        }
    }

    /** 存档里的阶段名；缺失或无法识别时按当前血量重新推算，绝不因为旧存档而崩掉。 */
    private Phase readPhase(CompoundTag tag) {
        String saved = tag.getString("Phase");
        if (!saved.isEmpty()) {
            for (Phase candidate : Phase.values()) {
                if (candidate.name().equals(saved)) {
                    return candidate;
                }
            }
        }
        return Phase.forHealth(this.getHealth() / this.getMaxHealth());
    }

    /** The animation the client model should be playing right now. */
    public NMACombatAnimation getCombatAnimation() {
        return NMACombatAnimation.byId(this.entityData.get(COMBAT_ANIMATION));
    }

    /** 客户端同步月相序号（0=新月, 1=上弦, 2=满月, 3=月蚀）。 */
    public int getSyncedPhase() {
        return Mth.clamp(this.entityData.get(SYNCED_PHASE), 0, Phase.values().length - 1);
    }

    public boolean isStunned() {
        return (this.entityData.get(SYNCED_STATE_FLAGS) & STATE_FLAG_STUNNED) != 0;
    }

    public boolean isWeakened() {
        return (this.entityData.get(SYNCED_STATE_FLAGS) & STATE_FLAG_WEAKENED) != 0;
    }

    public boolean isPhaseInvulnerable() {
        return (this.entityData.get(SYNCED_STATE_FLAGS) & STATE_FLAG_PHASE_INVULN) != 0;
    }

    private void syncVisualState() {
        byte flags = 0;
        if (this.stunnedTicks > 0) {
            flags |= STATE_FLAG_STUNNED;
        }
        if (this.weaknessTicks > 0) {
            flags |= STATE_FLAG_WEAKENED;
        }
        if (this.phaseInvulnerabilityTicks > 0) {
            flags |= STATE_FLAG_PHASE_INVULN;
        }
        if (this.entityData.get(SYNCED_STATE_FLAGS) != flags) {
            this.entityData.set(SYNCED_STATE_FLAGS, flags);
        }
    }

    private void setCombatAnimation(NMACombatAnimation animation) {
        if (getCombatAnimation() == animation) return;
        entityData.set(ANIMATION_START, level().getGameTime());
        this.entityData.set(COMBAT_ANIMATION, (byte) animation.ordinal());
    }

    /** Maps a combat skill onto the body language that sells it. */
    private static NMACombatAnimation animationFor(Skill skill) {
        return switch (skill) {
            case DASH -> NMACombatAnimation.DASH;
            case RING -> NMACombatAnimation.RING;
            case BARRAGE -> NMACombatAnimation.BARRAGE;
            case BEAM -> NMACombatAnimation.BEAM;
            case MOON_RAIN -> NMACombatAnimation.MOON_RAIN;
            case METEOR -> NMACombatAnimation.METEOR;
            case SHADOW -> NMACombatAnimation.SHADOW;
            case MOON_DUST -> NMACombatAnimation.MOON_DUST;
            case NONE -> NMACombatAnimation.IDLE;
        };
    }

    public MoonDeerEntity(EntityType<? extends MoonDeerEntity> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 2000;
        this.setPersistenceRequired();
        for (Skill skill : Skill.values()) {
            this.cooldowns.put(skill, 0);
        }
        this.bossEvent.setDarkenScreen(false);
        this.bossEvent.setPlayBossMusic(false);
        this.bossEvent.setCreateWorldFog(false);
        com.suwako.northstarplanetaddon.common.BossBarRegistry.register(this.bossEvent);

        this.parts = new MoonDeerPart[]{
                new MoonDeerPart(this, "chest", 1.00F, 1.30F, 0.0D, 0.80D, 1.00D),
                new MoonDeerPart(this, "neck", 0.95F, 1.10F, 0.0D, 0.95D, 1.80D),
                new MoonDeerPart(this, "head", 1.00F, 1.20F, 0.0D, 1.40D, 2.25D),
                new MoonDeerPart(this, "antler_left", 1.15F, 1.00F, -0.70D, 1.06D, 2.93D),
                new MoonDeerPart(this, "antler_right", 1.15F, 1.00F, 0.70D, 1.06D, 2.93D),
                new MoonDeerPart(this, "haunch", 1.00F, 1.30F, 0.0D, -0.55D, 1.00D),
                new MoonDeerPart(this, "tail", 0.60F, 1.10F, 0.0D, -1.05D, 1.15D)
        };
        // Reserve the ids right after our own so a part can never collide with another entity.
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + 1 + i);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    /**
     * The pick box is inflated a little on every side. The neck and head swing well over half a block
     * during the idle sweep and the combat wind-ups, so a hit box traced exactly on the rest pose
     * would let the head slide out from under the crosshair.
     */
    @Override
    public float getPickRadius() {
        return 0.5F;
    }

    /** Keeps every hit proxy glued to the animated model, on both sides. */
    private void tickParts() {
        float yaw = this.yBodyRot * Mth.DEG_TO_RAD;
        double forwardX = -Mth.sin(yaw);
        double forwardZ = Mth.cos(yaw);
        double rightX = -Mth.cos(yaw);
        double rightZ = -Mth.sin(yaw);
        for (MoonDeerPart part : this.parts) {
            double forward = part.getForwardOffset();
            double lateral = part.getLateralOffset();
            part.setPos(this.getX() + forwardX * forward + rightX * lateral,
                    this.getY() + part.getHeightOffset(),
                    this.getZ() + forwardZ * forward + rightZ * lateral);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.SAFE_FALL_DISTANCE, 10.0D)
                .add(Attributes.STEP_HEIGHT, 1.1D)
                .add(Attributes.FOLLOW_RANGE, TARGET_RANGE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.7D));
        this.goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public @Nullable MoonDeerEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        return null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 处决类伤害（/kill → genericKill）穿透阶段无敌：否则过场无敌帧里 /kill @e 杀不掉它。
        if ((arrival != null || this.phaseInvulnerabilityTicks > 0) && !source.is(DamageTypes.GENERIC_KILL)) {
            return false;
        }
        if (this.stunnedTicks > 0) {
            amount *= 1.5F;
        }
        if (this.weaknessTicks > 0) {
            amount *= 2.0F;
        }

        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide()) {
            this.updatePhase();
        }
        return hurt;
    }

    /**
     * 和平模式：{@link Animal} 不是 {@code Enemy}，原版不会替你清掉它，于是这只 Boss 会在
     * 「和平」难度里照常挥拳打人。Boss 也不该被当成普通怪静默取消掉再掉一地战利品，所以
     * 一旦难度切到和平就让月鹿直接退场，同时收掉血条与正在进行的技能。
     */
    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide() || this.level().getDifficulty() != Difficulty.PEACEFUL) {
            return;
        }
        this.cancelActiveSkill();
        this.setTarget(null);
        // 战斗 BGM 已交由客户端 BossMusicController 实时追踪实体存活态并自动平滑淡出。
        this.bossEvent.setVisible(false);
        this.bossEvent.removeAllPlayers();
        this.discard();
    }

    /**
     * 梦陨的升空与下砸完全由服务端速度驱动，落地冲量属于招式本身而不是环境伤害：
     * 让这套动作自己造成摔落伤害只会让 Boss 在放大招时把自己摔掉一半血。
     */
    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        if (this.activeSkill == Skill.METEOR) {
            return false;
        }
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    public void tick() {
        super.tick();
        // Animal does not advance the vanilla swing clock. Leaving it at -1 keeps
        // selecting the completed one-shot cut for the rest of the fight.
        updateSwingTime();
        if (arrival == null) this.tickParts();
        if (this.level().isClientSide()) {
            motionState.tick(Math.hypot(getX() - xo, getZ() - zo), getCombatAnimation(),
                    isDeadOrDying() || isStunned(), swinging || isPhaseInvulnerable(),
                    yBodyRot - yHeadRot, -getXRot());
            return;
        }

        if (!this.isAlive()) {
            this.cancelActiveSkill();
            return;
        }

        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        this.updateBossBarName();
        if (this.level() instanceof ServerLevel serverLevel) {
            for (ServerPlayer player : List.copyOf(this.bossEvent.getPlayers())) {
                if (!player.isAlive() || player.isDeadOrDying() || player.isRemoved()
                        || player.level() != serverLevel) {
                    this.bossEvent.removePlayer(player);
                }
            }
            for (ServerPlayer player : serverLevel.getPlayers(
                    p -> p.isAlive() && !p.isDeadOrDying() && !p.isRemoved()
                            && p.distanceToSqr(this) < 64.0D * 64.0D)) {
                this.bossEvent.addPlayer(player);
            }
        }
        if (arrival != null) {
            tickArrival((ServerLevel) level());
            tickParts();
            return;
        }
        this.tickCooldowns();

        if (this.phaseInvulnerabilityTicks > 0) {
            this.phaseInvulnerabilityTicks--;
        }
        if (this.stunnedTicks > 0) {
            this.stunnedTicks--;
            this.syncVisualState();
            this.getNavigation().stop();
            this.emitStunParticles();
            return;
        }
        if (this.weaknessTicks > 0) {
            this.weaknessTicks--;
        }
        this.syncVisualState();

        Player target = this.findCombatTarget();
        this.setTarget(target);
        if (target == null) {
            this.cancelActiveSkill();
            return;
        }

        if (this.activeSkill != Skill.NONE) {
            this.tickSkill(target);
            return;
        }

        if (this.meleeCooldown > 0) {
            this.meleeCooldown--;
        }
        double distance = this.distanceTo(target);
        if (distance <= 3.5D && this.meleeCooldown == 0) {
            this.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            this.doHurtTarget(target);
            this.meleeCooldown = 20;
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.slashArc(serverLevel, this.getX(), this.getY() + 1.65D, this.getZ(),
                        this.yBodyRot, 3.6F, 125.0F, 8, VFX_MOON_BLUE, VFX_WHITE);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.24F, 0.03F, 12, 0.0F),
                        target.getX(), target.getY() + 1.1D, target.getZ(), 10, 0.45D, 0.45D, 0.45D, 0.08D);
            }
        } else {
            this.getNavigation().moveTo(target, 0.9D);
        }

        if (--this.nextSkillTicks <= 0) {
            this.startNextSkill(target, distance);
        }
    }

    private void tickCooldowns() {
        for (Skill skill : Skill.values()) {
            int cooldown = this.cooldowns.getOrDefault(skill, 0);
            if (cooldown > 0) {
                this.cooldowns.put(skill, cooldown - 1);
            }
        }
    }

    private void updatePhase() {
        Phase next = Phase.forHealth(this.getHealth() / this.getMaxHealth());
        if (next != this.phase) {
            this.phase = next;
            this.entityData.set(SYNCED_PHASE, (byte) this.phase.ordinal());
            this.phaseInvulnerabilityTicks = PHASE_INVULNERABILITY_TICKS;
            this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
            this.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1));
            this.cancelActiveSkill();
            this.getNavigation().stop();
            this.playSound(SoundEvents.ENDERMAN_STARE, 1.5F, 0.65F + this.phase.ordinal() * 0.12F);
            this.emitPhaseParticles();
        }
    }

    private void updateBossBarName() {
        this.bossEvent.setName(Component.translatable("entity.northstar_planet_addon.lunar_deer")
                .append(Component.literal(" - "))
                .append(Component.translatable(this.phase.translationKey)));
    }

    private Player findCombatTarget() {
        List<Player> players = this.findEligibleCombatPlayers(TARGET_RANGE);
        if (players.isEmpty()) {
            return null;
        }
        players.sort((left, right) -> Double.compare(this.distanceToSqr(left), this.distanceToSqr(right)));
        if (this.lastSkillTarget != null && players.size() > 1 && players.get(0).getUUID().equals(this.lastSkillTarget)) {
            return players.get(1);
        }
        return players.get(0);
    }

    /** Uniform player eligibility for every target, AoE and pull: exact spherical range, no observers. */
    private List<Player> findEligibleCombatPlayers(double range) {
        double rangeSqr = range * range;
        return this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(range),
                player -> isEligibleCombatPlayer(player) && this.distanceToSqr(player) <= rangeSqr);
    }

    private static boolean isEligibleCombatPlayer(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    private void startNextSkill(Player target, double distance) {
        Skill selected = this.chooseSkill(distance);
        if (selected == Skill.NONE) {
            this.nextSkillTicks = 20;
            return;
        }

        this.activeSkill = selected;
        this.lastSkill = selected;
        this.setCombatAnimation(animationFor(selected));
        this.skillTicks = 0;
        this.lockedTarget = target.getUUID();
        this.lastSkillTarget = target.getUUID();
        this.cooldowns.put(selected, selected.cooldown);
        this.getNavigation().stop();
        this.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 0.75F + this.random.nextFloat() * 0.15F);

        if (selected == Skill.DASH) {
            this.dashDirection = target.position().subtract(this.position()).normalize();
            this.dashHitTargets.clear();
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, this.getX(), this.getY() + 0.04D, this.getZ(),
                        2.8F, 0.0F, DASH_CHARGE_TICKS, VFX_PALE_BLUE, VFX_WHITE);
            }
        } else if (selected == Skill.BARRAGE) {
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, this.getX(), this.getY() + 0.04D, this.getZ(),
                        3.2F, 0.0F, BARRAGE_FIRE_TICK, VFX_PALE_BLUE, VFX_WHITE);
            }
        } else if (selected == Skill.RING) {
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, this.getX(), this.getY() + 0.04D, this.getZ(),
                        4.0F, 0.0F, RING_INNER_TICK, VFX_PALE_BLUE, VFX_WHITE);
            }
        } else if (selected == Skill.BEAM) {
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, this.getX(), this.getY() + 0.04D, this.getZ(),
                        3.4F, 9.0F, BEAM_WARNING_TICKS, VFX_MOON_BLUE, VFX_WHITE);
                Vec3 groundTarget = groundPointAt(target.getX(), target.getZ());
                VfxNetwork.lunarSigil(serverLevel, groundTarget.x, groundTarget.y + 0.04D, groundTarget.z,
                        2.0F, 10.0F, 22, VFX_PALE_BLUE, VFX_WHITE);
            }
        } else if (selected == Skill.MOON_RAIN) {
            this.prepareMoonRain(target);
        } else if (selected == Skill.MOON_DUST) {
            this.prepareMoonDustPull();
        } else if (selected == Skill.SHADOW) {
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                        3.2F, 6.0F, 16, VFX_STAR_WHITE, VFX_MOON_BLUE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.42F, 0.82F, 22, -0.01F),
                        this.getX(), this.getY() + 1.4D, this.getZ(), 20, 0.9D, 0.9D, 0.9D, 0.04D);
                Vec3 groundTarget = groundPointAt(target.getX(), target.getZ());
                VfxNetwork.lunarSigil(serverLevel, groundTarget.x, groundTarget.y + 0.04D, groundTarget.z,
                        1.8F, 3.5F, SHADOW_TELEPORT_TICK, VFX_PALE_BLUE, VFX_WHITE);
            }
        } else if (selected == Skill.METEOR) {
            this.meteorUsed = true;
            if (this.level() instanceof ServerLevel serverLevel) {
                Vec3 ground = groundPointAt(this.getX(), this.getZ());
                VfxNetwork.lunarSigil(serverLevel, ground.x, ground.y + 0.05D, ground.z,
                        20.0F, 26.0F, METEOR_IMPACT_TICK, VFX_MOON_BLUE, VFX_WHITE);
                VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                        5.2F, 18.0F, 28, VFX_WHITE, VFX_PALE_BLUE, 0.35F, 40.0F);
            }
        }
    }

    private Skill chooseSkill(double distance) {
        if (this.phase == Phase.ECLIPSE && this.getHealth() / this.getMaxHealth() < 0.10F && !this.meteorUsed) {
            return Skill.METEOR;
        }

        List<Skill> candidates = new ArrayList<>();
        for (Skill skill : Skill.values()) {
            if (skill == Skill.NONE || skill == this.activeSkill || skill == this.lastSkill
                    || this.cooldowns.getOrDefault(skill, 0) > 0 || !skill.availableIn(this.phase)) {
                continue;
            }
            if (skill == Skill.DASH && distance <= 6.0D) {
                continue;
            }
            candidates.add(skill);
        }
        if (candidates.isEmpty()) {
            return Skill.NONE;
        }

        List<Skill> preferred = new ArrayList<>();
        for (Skill skill : candidates) {
            if (distance < 4.0D && skill == Skill.RING) {
                preferred.add(skill);
            } else if (distance >= 4.0D && distance <= 10.0D && (skill == Skill.DASH || skill == Skill.SHADOW)) {
                preferred.add(skill);
            } else if (distance > 10.0D && (skill == Skill.BARRAGE || skill == Skill.BEAM
                    || skill == Skill.MOON_RAIN || skill == Skill.MOON_DUST)) {
                preferred.add(skill);
            }
        }
        List<Skill> pool = preferred.isEmpty() ? candidates : preferred;
        return pool.get(this.random.nextInt(pool.size()));
    }

    private void tickSkill(Player fallbackTarget) {
        this.skillTicks++;
        Player target = this.findLockedTarget(fallbackTarget);
        switch (this.activeSkill) {
            case DASH -> tickDash(target);
            case BARRAGE -> tickBarrage(target);
            case RING -> tickRing();
            case BEAM -> tickBeam(target);
            case MOON_RAIN -> tickMoonRain();
            case SHADOW -> tickShadow(target);
            case MOON_DUST -> tickMoonDustPull();
            case METEOR -> tickMeteor();
            default -> finishSkill();
        }
    }

    private Player findLockedTarget(Player fallback) {
        if (this.lockedTarget != null && this.level() instanceof ServerLevel serverLevel) {
            Entity entity = serverLevel.getEntity(this.lockedTarget);
            if (entity instanceof Player player && isEligibleCombatPlayer(player)) {
                return player;
            }
        }
        return fallback;
    }

    private void tickDash(Player target) {
        if (this.skillTicks <= DASH_CHARGE_TICKS) {
            this.getLookControl().setLookAt(target, 50.0F, 30.0F);
            this.emitChargeParticles();
            return;
        }
        if (this.skillTicks <= DASH_TOTAL_TICKS) {
            if (this.skillTicks == DASH_CHARGE_TICKS + 1 && this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.slashArc(serverLevel, this.getX(), this.getY() + 1.5D, this.getZ(),
                        this.yBodyRot, 4.2F, 130.0F, 10, VFX_MOON_BLUE, VFX_WHITE);
            }
            this.move(MoverType.SELF, this.dashDirection.scale(1.0D));
            if (this.skillTicks % 2 == 0 && this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.24F, 0.03F, 14, 0.0F),
                        this.getX(), this.getY() + 1.3D, this.getZ(), 5, 0.6D, 0.55D, 0.6D, 0.03D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.34F, 0.68F, 16, -0.005F),
                        this.getX(), this.getY() + 0.9D, this.getZ(), 3, 0.45D, 0.4D, 0.45D, 0.02D);
                if (this.skillTicks % 4 == 0) {
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.26F, 0.06F, 18, -0.006F),
                            this.getX(), this.getY() + 1.6D, this.getZ(), 2, 0.5D, 0.4D, 0.5D, 0.03D);
                }
            }
            this.hitDashedPlayers();
            if (this.horizontalCollision) {
                if (this.level() instanceof ServerLevel serverLevel) {
                    VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.1D, this.getZ(),
                            0.6F, 5.5F, 0.7F, 16, VFX_PALE_BLUE, VFX_WHITE, 0.45F, 24.0F);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.star(VFX_WHITE, VFX_MOON_BLUE, 0.28F, 0.03F, 18, 0.01F),
                            this.getX(), this.getEyeY(), this.getZ(), 18, 0.8D, 0.6D, 0.8D, 0.14D);
                }
                this.finishSkill();
                this.stunnedTicks = STUN_TICKS;
                this.playSound(SoundEvents.ANVIL_LAND, 1.0F, 0.85F);
                return;
            }
            return;
        }
        finishSkill();
    }

    private void hitDashedPlayers() {
        for (Player player : this.findEligibleCombatPlayers(4.0D)) {
            if (this.dashHitTargets.add(player.getUUID())) {
                player.hurt(this.damageSources().mobAttack(this), 10.0F);
                Vec3 push = player.position().subtract(this.position()).normalize();
                player.push(push.x * 1.8D, 0.45D, push.z * 1.8D);
                player.hurtMarked = true;
                if (this.level() instanceof ServerLevel serverLevel) {
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.30F, 0.04F, 16, 0.0F),
                            player.getX(), player.getY() + 1.0D, player.getZ(), 14, 0.5D, 0.5D, 0.5D, 0.14D);
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.28F, 0.06F, 18, -0.005F),
                            player.getX(), player.getY() + 1.2D, player.getZ(), 4, 0.4D, 0.4D, 0.4D, 0.08D);
                }
            }
        }
    }

    private void tickBarrage(Player target) {
        if (this.skillTicks == BARRAGE_FIRE_TICK) {
            if (this.phase == Phase.FULL_MOON || this.phase == Phase.ECLIPSE) {
                for (int index = 0; index < 12; index++) {
                    double angle = Math.PI * 2.0D * index / 12.0D;
                    fireMoonlightBolt(Math.cos(angle), 0.0D, Math.sin(angle));
                }
            } else {
                Vec3 direction = target.getEyePosition().subtract(this.getEyePosition()).normalize();
                for (int index = -2; index <= 2; index++) {
                    double angle = Math.toRadians(index * 12.0D);
                    fireMoonlightBolt(direction.x * Math.cos(angle) - direction.z * Math.sin(angle),
                            direction.y, direction.x * Math.sin(angle) + direction.z * Math.cos(angle));
                }
            }
            this.playSound(SoundEvents.WITHER_SHOOT, 1.0F, 1.25F);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.8D, this.getZ(),
                        4.6F, 0.0F, 16, VFX_WHITE, VFX_PALE_BLUE, 0.22F, 24.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.26F, 0.03F, 16, 0.0F),
                        this.getX(), this.getEyeY(), this.getZ(), 16, 0.7D, 0.5D, 0.7D, 0.12D);
            }
        }
        if (this.skillTicks >= BARRAGE_TOTAL_TICKS) {
            finishSkill();
        }
    }

    private void fireMoonlightBolt(double x, double y, double z) {
        MoonlightBoltEntity bolt = new MoonlightBoltEntity(this.level(), this, this.getX(), this.getEyeY() - 0.15D, this.getZ(), 4.0F);
        bolt.shoot(x, y, z, 1.1F, 0.0F);
        this.level().addFreshEntity(bolt);
    }

    private void tickRing() {
        if (this.skillTicks == RING_INNER_TICK) {
            damageRing(4.0D);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.08D, this.getZ(),
                        0.8F, 4.6F, 0.75F, 14, VFX_MOON_BLUE, VFX_WHITE, 0.30F, 22.0F);
                VfxNetwork.lunarSigil(serverLevel, this.getX(), this.getY() + 0.04D, this.getZ(),
                        8.0F, 0.0F, RING_OUTER_TICK - RING_INNER_TICK, VFX_PALE_BLUE, VFX_WHITE);
            }
        }
        if (this.skillTicks == RING_OUTER_TICK) {
            damageRing(8.0D);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.08D, this.getZ(),
                        4.0F, 8.8F, 1.05F, 18, VFX_PALE_BLUE, VFX_WHITE, 0.45F, 28.0F);
                VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.15D, this.getZ(),
                        8.5F, 0.0F, 20, VFX_WHITE, VFX_MOON_BLUE, 0.0F, 0.0F);
            }
        }
        emitRingParticles(this.skillTicks < RING_OUTER_TICK ? 4.0D : 8.0D);
        if (this.skillTicks >= RING_TOTAL_TICKS) {
            finishSkill();
        }
    }

    private void damageRing(double radius) {
        for (Player player : this.findEligibleCombatPlayers(radius + 1.5D)) {
            double distance = Math.sqrt(this.distanceToSqr(player));
            if (Math.abs(distance - radius) <= 1.4D) {
                player.hurt(this.damageSources().magic(), 6.0F);
                Vec3 push = player.position().subtract(this.position()).normalize();
                player.push(push.x * 1.1D, 0.32D, push.z * 1.1D);
                player.hurtMarked = true;
            }
        }
        this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1F, 0.9F);
    }

    private void tickBeam(Player target) {
        if (this.skillTicks <= BEAM_WARNING_TICKS) {
            if (this.skillTicks == 21 && this.level() instanceof ServerLevel serverLevel) {
                Vec3 groundTarget = groundPointAt(target.getX(), target.getZ());
                VfxNetwork.lunarSigil(serverLevel, groundTarget.x, groundTarget.y + 0.04D, groundTarget.z,
                        2.0F, 10.0F, 20, VFX_PALE_BLUE, VFX_WHITE);
            }
            emitBeamWarning(target);
            return;
        }
        int beamTick = this.skillTicks - 40;
        double sweep = Math.toRadians(-35.0D + 70.0D * beamTick / 60.0D);
        Vec3 base = target.getEyePosition().subtract(this.getEyePosition()).normalize();
        Vec3 direction = new Vec3(base.x * Math.cos(sweep) - base.z * Math.sin(sweep), base.y,
                base.x * Math.sin(sweep) + base.z * Math.cos(sweep)).normalize();
        Vec3 start = this.getEyePosition();
        Vec3 desiredEnd = start.add(direction.scale(28.0D));
        BlockHitResult hit = this.level().clip(new ClipContext(start, desiredEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? desiredEnd : hit.getLocation();
        if (beamTick % 2 == 1 && this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.moonbeamRay(serverLevel, start.x, start.y, start.z, end.x, end.y, end.z,
                    3, VFX_WHITE, VFX_MOON_BLUE, beamTick == 1 ? 0.30F : 0.0F);
        }
        emitBeamParticles(start, end);
        if (beamTick % 10 == 0) {
            damageAlongBeam(start, end);
        }
        if (beamTick >= BEAM_SWEEP_TICKS) {
            finishSkill();
        }
    }

    private void damageAlongBeam(Vec3 start, Vec3 end) {
        for (Player player : this.findEligibleCombatPlayers(30.0D)) {
            if (distanceToSegmentSqr(player.getEyePosition(), start, end) <= 1.0D) {
                player.hurt(this.damageSources().magic(), 3.0F);
            }
        }
    }

    private void tickMoonRain() {
        if (this.skillTicks <= MOON_RAIN_WARNING_TICKS) {
            for (Vec3 target : this.rainTargets) {
                emitGroundWarning(target, 1.3D);
            }
            return;
        }
        if (this.skillTicks == MOON_RAIN_STRIKE_TICK) {
            for (Vec3 point : this.rainTargets) {
                moonRainStrike(point);
            }
        }
        if (this.skillTicks >= MOON_RAIN_TOTAL_TICKS) {
            finishSkill();
        }
    }

    private void prepareMoonRain(Player target) {
        this.rainTargets.clear();
        for (int index = 0; index < 7; index++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double radius = 1.5D + this.random.nextDouble() * 6.0D;
            Vec3 point = target.position().add(Math.cos(angle) * radius, 0.0D, Math.sin(angle) * radius);
            Vec3 ground = new Vec3(point.x, this.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(point.x), (int) Math.floor(point.z)), point.z);
            this.rainTargets.add(ground);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, ground.x, ground.y + 0.04D, ground.z,
                        1.65F, 12.0F, MOON_RAIN_WARNING_TICKS, VFX_PALE_BLUE, VFX_WHITE);
            }
        }
    }

    private void moonRainStrike(Vec3 point) {
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.celestialBurst(serverLevel, point.x, point.y + 0.06D, point.z,
                    2.4F, 16.0F, 18, VFX_WHITE, VFX_MOON_BLUE, 0.25F, 24.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.26F, 0.03F, 18, -0.005F),
                    point.x, point.y + 4.5D, point.z, 18, 0.35D, 2.8D, 0.35D, 0.05D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.28F, 0.06F, 22, -0.006F),
                    point.x, point.y + 1.2D, point.z, 4, 0.7D, 0.8D, 0.7D, 0.04D);
        }
        for (Player player : this.level().getEntitiesOfClass(Player.class,
                new net.minecraft.world.phys.AABB(point.x - 1.5D, point.y - 1.0D, point.z - 1.5D, point.x + 1.5D, point.y + 6.0D, point.z + 1.5D),
                MoonDeerEntity::isEligibleCombatPlayer)) {
            player.hurt(this.damageSources().magic(), 7.0F);
        }
        this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.4F);
    }

    /** Marks every eligible player in a true 64-block radius, then resolves the pull after 0.2 seconds. */
    private void prepareMoonDustPull() {
        this.moonDustTargets.clear();
        for (Player player : this.findEligibleCombatPlayers(MOON_DUST_RANGE)) {
            this.moonDustTargets.add(player.getUUID());
            emitMoonDustWarning(player);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, player.getX(), player.getBoundingBox().minY + 0.04D, player.getZ(),
                        1.45F, 4.5F, 10, VFX_PALE_BLUE, VFX_WHITE);
            }
        }
        this.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.2F, 0.55F);
    }

    private void tickMoonDustPull() {
        this.getNavigation().stop();
        if (this.skillTicks < MOON_DUST_WARNING_TICKS) {
            // Repaint the warning on the player as they move, while retaining the initial UUID snapshot.
            for (UUID id : this.moonDustTargets) {
                if (this.level() instanceof ServerLevel serverLevel && serverLevel.getEntity(id) instanceof Player player
                        && isEligibleCombatPlayer(player)) {
                    emitMoonDustWarning(player);
                }
            }
            return;
        }
        if (this.skillTicks == MOON_DUST_WARNING_TICKS) {
            resolveMoonDustPull();
        }
        if (this.skillTicks >= MOON_DUST_TOTAL_TICKS) {
            finishSkill();
        }
    }

    private void resolveMoonDustPull() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        for (UUID id : this.moonDustTargets) {
            if (!(serverLevel.getEntity(id) instanceof Player player)
                    || !isEligibleCombatPlayer(player)
                    || this.distanceToSqr(player) > MOON_DUST_RANGE * MOON_DUST_RANGE) {
                continue;
            }

            player.hurt(this.damageSources().magic(), MOON_DUST_DAMAGE);
            Vec3 horizontalPull = new Vec3(this.getX() - player.getX(), 0.0D, this.getZ() - player.getZ());
            if (horizontalPull.lengthSqr() > 1.0E-6D) {
                Vec3 pull = horizontalPull.normalize().scale(MOON_DUST_PULL_HORIZONTAL);
                player.push(pull.x, MOON_DUST_PULL_VERTICAL, pull.z);
                // push() 只改服务端自己的速度；不置 hurtMarked 客户端根本收不到这份位移，
                // 玩家看到的是"伤害跳了但人没被拉过去"。
                player.hurtMarked = true;
            }
            VfxNetwork.celestialBurst(serverLevel, player.getX(), player.getBoundingBox().minY + 0.1D, player.getZ(),
                    2.4F, 0.0F, 12, VFX_STAR_WHITE, VFX_MOON_BLUE, 0.18F, 16.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.26F, 0.04F, 16, -0.005F),
                    player.getX(), player.getBoundingBox().minY + 0.6D, player.getZ(), 14, 0.45D, 0.35D, 0.45D, 0.06D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.24F, 0.06F, 20, -0.006F),
                    player.getX(), player.getBoundingBox().minY + 0.9D, player.getZ(), 4, 0.4D, 0.3D, 0.4D, 0.04D);
        }
        this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 0.65F);
    }

    private void emitMoonDustWarning(Player player) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        double x = player.getX();
        double y = player.getBoundingBox().minY + 0.08D;
        double z = player.getZ();
        for (int index = 0; index < 8; index++) {
            double angle = Math.PI * 2.0D * index / 8.0D;
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.18F, 0.03F, 10, -0.006F),
                    x + Math.cos(angle) * 0.95D, y, z + Math.sin(angle) * 0.95D,
                    1, 0.0D, 0.04D, 0.0D, 0.01D);
        }
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.26F, 0.50F, 12, -0.008F),
                x, y + 0.12D, z, 4, 0.32D, 0.05D, 0.32D, 0.015D);
    }

    /**
     * 影袭：先消失潜行，再从目标<b>背后</b>现身，留出 11 tick 的预警（地面圈 + 面向目标），
     * 最后才结算伤害与失明。
     * <p>
     * 旧实现直接拿 {@code target.getLookAngle()} 去乘 2.4 格，有三个问题：</p>
     * <ol>
     *   <li>视线带俯仰角，玩家抬头看天时水平分量接近 0，瞬移点几乎重合或直接落进脚下方块；</li>
     *   <li>落点 Y 直接用目标的 Y，站在半砖/阶梯上就会把自己埋进地形；</li>
     *   <li>瞬移当帧就结算伤害，玩家没有任何反应窗口。</li>
     * </ol>
     */
    private void tickShadow(Player target) {
        if (this.skillTicks < SHADOW_TELEPORT_TICK) {
            this.setInvisible(true);
            emitGroundWarning(groundPointAt(target.getX(), target.getZ()), 1.2D);
            return;
        }
        if (this.skillTicks == SHADOW_TELEPORT_TICK) {
            this.setInvisible(false);
            Vec3 behind = shadowLanding(target);
            this.teleportTo(behind.x, behind.y, behind.z);
            this.getLookControl().setLookAt(target, 80.0F, 30.0F);
            this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 0.8F);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.lunarSigil(serverLevel, behind.x, behind.y + 0.04D, behind.z,
                        (float) SHADOW_HIT_RADIUS, 6.0F, SHADOW_HIT_TICK - SHADOW_TELEPORT_TICK + 2,
                        VFX_MOON_BLUE, VFX_WHITE);
                VfxNetwork.celestialBurst(serverLevel, behind.x, behind.y + 0.15D, behind.z,
                        3.2F, 6.0F, 14, VFX_WHITE, VFX_PALE_BLUE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.28F, 0.06F, 18, -0.005F),
                        behind.x, behind.y + 1.4D, behind.z, 6, 0.7D, 0.7D, 0.7D, 0.05D);
            }
            return;
        }
        if (this.skillTicks < SHADOW_HIT_TICK) {
            // 预警窗口：脚下画圈 + 一直盯着目标，给玩家侧移或举盾的时间。
            emitGroundWarning(groundPointAt(this.getX(), this.getZ()), 2.0D);
            this.getLookControl().setLookAt(target, 80.0F, 30.0F);
            return;
        }
        if (this.skillTicks == SHADOW_HIT_TICK) {
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.slashArc(serverLevel, this.getX(), this.getY() + 1.55D, this.getZ(),
                        this.yBodyRot, 4.6F, 165.0F, 10, VFX_MOON_BLUE, VFX_WHITE);
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.08D, this.getZ(),
                        0.8F, (float) SHADOW_HIT_RADIUS + 0.3F, 0.7F, 12,
                        VFX_PALE_BLUE, VFX_WHITE, 0.38F, 20.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_MOON_BLUE, 0.30F, 0.04F, 16, 0.0F),
                        this.getX(), this.getY() + 1.3D, this.getZ(), 20, 1.4D, 0.6D, 1.4D, 0.14D);
            }
            // WP-9（9.2.2）：影袭落点伤害必须校验「目标还在落点附近」。
            // 旧实现无条件结算，玩家按预警圈侧移出去了照样吃 10 点伤害 + 失明，等于躲不掉。
            if (this.distanceToSqr(target) <= SHADOW_HIT_RADIUS * SHADOW_HIT_RADIUS) {
                target.hurt(this.damageSources().mobAttack(this), 10.0F);
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
                this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 0.7F);
            }
        }
        if (this.skillTicks >= SHADOW_TOTAL_TICKS) {
            finishSkill();
        }
    }

    /**
     * 影袭落点：把目标视线投影到水平面（{@code y = 0}）后归一化，反向取
     * {@link #SHADOW_BEHIND_DISTANCE} 格，再用安全落点扫描把 Y 拉回地面。
     */
    private Vec3 shadowLanding(Player target) {
        Vec3 horizontal = new Vec3(target.getLookAngle().x, 0.0D, target.getLookAngle().z);
        if (horizontal.lengthSqr() < 1.0E-4D) {
            // 目标正好垂直上下看：退化成"目标朝向的水平方向"，绝不归一化一个零向量。
            float yaw = target.getYRot() * Mth.DEG_TO_RAD;
            horizontal = new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
        }
        horizontal = horizontal.normalize();
        double x = target.getX() - horizontal.x * SHADOW_BEHIND_DISTANCE;
        double z = target.getZ() - horizontal.z * SHADOW_BEHIND_DISTANCE;
        BlockPos landing = findSafeLanding(Mth.floor(x), Mth.floor(z), Mth.floor(target.getY()));
        return new Vec3(landing.getX() + 0.5D, landing.getY(), landing.getZ() + 0.5D);
    }

    /**
     * 在 (x, z) 这一列里，从 {@code aroundY + 6} 向下找一个「脚下是实心面、脚与头都为空」的格子。
     * 找不到（悬空、水里、全是实心）就退回高度图给出的地表，保证瞬移永远不会把人卡进方块。
     */
    private BlockPos findSafeLanding(int x, int z, int aroundY) {
        Level level = this.level();
        int top = Math.min(level.getMaxBuildHeight() - 2, aroundY + 6);
        int bottom = Math.max(level.getMinBuildHeight() + 1, aroundY - 6);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bottom; y--) {
            cursor.set(x, y, z);
            BlockPos below = cursor.below();
            boolean floor = level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
            boolean feetFree = level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty();
            boolean headFree = level.getBlockState(cursor.above()).getCollisionShape(level, cursor.above()).isEmpty();
            if (floor && feetFree && headFree) {
                return cursor.immutable();
            }
        }
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /**
     * 梦陨：升空 → 下砸 → 落地结算。
     * <p>
     * 预警圈以前画在 {@code this.position()}，也就是跟着滞空的 Boss 一起升到半空，玩家在地上
     * 根本看不出落点；现在统一投影到脚下地面（{@link #groundPointAt(double, double)}）。升到顶点后
     * 增加了一段真正向下的推进，落地（或到点）才结算，而不是在最高点凭空炸开；摔落伤害同时由
     * {@link #causeFallDamage} 免除。
     * </p>
     */
    private void tickMeteor() {
        if (this.skillTicks <= METEOR_RISE_TICKS) {
            this.setDeltaMovement(0.0D, 0.18D, 0.0D);
            emitGroundWarning(groundPointAt(this.getX(), this.getZ()), 20.0D);
            if (this.level() instanceof ServerLevel serverLevel && this.skillTicks % 2 == 0) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.28F, 0.04F, 18, -0.008F),
                        this.getX(), this.getY() + 1.0D, this.getZ(), 6, 1.1D, 0.8D, 1.1D, 0.05D);
                if (this.skillTicks % 6 == 0) {
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.34F, 0.08F, 24, -0.008F),
                            this.getX(), this.getY() + 1.4D, this.getZ(), 3, 1.2D, 0.8D, 1.2D, 0.04D);
                }
            }
            return;
        }
        boolean landed = this.onGround();
        if (this.skillTicks < METEOR_IMPACT_TICK && !landed) {
            // 下砸段：主动向下加速，落地由服务端自己的碰撞判定负责。
            this.setDeltaMovement(0.0D, -0.9D, 0.0D);
            emitGroundWarning(groundPointAt(this.getX(), this.getZ()), 20.0D);
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_DREAM_AZURE, 0.34F, 0.05F, 14, 0.0F),
                        this.getX(), this.getY() + 1.2D, this.getZ(), 8, 0.8D, 0.7D, 0.8D, 0.08D);
            }
            return;
        }
        if (!this.meteorImpacted) {
            this.meteorImpacted = true;
            if (this.level() instanceof ServerLevel serverLevel) {
                VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.15D, this.getZ(),
                        14.5F, 36.0F, 34, VFX_WHITE, VFX_MOON_BLUE, 1.25F, 52.0F);
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.12D, this.getZ(),
                        1.5F, 20.5F, 2.2F, 26, VFX_MOON_BLUE, VFX_WHITE, 0.0F, 0.0F);
                VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.08D, this.getZ(),
                        2.5F, 24.0F, 1.3F, 32, VFX_PALE_BLUE, VFX_STAR_WHITE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.42F, 0.05F, 32, -0.008F),
                        this.getX(), this.getY() + 1.5D, this.getZ(), 64, 4.2D, 2.2D, 4.2D, 0.35D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.44F, 0.10F, 36, -0.010F),
                        this.getX(), this.getY() + 2.0D, this.getZ(), 22, 3.6D, 2.4D, 3.6D, 0.22D);
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.65F, 1.25F, 34, -0.012F),
                        this.getX(), this.getY() + 0.8D, this.getZ(), 32, 4.8D, 1.0D, 4.8D, 0.14D);
            }
            for (Player player : this.findEligibleCombatPlayers(20.0D)) {
                player.hurt(this.damageSources().magic(), 18.0F);
                Vec3 push = player.position().subtract(this.position()).normalize();
                player.push(push.x * 1.8D, 1.0D, push.z * 1.8D);
                player.hurtMarked = true;
            }
            this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.7F);
            this.weaknessTicks = WEAKNESS_TICKS;
            this.setDeltaMovement(Vec3.ZERO);
        }
        if (this.skillTicks >= METEOR_TOTAL_TICKS) {
            finishSkill();
        }
    }

    /** 把水平位置投影到脚下的地面：预警圈要画在地上，而不是跟着滞空的 Boss 一起悬空。 */
    private Vec3 groundPointAt(double x, double z) {
        int height = this.level().getHeight(
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        return new Vec3(x, height, z);
    }

    /** Normal skill conclusion: clears transient state and schedules the next 2-4 second decision. */
    private void finishSkill() {
        this.clearTransientSkillState();
        this.nextSkillTicks = 40 + this.random.nextInt(41);
    }

    /** Cancellation path used for lost targets, death and interrupted casts; it never schedules a new cast. */
    private void cancelActiveSkill() {
        this.clearTransientSkillState();
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
    }

    private void clearTransientSkillState() {
        this.setInvisible(false);
        this.activeSkill = Skill.NONE;
        this.setCombatAnimation(NMACombatAnimation.IDLE);
        this.skillTicks = 0;
        this.lockedTarget = null;
        this.meteorImpacted = false;
        this.rainTargets.clear();
        this.moonDustTargets.clear();
        this.dashHitTargets.clear();
    }

    private void emitChargeParticles() {
        if (this.level() instanceof ServerLevel serverLevel && this.skillTicks % 2 == 0) {
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.22F, 0.03F, 14, -0.005F),
                    this.getX(), this.getEyeY(), this.getZ(), 5, 0.75D, 0.65D, 0.75D, 0.04D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.28F, 0.55F, 16, -0.008F),
                    this.getX(), this.getY() + 1.0D, this.getZ(), 3, 0.65D, 0.45D, 0.65D, 0.02D);
        }
    }

    private void emitStunParticles() {
        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 5 == 0) {
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.22F, 0.04F, 14, 0.0F),
                    this.getX(), this.getEyeY() + 0.6D, this.getZ(), 4, 0.5D, 0.25D, 0.5D, 0.02D);
        }
    }

    private void emitPhaseParticles() {
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.15D, this.getZ(),
                    9.5F, 22.0F, 28, VFX_WHITE, VFX_MOON_BLUE, 0.55F, 36.0F);
            VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.10D, this.getZ(),
                    1.0F, 12.5F, 0.9F, 22, VFX_PALE_BLUE, VFX_WHITE, 0.0F, 0.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.34F, 0.04F, 28, -0.008F),
                    this.getX(), this.getEyeY(), this.getZ(), 36, 1.6D, 1.6D, 1.6D, 0.16D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_MOON_BLUE, 0.36F, 0.08F, 32, -0.010F),
                    this.getX(), this.getEyeY(), this.getZ(), 14, 1.5D, 1.4D, 1.5D, 0.10D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.48F, 0.95F, 28, -0.010F),
                    this.getX(), this.getY() + 1.0D, this.getZ(), 20, 1.8D, 1.0D, 1.8D, 0.08D);
        }
    }

    private void emitRingParticles(double radius) {
        if (this.level() instanceof ServerLevel serverLevel && this.tickCount % 3 == 0) {
            int count = radius > 6.0D ? 16 : 12;
            for (int index = 0; index < count; index++) {
                double angle = Math.PI * 2.0D * index / count + this.tickCount * 0.08D;
                TechParticleOptions opt = (index % 3 == 0)
                        ? TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.22F, 0.05F, 14, -0.006F)
                        : TechParticleOptions.star(VFX_WHITE, VFX_MOON_BLUE, 0.20F, 0.03F, 12, -0.005F);
                VfxNetwork.forceParticles(serverLevel, opt,
                        this.getX() + Math.cos(angle) * radius,
                        this.getY() + 0.18D,
                        this.getZ() + Math.sin(angle) * radius,
                        1, 0.0D, 0.03D, 0.0D, 0.005D);
            }
        }
    }

    private void emitBeamWarning(Player target) {
        emitGroundWarning(target.position(), 1.5D);
        if (this.level() instanceof ServerLevel serverLevel && this.skillTicks % 4 == 0) {
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.24F, 0.04F, 14, -0.004F),
                    this.getX(), this.getEyeY(), this.getZ(), 6, 0.6D, 0.6D, 0.6D, 0.03D);
        }
    }

    private void emitBeamParticles(Vec3 start, Vec3 end) {
        if (!(this.level() instanceof ServerLevel serverLevel) || this.skillTicks % 2 != 0) {
            return;
        }
        // 主光束由 3D MOONBEAM_RAY 承担，粒子仅点缀星尘与弯月余晖，兼顾梦幻观感与网络带宽
        int points = Math.max(4, (int) Math.ceil(start.distanceTo(end) / 2.2D));
        for (int index = 1; index <= points; index++) {
            Vec3 point = start.lerp(end, index / (double) points);
            TechParticleOptions opt = (index % 4 == 0)
                    ? TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.22F, 0.05F, 14, -0.005F)
                    : TechParticleOptions.star(VFX_WHITE, VFX_MOON_BLUE, 0.20F, 0.03F, 12, -0.004F);
            VfxNetwork.forceParticles(serverLevel, opt, point.x, point.y, point.z,
                    1, 0.14D, 0.14D, 0.14D, 0.015D);
        }
        VfxNetwork.forceParticles(serverLevel,
                TechParticleOptions.glow(VFX_WHITE, VFX_MOON_BLUE, 0.34F, 0.05F, 10, 0.0F),
                end.x, end.y, end.z, 3, 0.25D, 0.25D, 0.25D, 0.05D);
    }

    private void emitGroundWarning(Vec3 point, double radius) {
        if (!(this.level() instanceof ServerLevel serverLevel) || this.tickCount % 5 != 0) {
            return;
        }
        int count = radius > 10.0D ? 16 : 8;
        for (int index = 0; index < count; index++) {
            double angle = Math.PI * 2.0D * index / count + this.tickCount * 0.06D;
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_PALE_BLUE, 0.18F, 0.02F, 14, -0.006F),
                    point.x + Math.cos(angle) * radius, point.y + 0.10D, point.z + Math.sin(angle) * radius,
                    1, 0.0D, 0.03D, 0.0D, 0.005D);
        }
    }

    private static double distanceToSegmentSqr(Vec3 point, Vec3 start, Vec3 end) {
        Vec3 segment = end.subtract(start);
        double lengthSqr = segment.lengthSqr();
        if (lengthSqr < 1.0E-6D) {
            return point.distanceToSqr(start);
        }
        double progress = Math.max(0.0D, Math.min(1.0D, point.subtract(start).dot(segment) / lengthSqr));
        return point.distanceToSqr(start.add(segment.scale(progress)));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (this.isAlive() && player.isAlive() && !player.isDeadOrDying()) {
            this.bossEvent.addPlayer(player);
        }
        // 战斗 BGM 交由客户端 BossMusicController 统一以流式循环方式播放，并压制原版音乐。
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void onRemovedFromLevel() {
        this.bossEvent.setVisible(false);
        this.bossEvent.removeAllPlayers();
        com.suwako.northstarplanetaddon.common.BossBarRegistry.unregister(this.bossEvent);
        super.onRemovedFromLevel();
    }

    @Override
    public void die(DamageSource source) {
        this.cancelActiveSkill();
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.celestialBurst(serverLevel, this.getX(), this.getY() + 0.2D, this.getZ(),
                    8.5F, 24.0F, 36, VFX_WHITE, VFX_PALE_BLUE, 0.55F, 32.0F);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.crescent(VFX_STAR_WHITE, VFX_PALE_BLUE, 0.36F, 0.08F, 40, -0.012F),
                    this.getX(), this.getEyeY(), this.getZ(), 18, 1.8D, 1.4D, 1.8D, 0.08D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.star(VFX_WHITE, VFX_MOON_BLUE, 0.34F, 0.04F, 36, -0.010F),
                    this.getX(), this.getEyeY(), this.getZ(), 42, 2.0D, 1.6D, 2.0D, 0.14D);
            VfxNetwork.forceParticles(serverLevel,
                    TechParticleOptions.glowTranslucent(VFX_MIST_BLUE, VFX_MOON_BLUE, 0.55F, 1.15F, 38, -0.014F),
                    this.getX(), this.getY() + 1.0D, this.getZ(), 24, 2.2D, 1.2D, 2.2D, 0.06D);
        }
        super.die(source);
        this.bossEvent.setVisible(false);
        this.bossEvent.removeAllPlayers();
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return switch (this.random.nextInt(3)) {
            case 0 -> NMASounds.LUNAR_DEER_HIT_1.get();
            case 1 -> NMASounds.LUNAR_DEER_HIT_2.get();
            default -> NMASounds.LUNAR_DEER_HIT_3.get();
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return NMASounds.LUNAR_DEER_DIE.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.HORSE_STEP, 0.25F, 0.8F);
    }

    private enum Phase {
        NEW_MOON("boss.northstar_planet_addon.moon_deer.new_moon"),
        FIRST_QUARTER("boss.northstar_planet_addon.moon_deer.first_quarter"),
        FULL_MOON("boss.northstar_planet_addon.moon_deer.full_moon"),
        ECLIPSE("boss.northstar_planet_addon.moon_deer.eclipse");

        private final String translationKey;

        Phase(String translationKey) {
            this.translationKey = translationKey;
        }

        private static Phase forHealth(float percent) {
            if (percent > 0.75F) return NEW_MOON;
            if (percent > 0.50F) return FIRST_QUARTER;
            if (percent > 0.25F) return FULL_MOON;
            return ECLIPSE;
        }
    }

    private enum Skill {
        NONE(0), DASH(160), BARRAGE(100), RING(120), BEAM(200), MOON_RAIN(240), SHADOW(200), MOON_DUST(180), METEOR(0);

        private final int cooldown;

        Skill(int cooldown) {
            this.cooldown = cooldown;
        }

        private boolean availableIn(Phase phase) {
            return switch (this) {
                case NONE, DASH, BARRAGE, RING, MOON_DUST -> true;
                case BEAM -> phase != Phase.NEW_MOON;
                case MOON_RAIN -> phase == Phase.FULL_MOON || phase == Phase.ECLIPSE;
                case SHADOW -> phase == Phase.FIRST_QUARTER || phase == Phase.ECLIPSE;
                case METEOR -> phase == Phase.ECLIPSE;
            };
        }
    }
}
