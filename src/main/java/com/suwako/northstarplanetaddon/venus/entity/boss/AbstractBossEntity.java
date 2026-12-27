package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.combat.AntiCheeseHandler;
import com.suwako.northstarplanetaddon.venus.combat.DamageKind;
import com.suwako.northstarplanetaddon.venus.combat.DamageTrace;
import com.suwako.northstarplanetaddon.venus.combat.WeakPoint;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.item.BallisticCalibratorItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Boss 基类：护甲板 / 本体分离（R1）、窗口期（R5）、弱点与过载（2.4 节）、
 * 每人 DPS 滑动窗口（R4）与反逃课免疫（2.6 节）。
 *
 * <p>三个 Boss 都继承它，只需要提供：</p>
 * <ol>
 *   <li>{@link #createAttributes()} 属性；</li>
 *   <li>构造器里 {@code super(type, level, 护甲板数量, 单板血量, 血条颜色)}；</li>
 *   <li>{@link #registerGoals()} 普通寻路目标 + {@link #tickBossAi()} 招式状态机；</li>
 *   <li>{@link #addWeakPoint} 暴露弱点；</li>
 *   <li>可选覆盖 {@link #phaseThresholds()}（涅斐勒是 60% / 25%）。</li>
 * </ol>
 */
public abstract class AbstractBossEntity extends Monster {

    /**
     * 金星 Boss 统一四态循环枚举（轨道发射重做方案第 2.1 节）。
     * 水星 Boss 的 {@link #usesOrbitalCycle()} 恒为 {@code false}，不进入本状态机。
     */
    public enum OrbitalCycleState {
        /** 空中游击 / 高减伤压制态（受伤 ×0.30）。 */
        COMBAT,
        /** 落地减伤回血态（受伤 ×0.20，可被轨道穿甲弹头打断）。 */
        RECOVERING,
        /** 打断后的破防输出窗口（受伤 ×1.50，含前期硬直）。 */
        VULNERABLE,
        /** 窗口结束后的全向大招（3s 蓄力 + 爆发，弹头柱背面免伤）。 */
        NOVA_CAST;

        public static OrbitalCycleState byOrdinal(int ordinal) {
            OrbitalCycleState[] values = values();
            return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : COMBAT;
        }
    }

    /** 弹头掩体柱安全阴影区判定常量（规格书 §2.4）。 */
    public static final double PIERCER_SCAN_RADIUS = 32.0D;
    public static final double NOVA_DAMAGE_RADIUS = 36.0D;
    public static final double SHADOW_HALF_ANGLE_DEGREES = 25.0D;
    public static final double SHADOW_HALF_ANGLE_COS = Math.cos(Math.toRadians(SHADOW_HALF_ANGLE_DEGREES));
    public static final double SHADOW_MIN_DISTANCE = 0.4D;
    public static final double SHADOW_MAX_DISTANCE = 10.0D;
    public static final double SHADOW_MAX_VERTICAL_DIFF = 5.5D;
    /** NOVA_CAST 蓄力期安全区粒子的扇区半径与半角（规格书 §2.4 视觉引导）。 */
    public static final double SHADOW_GUIDE_MIN_DISTANCE = 1.8D;
    public static final double SHADOW_GUIDE_MAX_DISTANCE = 9.5D;
    public static final double SHADOW_GUIDE_HALF_ANGLE_DEGREES = 24.0D;

    // ------------------------------------------------------------------ 同步数据
    private static final EntityDataAccessor<Float> DATA_PLATE_HP =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_WINDOW =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_OVERLOAD =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    /**
     * 破防（exposed）剩余 tick —— 水星 Boss 的核心机制（见水星 Boss 设计案 2.3 节）。
     *
     * <p>破防不是「弱点部位」：全身命中判定始终一致，只有状态被打开时护甲板才失效、
     * 本体受伤 ×1.5。状态放在基类里，是因为它属于伤害管线（{@code BossDamagePipeline}）
     * 的一等公民；金星的三个 Boss 从不调用 {@link #expose(int)}，因此行为完全不变。</p>
     */
    private static final EntityDataAccessor<Integer> DATA_EXPOSED =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    /** 硬直剩余 tick —— 期间不能移动、不能出招（墨丘利撞墙 / 撞钨锚钉，或金星 Boss 轨道打断硬直）。 */
    private static final EntityDataAccessor<Integer> DATA_STUN =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    /** 金星 Boss 轨道四态循环同步状态（OrbitalCycleState ordinal）。 */
    private static final EntityDataAccessor<Integer> DATA_ORBITAL_STATE =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    /** 金星 Boss 当前轨道四态剩余 tick（供客户端 HUD / 特效读取）。 */
    private static final EntityDataAccessor<Integer> DATA_ORBITAL_TICKS =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);
    /**
     * 休眠状态：建筑结构里预置的 Venus Boss 默认休眠，不受伤、不行动、不显示血条，
     * 直到玩家手持对应唤醒物右键它。
     */
    private static final EntityDataAccessor<Boolean> DATA_DORMANT =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.BOOLEAN);

    /** 单次结算每人每类伤害的滑动窗口容量（128 足够覆盖 20 tick 内的极高射速）。 */
    private static final int DPS_WINDOW_CAPACITY = 128;

    /**
     * 「由 Boss 召唤出来」的实体标签（WP-6.3）。
     *
     * <p>Boss 的召唤技必须有上限，否则玩家只要拖时间就能把场地填满；
     * 而被召唤出来的杂兵也不该再掉一份战利品（那等于刷物品机）。
     * 召唤方打这个标签，杂兵侧在 {@code shouldDropLoot()} 里检查。</p>
     */
    public static final String SUMMON_TAG = "northstar_planet_addon:summoned";

    // ------------------------------------------------------------------ 运行状态
    private final float[] plateHp;
    private final float plateMaxHpEach;
    private final List<WeakPoint> weakPoints = new ArrayList<>();
    private final Map<UUID, DpsWindow[]> dpsWindows = new HashMap<>();
    private final ServerBossEvent bossEvent;

    private long[] weakPointHitTicks = new long[0];
    private double overloadProgress;
    private int overloadTicks;
    private long lastOverloadTick = Long.MIN_VALUE;
    private int windowTicks;
    /** 破防剩余 tick（护甲板失效、受伤 ×1.5）。 */
    private int exposedTicks;
    /** 硬直剩余 tick（不动、不出招）。 */
    private int stunTicks;
    private int transitionTicks;
    private int bossBarTicks;
    private int scalingTicks;
    private int lastPhase = 1;
    private boolean dormantTerrainCleared;
    private DamageTrace lastTrace = DamageTrace.none();

    // ------------------------------------------------------------------ 轨道四态循环运行状态（仅金星 Boss）
    private OrbitalCycleState orbitalCycleState = OrbitalCycleState.COMBAT;
    private int orbitalStateTicks = -1;
    private int recoveryHealTickCounter;
    private float recoveryDamageAccumulated;
    @Nullable
    private UUID boundPiercerUuid;

    protected AbstractBossEntity(EntityType<? extends AbstractBossEntity> type, Level level,
                                 int plateCount, float plateHpEach, BossEvent.BossBarColor barColor) {
        super(type, level);
        this.plateMaxHpEach = plateHpEach;
        this.plateHp = new float[Math.max(0, plateCount)];
        Arrays.fill(this.plateHp, plateHpEach);
        this.bossEvent = new ServerBossEvent(this.getDisplayName(), barColor, BossEvent.BossBarOverlay.PROGRESS);
        this.bossEvent.setDarkenScreen(true);
        com.suwako.northstarplanetaddon.common.BossBarRegistry.register(this.bossEvent);
        this.setPersistenceRequired();
        this.setNoAi(false);
    }

    // ================================================================== 注册期
    /** 与设计草案 4.x / 5 章数值对应的属性表。 */
    public static net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder createBossAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 520.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 20.0D);
    }

    // ================================================================== 同步 / 存档
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PLATE_HP, 0.0F);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_WINDOW, false);
        builder.define(DATA_OVERLOAD, 0);
        builder.define(DATA_EXPOSED, 0);
        builder.define(DATA_STUN, 0);
        builder.define(DATA_ORBITAL_STATE, OrbitalCycleState.COMBAT.ordinal());
        builder.define(DATA_ORBITAL_TICKS, 0);
        builder.define(DATA_DORMANT, false);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag plates = new ListTag();
        for (float hp : this.plateHp) {
            plates.add(FloatTag.valueOf(hp));
        }
        tag.put("PhosphorosPlates", plates);
        tag.putDouble("PhosphorosOverload", this.overloadProgress);
        tag.putInt("PhosphorosOverloadTicks", this.overloadTicks);
        tag.putInt("PhosphorosWindowTicks", this.windowTicks);
        tag.putLong("PhosphorosLastOverload", this.lastOverloadTick);
        tag.putInt("MercuryExposedTicks", this.exposedTicks);
        // WP-6.3：多人血量基准与阶段游标必须落盘。不存的话重载后 baseMaxHealth 重新取当前
        // 放大后的血量当基准，人数一变血量就再次乘算（血量越存越大），
        // lastPhase 归 1 还会把已经播过的阶段切换（无敌演出 + 开窗）重放一遍。
        tag.putDouble("PhosphorosBaseMaxHealth", this.baseMaxHealth);
        tag.putInt("PhosphorosLastPhase", this.lastPhase);
        tag.putBoolean("Dormant", this.isDormant());
        tag.putBoolean("DormantTerrainCleared", this.dormantTerrainCleared);
        if (this.usesOrbitalCycle()) {
            tag.putInt("OrbitalCycleState", this.orbitalCycleState.ordinal());
            tag.putInt("OrbitalStateTicks", this.orbitalStateTicks);
            tag.putFloat("OrbitalRecoveryDamage", this.recoveryDamageAccumulated);
            if (this.boundPiercerUuid != null) {
                tag.putUUID("OrbitalBoundPiercer", this.boundPiercerUuid);
            }
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("PhosphorosPlates")) {
            ListTag plates = tag.getList("PhosphorosPlates", 5); // 5 = FLOAT
            for (int i = 0; i < this.plateHp.length && i < plates.size(); i++) {
                this.plateHp[i] = plates.getFloat(i);
            }
        }
        this.overloadProgress = tag.getDouble("PhosphorosOverload");
        this.overloadTicks = tag.getInt("PhosphorosOverloadTicks");
        this.windowTicks = tag.getInt("PhosphorosWindowTicks");
        long last = tag.getLong("PhosphorosLastOverload");
        this.lastOverloadTick = tag.contains("PhosphorosLastOverload") ? last : Long.MIN_VALUE;
        this.exposedTicks = tag.getInt("MercuryExposedTicks");
        if (tag.contains("PhosphorosBaseMaxHealth")) {
            this.baseMaxHealth = tag.getDouble("PhosphorosBaseMaxHealth");
        }
        if (tag.contains("PhosphorosLastPhase")) {
            // 直接对齐，不触发 onPhaseChanged：阶段演出只该在「这次战斗中第一次跨过阈值」时播
            this.lastPhase = tag.getInt("PhosphorosLastPhase");
        } else {
            this.lastPhase = this.getPhase();
        }
        if (this.usesOrbitalCycle() && tag.contains("OrbitalCycleState")) {
            this.orbitalCycleState = OrbitalCycleState.byOrdinal(tag.getInt("OrbitalCycleState"));
            this.orbitalStateTicks = tag.getInt("OrbitalStateTicks");
            this.recoveryDamageAccumulated = tag.getFloat("OrbitalRecoveryDamage");
            this.boundPiercerUuid = tag.hasUUID("OrbitalBoundPiercer") ? tag.getUUID("OrbitalBoundPiercer") : null;
        }
        if (tag.contains("DormantTerrainCleared")) {
            this.dormantTerrainCleared = tag.getBoolean("DormantTerrainCleared");
        }
        if (tag.contains("Dormant")) {
            this.setDormant(tag.getBoolean("Dormant"));
        }
    }

    // ================================================================== 休眠 / 唤醒

    /** 是否为建筑中预置的休眠 Boss。 */
    public boolean isDormant() {
        return this.entityData.get(DATA_DORMANT);
    }

    /**
     * 在结构生成 / 存档读入后再次施加休眠状态。
     *
     * <p>Jigsaw 放置结构时会对实体调用 {@code finalizeSpawn}，部分原版初始化逻辑会重置 AI 标志；
     * 因此 finalize 结束后需要把「休眠」重新落到运行时标志上。</p>
     */
    private void applyDormantState() {
        boolean dormant = this.isDormant();
        this.setNoAi(dormant);
        this.setNoGravity(dormant || this.awakeNoGravity());
        if (dormant) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            this.bossEvent.removeAllPlayers();
            this.bossEvent.setVisible(false);
        } else {
            this.bossBarTicks = 0;
        }
    }

    /** 设置休眠状态（服务端持久化；DATA_DORMANT 会同步给客户端）。 */
    public void setDormant(boolean dormant) {
        this.entityData.set(DATA_DORMANT, dormant);
        this.applyDormantState();
        if (!dormant && this.level() instanceof ServerLevel) {
            this.updateBossBar();
        }
    }

    /** 该 Boss 醒来后是否仍保持无重力（阿佛洛狄忒是飞行 Boss，覆写为 true）。 */
    protected boolean awakeNoGravity() {
        return false;
    }

    /** 是否是对应的唤醒物（默认没有；赫菲斯托斯 / 阿佛洛狄忒覆写）。 */
    protected boolean isWakeKey(ItemStack stack) {
        return false;
    }

    /** 手持错误物品右键休眠 Boss 时的提示。 */
    protected Component wakeHint() {
        return Component.translatable("message.northstar_planet_addon.dormant.needs_key");
    }

    /**
     * 休眠 Boss 首次加载时清理周围自然金星地表方块的水平半径（0 表示不清理）。
     * 用于兜底清除结构生成后仍可能残留在 Boss 周围的原始金星地表地形或后期装饰特征。
     */
    protected int dormantTerrainClearRadius() {
        return 0;
    }

    /** 清理范围相对 Boss 脚底 Y 的最低偏移（默认 0，绝不破坏脚下地板）。 */
    protected int dormantTerrainClearMinYOffset() {
        return 0;
    }

    /** 清理范围相对 Boss 脚底 Y 的最高偏移。 */
    protected int dormantTerrainClearMaxYOffset() {
        return 18;
    }

    private void clearDormantNaturalTerrain(ServerLevel serverLevel) {
        this.dormantTerrainCleared = true;
        int radius = this.dormantTerrainClearRadius();
        if (radius <= 0) {
            return;
        }
        int cx = net.minecraft.util.Mth.floor(this.getX());
        int cy = net.minecraft.util.Mth.floor(this.getY());
        int cz = net.minecraft.util.Mth.floor(this.getZ());
        int minY = Math.max(serverLevel.getMinBuildHeight(), cy + this.dormantTerrainClearMinYOffset());
        int maxY = Math.min(serverLevel.getMaxBuildHeight() - 1, cy + this.dormantTerrainClearMaxYOffset());
        int rSq = radius * radius;
        net.minecraft.core.BlockPos.MutableBlockPos cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
        net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > rSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    cursor.set(cx + dx, y, cz + dz);
                    if (!serverLevel.isLoaded(cursor)) {
                        continue;
                    }
                    net.minecraft.world.level.block.state.BlockState state = serverLevel.getBlockState(cursor);
                    if (isNaturalVenusTerrainBlock(state)) {
                        serverLevel.setBlock(cursor, air, 2);
                    }
                }
            }
        }
    }

    private static boolean isNaturalVenusTerrainBlock(net.minecraft.world.level.block.state.BlockState state) {
        if (state.isAir()) {
            return false;
        }
        net.minecraft.resources.ResourceLocation id =
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) {
            return false;
        }
        String ns = id.getNamespace();
        String path = id.getPath();
        if ("northstar".equals(ns)) {
            return "venus_gravel".equals(path)
                    || "venus_stone".equals(path)
                    || "venus_plume".equals(path)
                    || "tall_venus_mycelium".equals(path)
                    || "venus_vines".equals(path)
                    || "glowing_venus_vines".equals(path)
                    || (path.startsWith("venus_") && path.endsWith("_ore"));
        }
        if ("minecraft".equals(ns)) {
            return "basalt".equals(path) || "tuff".equals(path) || "magma_block".equals(path);
        }
        if ("create".equals(ns)) {
            return "scoria".equals(path) || "scorchia".equals(path) || "ochrum".equals(path);
        }
        return false;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnType, spawnData);
        if (this.isDormant()) {
            this.applyDormantState();
        }
        return result;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.isDormant()) {
            return super.mobInteract(player, hand);
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!this.isWakeKey(stack)) {
            if (!this.level().isClientSide) {
                player.displayClientMessage(this.wakeHint().copy().withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        this.wakeUp(player);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    /**
     * 把休眠 Boss 唤醒：恢复 AI / 重力、显示血条、清掉休眠名并播放一次苏醒反馈。
     * 只能在服务端调用；交互入口已保证每只 Boss 只会被唤醒一次。
     */
    public void wakeUp(Player player) {
        if (!this.isDormant()) {
            return;
        }
        this.setCustomName(null);
        this.setCustomNameVisible(false);
        this.setDormant(false);
        this.setPersistenceRequired();
        if (this.level() instanceof ServerLevel serverLevel) {
            SkillFx.broadcast(serverLevel, ParticleTypes.END_ROD,
                    this.getX(), this.getY() + this.getBbHeight() * 0.55D, this.getZ(),
                    36, 1.8D, 1.8D, 1.8D, 0.12D);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN,
                    SoundSource.HOSTILE, 1.2F, 0.65F);
        }
        player.displayClientMessage(Component.translatable("message.northstar_planet_addon.summon_success",
                        this.getDisplayName())
                .withStyle(ChatFormatting.DARK_RED), false);
    }

    // ================================================================== tick
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.isDormant()) {
            if (!this.dormantTerrainCleared && this.level() instanceof ServerLevel serverLevel) {
                this.clearDormantNaturalTerrain(serverLevel);
            }
            // 休眠 Boss：不推进阶段、轨道循环、血条人数缩放或多人血量。
            this.setDeltaMovement(Vec3.ZERO);
            if (--this.bossBarTicks <= 0) {
                this.bossBarTicks = 20;
                this.updateBossBar();
            }
            return;
        }
        if (this.transitionTicks > 0) {
            this.transitionTicks--;
        }
        if (this.overloadTicks > 0) {
            this.overloadTicks--;
            if (this.overloadTicks == 0) {
                this.overloadProgress = 0.0D;
            }
        }
        if (this.windowTicks > 0) {
            this.windowTicks--;
        }
        if (this.exposedTicks > 0) {
            this.exposedTicks--;
        }
        if (this.stunTicks > 0) {
            this.stunTicks--;
        }

        int phase = this.getPhase();
        if (phase != this.lastPhase) {
            int previous = this.lastPhase;
            this.lastPhase = phase;
            this.onPhaseChanged(previous, phase);
        }

        this.entityData.set(DATA_PLATE_HP, this.getTotalPlateHp());
        this.entityData.set(DATA_PHASE, phase);
        this.entityData.set(DATA_WINDOW, this.usesOrbitalCycle()
                ? this.orbitalCycleState == OrbitalCycleState.VULNERABLE
                : this.windowTicks > 0);
        this.entityData.set(DATA_OVERLOAD, this.overloadTicks);
        this.entityData.set(DATA_EXPOSED, this.exposedTicks);
        this.entityData.set(DATA_STUN, this.stunTicks);
        if (this.usesOrbitalCycle()) {
            this.entityData.set(DATA_ORBITAL_STATE, this.orbitalCycleState.ordinal());
            this.entityData.set(DATA_ORBITAL_TICKS, Math.max(0, this.orbitalStateTicks));
        }

        if (--this.bossBarTicks <= 0) {
            this.bossBarTicks = 20;
            this.updateBossBar();
        }
        if (--this.scalingTicks <= 0) {
            this.scalingTicks = 100;
            this.applyMultiplayerScaling();
            this.pruneDpsWindows();
        }
    }

    /** 每 tick 由子类实现招式状态机。 */
    protected void tickBossAi() {
    }

    @Override
    protected void customServerAiStep() {
        if (this.isDormant()) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.customServerAiStep();
        if (!this.usesOrbitalCycle()) {
            this.emitWeakPointMarkers();
        }
        this.emitWindowMarkers();
        if (this.transitionTicks > 0) {
            this.getNavigation().stop();
            return;
        }
        if (this.usesOrbitalCycle()) {
            this.tickOrbitalCycle();
            this.tickOrbitalHousekeeping();
        }
        if (this.stunTicks > 0) {
            // 硬直：站着不动、不出招。这是墨丘利撞墙 / 撞钨锚钉以及金星 Boss 轨道打断后的硬直输出期，
            // 所以必须真的停住 —— 不能只靠 AI 目标的 MOVE 标志，否则惯性会把他推出去。
            this.getNavigation().stop();
            net.minecraft.world.phys.Vec3 motion = this.getDeltaMovement();
            this.setDeltaMovement(0.0D, this.isNoGravity() ? 0.0D : Math.min(motion.y, 0.0D), 0.0D);
            return;
        }
        if (this.usesOrbitalCycle()) {
            switch (this.orbitalCycleState) {
                case RECOVERING -> {
                    this.tickRecoveringState();
                    return;
                }
                case VULNERABLE -> {
                    this.tickVulnerableState();
                    return;
                }
                case NOVA_CAST -> {
                    this.tickNovaCastState();
                    return;
                }
                case COMBAT -> {
                    // 正常进入子类战斗 AI
                }
            }
        }
        this.tickBossAi();
    }

    /**
     * 弱点可视化：每 4 tick 在每个「当前暴露」的弱点位置点一颗 END_ROD。
     * 玩家不看模型细节也能找到该打哪儿 —— 这是「护甲板吸收伤害、只有弱点能攒过载」这套机制的必需提示。
     */
    /**
     * 开窗视觉：窗口期内脚下转一圈粒子 + 内圈反向转。
     *
     * <p>原来「开窗」只存在于 HUD 和伤害公式里，玩家在战场上没有任何信号 —— 这是最该有视觉的一刻。
     * 现在窗口内每 2 tick 画两圈会反向旋转的粒子：外圈半径 1.9–2.15 呼吸、内圈 0.8。
     * 粒子类型可被子类覆盖（{@link #windowParticleType()}），阿佛洛狄忒用酸绿、其它 Boss 用白光。</p>
     */
    private void emitWindowMarkers() {
        if (!(this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        if (!this.isWindowOpen() || this.tickCount % 2 != 0) {
            return;
        }
        double base = this.getY() + 0.12D;
        double phase = this.tickCount * 0.16D;
        double outer = 1.9D + Math.sin(this.tickCount * 0.18D) * 0.22D;
        net.minecraft.core.particles.SimpleParticleType particle = this.windowParticleType();
        for (int i = 0; i < 12; i++) {
            double a = phase + i * (Math.PI / 6.0D);
            SkillFx.broadcast(serverLevel, particle,
                    this.getX() + Math.cos(a) * outer, base, this.getZ() + Math.sin(a) * outer,
                    1, 0.0D, 0.02D, 0.0D, 0.0D);
        }
        for (int i = 0; i < 6; i++) {
            double a = -phase * 1.7D + i * (Math.PI / 3.0D);
            SkillFx.broadcast(serverLevel, particle,
                    this.getX() + Math.cos(a) * 0.8D, base + 0.25D, this.getZ() + Math.sin(a) * 0.8D,
                    1, 0.0D, 0.03D, 0.0D, 0.0D);
        }
    }

    /** 开窗粒子类型：默认白光，子类可换成主题色。 */
    protected net.minecraft.core.particles.SimpleParticleType windowParticleType() {
        return net.minecraft.core.particles.ParticleTypes.END_ROD;
    }

    /**
     * 弱点可视化：每 2 tick 在每个「当前暴露」的弱点位置画一小圈会转的 END_ROD。
     *
     * <p>2026-11 加强：原来每 4 tick 只点 1 颗，30 格开外几乎看不见、而且和模型上的自发光糊在一起。
     * 现在改成「中心 1 颗 + 半径 0.26 的 4 颗环绕」，旋转相位按 tick 推进，远处看到的是一个
     * <b>在转的亮点</b>而不是随机白点 —— 这是「打得准」的前提。</p>
     */
    private void emitWeakPointMarkers() {
        if (!(this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        if (this.tickCount % 2 != 0) {
            return;
        }
        double yaw = Math.toRadians(this.yBodyRot);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double scale = this.weakPointScale();
        double phase = this.tickCount * 0.35D;
        for (int i = 0; i < this.weakPoints.size(); i++) {
            if (!this.isWeakPointExposed(i)) {
                continue;
            }
            Vec3 local = this.weakPoints.get(i).offset().scale(scale);
            double cx = this.getX() + local.x * cos + local.z * sin;
            double cy = this.getY() + local.y;
            double cz = this.getZ() - local.x * sin + local.z * cos;
            // 中心
            SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.END_ROD,
                    cx, cy, cz, 1, 0.04D, 0.04D, 0.04D, 0.0D);
            // 环绕 4 点：形成一个在转的小圈
            for (int k = 0; k < 4; k++) {
                double a = phase + k * (Math.PI / 2.0D);
                SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.END_ROD,
                        cx + Math.cos(a) * 0.26D, cy + Math.sin(a) * 0.26D * 0.5D, cz + Math.sin(a) * 0.26D,
                        1, 0.0D, 0.01D, 0.0D, 0.0D);
            }
        }
    }

    /** 阶段切换：默认进入 1.5s 无敌演出（非轨道循环 Boss 同时开窗）。 */
    protected void onPhaseChanged(int from, int to) {
        this.transitionTicks = 30;
        if (!this.usesOrbitalCycle()) {
            this.openWindow(to == 3 ? 200 : 100);
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                    this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    /** 过载触发（第 2.4 节：护甲板受伤 +50%，强制开窗）。 */
    protected void onOverloadTriggered() {
        this.openWindow(PhosphorosConfig.OVERLOAD_WINDOW_TICKS.get());
    }

    // ================================================================== 管线接口
    /** 相位切换 / 死亡演出期间的伤害豁免。 */
    public boolean isDamageImmune() {
        return this.transitionTicks > 0 || this.isDeadOrDying();
    }

    /**
     * 免疫期仍然收到伤害事件时的钩子（默认空实现）。
     *
     * <p>阿佛洛狄忒的「结茧」阶段靠它实现：茧本身免疫，但玩家打茧会消耗茧的护壁，
     * 打碎后提前进入开窗。</p>
     */
    public void onImmuneHit(net.minecraft.world.damagesource.DamageSource source, float amount) {
    }

    public boolean hasLivingPlate() {
        return this.getTotalPlateHp() > 1.0E-4F;
    }

    /**
     * 这只 Boss 是否使用护甲板体系。
     *
     * <p>金星三 Boss = true；水星三 Boss 一律 false（设计案：不要护甲板，全身命中判定一致，
     * 只有破防状态才是输出窗口）。伤害管线用这个开关决定「无板时全额」还是「无板时 5% 刮痧」。</p>
     */
    public boolean usesArmorPlates() {
        return this.plateHp.length > 0;
    }

    public float getTotalPlateHp() {
        float total = 0.0F;
        for (float hp : this.plateHp) {
            total += hp;
        }
        return total;
    }

    public int getPlateCount() {
        return this.plateHp.length;
    }

    public float getPlateHp(int index) {
        return index >= 0 && index < this.plateHp.length ? this.plateHp[index] : 0.0F;
    }

    public float getPlateMaxHpEach() {
        return this.plateMaxHpEach;
    }

    /**
     * 扣护甲板血量。
     *
     * @return 实际被护甲板吸收的伤害
     */
    public float damagePlates(float amount) {
        float remaining = amount;
        for (int i = 0; i < this.plateHp.length && remaining > 0.0F; i++) {
            if (this.plateHp[i] <= 0.0F) {
                continue;
            }
            float applied = Math.min(this.plateHp[i], remaining);
            this.plateHp[i] -= applied;
            remaining -= applied;
            if (this.plateHp[i] <= 1.0E-4F) {
                this.plateHp[i] = 0.0F;
                this.onPlateBroken(i);
            }
        }
        return amount - remaining;
    }

    /**
     * 某一块护甲板被打碎时回调。默认空实现，子类覆盖它做碎甲动画与碎屑粒子。
     *
     * @param index 板序号（0 起），与模型上 {@code plate_1..N} 的骨骼顺序一致
     */
    protected void onPlateBroken(int index) {
    }

    public boolean isOverloaded() {
        // WP-6.3：客户端必须读同步位 —— 服务端字段在客户端恒为 0，
        // HUD / 渲染层之前拿到的永远是「未过载」。
        return this.level().isClientSide
                ? this.entityData.get(DATA_OVERLOAD) > 0
                : this.overloadTicks > 0;
    }

    public int getOverloadTicks() {
        return this.overloadTicks;
    }

    public double getOverloadProgress() {
        return this.overloadProgress;
    }

    public boolean isWindowOpen() {
        if (this.usesOrbitalCycle()) {
            return this.getOrbitalCycleState() == OrbitalCycleState.VULNERABLE;
        }
        return this.level().isClientSide
                ? this.entityData.get(DATA_WINDOW)
                : this.windowTicks > 0;
    }

    public int getWindowTicks() {
        return this.windowTicks;
    }

    public void openWindow(int ticks) {
        this.windowTicks = Math.max(this.windowTicks, ticks);
    }

    // ================================================================== 破防 / 硬直（水星 Boss 机制）
    /**
     * 打开破防状态。重复触发只刷新剩余时间，不叠倍率（设计案 2.3 节）。
     *
     * <p>破防由环境（昼夜交替、温度错配）或工业战斗道具（钨锚钉、液氧冷却弹、钨加热板、
     * 反射镜）打开，与「打中某个部位」无关：全身命中判定始终一致。</p>
     */
    public void expose(int ticks) {
        if (ticks <= 0) {
            return;
        }
        boolean wasExposed = this.isExposed();
        this.exposedTicks = Math.max(this.exposedTicks, ticks);
        if (!wasExposed && this.level() instanceof ServerLevel serverLevel) {
            SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.CRIT,
                    this.getX(), this.getY() + this.getBbHeight() * 0.55D, this.getZ(),
                    40, this.getBbWidth() * 0.6D, this.getBbHeight() * 0.35D, this.getBbWidth() * 0.6D, 0.35D);
            SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.END_ROD,
                    this.getX(), this.getY() + this.getBbHeight() * 0.55D, this.getZ(),
                    16, this.getBbWidth() * 0.4D, this.getBbHeight() * 0.3D, this.getBbWidth() * 0.4D, 0.12D);
            this.onExposed(ticks);
        }
    }

    /** 破防刚被打开时的一次性回调（子类接音效 / 状态切换）。 */
    protected void onExposed(int ticks) {
    }

    public boolean isExposed() {
        return this.exposedTicks > 0;
    }

    public int getExposedTicks() {
        return this.exposedTicks;
    }

    /**
     * 客户端可读的破防状态（走同步位）。
     *
     * <p>{@link #getExposedTicks()} 返回的是本端字段 —— 服务端每 tick 写，客户端只有同步值。
     * 渲染器要按状态换贴图时必须用这个。</p>
     */
    public boolean isExposedSynced() {
        return this.entityData.get(DATA_EXPOSED) > 0;
    }

    /** 客户端可读的硬直状态（走同步位）。 */
    public boolean isStunnedSynced() {
        return this.entityData.get(DATA_STUN) > 0;
    }

    /** 进入硬直：期间不移动、不出招。与破防是两个独立状态，可同时存在。 */
    public void stun(int ticks) {
        if (ticks <= 0) {
            return;
        }
        this.stunTicks = Math.max(this.stunTicks, ticks);
        this.getNavigation().stop();
        this.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
    }

    public boolean isStunned() {
        return this.stunTicks > 0;
    }

    public int getStunTicks() {
        return this.stunTicks;
    }

    /** 破防期间护甲板视为不存在：伤害管线据此把伤害全部打进本体。 */
    public boolean platesDisabled() {
        return this.isExposed() && this.exposedTicks > 0;
    }

    public int getTransitionTicks() {
        return this.transitionTicks;
    }

    // ================================================================== 阶段
    public int getPhase() {
        float ratio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        float[] thresholds = this.phaseThresholds();
        if (ratio > thresholds[0]) {
            return 1;
        }
        return ratio > thresholds[1] ? 2 : 3;
    }

    /** P1→P2、P2→P3 的血量比例阈值。 */
    protected float[] phaseThresholds() {
        return new float[]{0.66F, 0.33F};
    }

    /**
     * 把「上一次看到的阶段」对齐到当前血量，且<b>不</b>触发 {@link #onPhaseChanged}。
     *
     * <p>给脱战重置用：水星 Boss 在 P3 会召唤分身 / 加移速，重置回满血后如果不同步这个字段，
     * 下一次血量跌破阈值时 {@code lastPhase} 还停在 3，阶段回调就再也不会触发一次 ——
     * 表现为「重置后这一整场 Boss 都不召唤分身了」。金星三 Boss 从不调用它，行为不变。</p>
     */
    protected void resetPhaseTracking() {
        this.lastPhase = this.getPhase();
    }

    // ================================================================== 弱点 / 过载
    protected WeakPoint addWeakPoint(String id, Vec3 offset, double radius, int exposeIn) {
        WeakPoint weakPoint = new WeakPoint(id, offset, radius, exposeIn);
        this.weakPoints.add(weakPoint);
        this.weakPointHitTicks = new long[this.weakPoints.size()];
        return weakPoint;
    }

    public List<WeakPoint> getWeakPoints() {
        return this.weakPoints;
    }

    /**
     * 弱点偏移的缩放系数（WP-6.3）。
     *
     * <p>弱点坐标是「静止体型下的模型偏移」。阿佛洛狄忒在 P3 会放大到 2 倍体型，
     * 如果不同步缩放弱点偏移，胸口硫晶核的判定球会留在半空中（看得见打得空）。
     * 默认 1.0，只有会改体型的 Boss 覆盖它。</p>
     */
    protected double weakPointScale() {
        return 1.0D;
    }

    public boolean isWeakPointExposed(int index) {
        if (index < 0 || index >= this.weakPoints.size()) {
            return false;
        }
        if (this.isOverloaded() || this.isWindowOpen()) {
            return true;
        }
        return this.weakPoints.get(index).exposedIn(this.getPhase());
    }

    /**
     * 弱点命中判定：命中位置落在弱点球内且该点位冷却已过，则累加过载值。
     *
     * @return 是否命中弱点
     */
    public boolean tryHitWeakPoint(Vec3 hitPosition, @javax.annotation.Nullable LivingEntity attacker, DamageKind kind) {
        if (this.weakPoints.isEmpty()) {
            return false;
        }
        long now = this.level().getGameTime();
        int cooldown = PhosphorosConfig.WEAK_POINT_COOLDOWN_TICKS.get();
        for (int i = 0; i < this.weakPoints.size(); i++) {
            WeakPoint weakPoint = this.weakPoints.get(i);
            if (!this.isWeakPointExposed(i)) {
                continue;
            }
            // 弱点偏移是「实体局部坐标」（-Z 为正面），必须按身体朝向旋转后再加世界坐标；
            // 否则尾巴转到别的方向时命中球还停在世界 +Z 侧，看得见打不到。
            double yaw = Math.toRadians(this.yBodyRot);
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            Vec3 local = weakPoint.offset().scale(this.weakPointScale());
            Vec3 world = this.position().add(
                    local.x * cos + local.z * sin,
                    local.y,
                    -local.x * sin + local.z * cos);
            double radius = Math.max(weakPoint.radius(), (double) PhosphorosConfig.WEAK_POINT_RADIUS.get());
            if (world.distanceToSqr(hitPosition) > radius * radius) {
                continue;
            }
            if (now - this.weakPointHitTicks[i] < cooldown) {
                return false;
            }
            this.weakPointHitTicks[i] = now;
            double gain = switch (kind) {
                case BALLISTIC -> 1.0D;
                case MELEE -> 0.5D;
                default -> 0.7D;
            };
            if (kind == DamageKind.BALLISTIC && attacker instanceof Player player
                    && BallisticCalibratorItem.isCarriedBy(player)) {
                gain += BallisticCalibratorItem.EXTRA_OVERLOAD;
            }
            this.addOverloadPoints(gain);
            // 命中反馈：弱点位置炸一簇粒子 + 给攻击者打一行动作条，玩家才知道「打对了」
            if (this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.CRIT,
                        world.x, world.y, world.z, 20, 0.45D, 0.45D, 0.45D, 0.25D);
                SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.END_ROD,
                        world.x, world.y, world.z, 8, 0.2D, 0.2D, 0.2D, 0.05D);
                if (attacker instanceof net.minecraft.server.level.ServerPlayer player) {
                    // 弱点命中反馈走语言键（含弱点 id 与本次过载值），颜色用样式而不是 § 颜色码，
                    // 这样英文客户端也能正常显示。
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                    "message.northstar_planet_addon.weak_point_hit",
                                    weakPoint.id(), String.format("%.1f", gain))
                            .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                }
            }
            return true;
        }
        return false;
    }

    /** 机制性过载（压力锤震荡波）。 */
    public void addOverloadFromMechanic(double points) {
        this.addOverloadPoints(points);
    }

    protected void addOverloadPoints(double points) {
        long now = this.level().getGameTime();
        if (this.overloadTicks > 0) {
            return;
        }
        int cooldown = PhosphorosConfig.OVERLOAD_INTERNAL_COOLDOWN_TICKS.get();
        if (this.lastOverloadTick != Long.MIN_VALUE && now - this.lastOverloadTick < cooldown) {
            return;
        }
        this.overloadProgress += points;
        double cap = PhosphorosConfig.OVERLOAD_POINTS.get();
        if (this.overloadProgress >= cap) {
            this.overloadProgress = 0.0D;
            this.overloadTicks = PhosphorosConfig.OVERLOAD_DURATION_TICKS.get();
            this.lastOverloadTick = now;
            this.onOverloadTriggered();
        }
    }

    // ================================================================== R4 DPS 窗口
    /**
     * 消耗某名玩家在当前滑动窗口内的剩余额度。
     *
     * @return 允许通过的伤害（已记入窗口）
     */
    public float consumeDpsBudget(UUID playerId, DamageKind kind, float requested) {
        float cap = kind.perPlayerDpsCap();
        if (cap <= 0.0F) {
            return 0.0F;
        }
        // 第 3.2 节：弹道上限随阶段 13 → 15 → 17，近战保持 45
        if (kind != DamageKind.MELEE) {
            cap *= 1.0F + 0.15F * (this.getPhase() - 1);
        }
        if (this.usesOrbitalCycle() && this.orbitalCycleState == OrbitalCycleState.VULNERABLE) {
            // 金星 Boss 破防窗口期适度放宽 DPS 上限，保证 8 秒输出畅快同时防止秒杀
            cap *= 1.25F;
        }
        long now = this.level().getGameTime();
        int window = PhosphorosConfig.DPS_WINDOW_TICKS.get();
        DpsWindow dpsWindow = this.dpsWindows
                .computeIfAbsent(playerId, id -> {
                    DpsWindow[] windows = new DpsWindow[DamageKind.values().length];
                    for (int i = 0; i < windows.length; i++) {
                        windows[i] = new DpsWindow();
                    }
                    return windows;
                })[kind.ordinal()];

        dpsWindow.prune(now - window);
        float used = dpsWindow.sum();
        float allowed = Math.max(0.0F, Math.min(requested, cap - used));
        if (allowed > 0.0F) {
            dpsWindow.add(now, allowed);
        }
        return allowed;
    }

    /** 调试用：当前窗口已用额度 / 上限。 */
    public float[] debugDps(UUID playerId, DamageKind kind) {
        DpsWindow[] windows = this.dpsWindows.get(playerId);
        if (windows == null) {
            return new float[]{0.0F, kind.perPlayerDpsCap()};
        }
        long now = this.level().getGameTime();
        DpsWindow window = windows[kind.ordinal()];
        window.prune(now - PhosphorosConfig.DPS_WINDOW_TICKS.get());
        return new float[]{window.sum(), kind.perPlayerDpsCap()};
    }

    private void pruneDpsWindows() {
        long cutoff = this.level().getGameTime() - PhosphorosConfig.DPS_WINDOW_TICKS.get();
        Iterator<Map.Entry<UUID, DpsWindow[]>> iterator = this.dpsWindows.entrySet().iterator();
        while (iterator.hasNext()) {
            DpsWindow[] windows = iterator.next().getValue();
            boolean empty = true;
            for (DpsWindow window : windows) {
                window.prune(cutoff);
                if (window.sum() > 0.0F) {
                    empty = false;
                }
            }
            if (empty) {
                iterator.remove();
            }
        }
    }

    /** 无对象分配的环形缓冲：只存 (tick, damage)。 */
    private static final class DpsWindow {
        private final long[] ticks = new long[DPS_WINDOW_CAPACITY];
        private final float[] amounts = new float[DPS_WINDOW_CAPACITY];
        private int head;
        private int size;

        void add(long tick, float amount) {
            int index = (this.head + this.size) % DPS_WINDOW_CAPACITY;
            if (this.size < DPS_WINDOW_CAPACITY) {
                this.size++;
            } else {
                this.head = (this.head + 1) % DPS_WINDOW_CAPACITY;
            }
            this.ticks[index] = tick;
            this.amounts[index] = amount;
        }

        void prune(long minimumTick) {
            while (this.size > 0 && this.ticks[this.head] <= minimumTick) {
                this.amounts[this.head] = 0.0F;
                this.head = (this.head + 1) % DPS_WINDOW_CAPACITY;
                this.size--;
            }
        }

        float sum() {
            float total = 0.0F;
            for (int i = 0; i < this.size; i++) {
                total += this.amounts[(this.head + i) % DPS_WINDOW_CAPACITY];
            }
            return total;
        }
    }

    // ================================================================== 血条 / 缩放
    private void updateBossBar() {
        if (this.level() instanceof ServerLevel serverLevel) {
            if (this.isDormant() || !this.isAlive()) {
                this.bossEvent.setVisible(false);
                this.bossEvent.removeAllPlayers();
                return;
            }
            this.bossEvent.setProgress(Math.max(0.0F, this.getHealth() / this.getMaxHealth()));
            this.bossEvent.setName(this.getDisplayName());
            this.bossEvent.setVisible(true);
            for (ServerPlayer player : serverLevel.getPlayers(
                    p -> p.isAlive() && !p.isDeadOrDying() && !p.isRemoved()
                            && p.distanceToSqr(this) < 64.0D * 64.0D)) {
                this.bossEvent.addPlayer(player);
            }
            for (ServerPlayer player : List.copyOf(this.bossEvent.getPlayers())) {
                if (!player.isAlive() || player.isDeadOrDying() || player.isRemoved()
                        || player.level() != serverLevel
                        || player.distanceToSqr(this) >= 64.0D * 64.0D) {
                    this.bossEvent.removePlayer(player);
                }
            }
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    /** 第 2.5 节：HP × (1 + 0.5 × (人数 - 1))，人数变化时按血量比例平滑缩放。 */
    private void applyMultiplayerScaling() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        AttributeInstance maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        // 基准血量 = 首次缩放前的值，避免反复乘算
        if (this.baseMaxHealth <= 0.0D) {
            this.baseMaxHealth = maxHealth.getBaseValue();
        }
        int players = Math.max(1, serverLevel.getPlayers(p -> p.isAlive() && !p.isSpectator()
                && p.distanceToSqr(this) < 64.0D * 64.0D).size());
        double scale = 1.0D + PhosphorosConfig.BOSS_HP_PER_EXTRA_PLAYER.get() * (players - 1);
        double target = this.baseMaxHealth * scale;
        if (Math.abs(maxHealth.getBaseValue() - target) < 0.5D) {
            return;
        }
        float ratio = this.getHealth() / this.getMaxHealth();
        maxHealth.setBaseValue(target);
        this.setHealth(Math.max(1.0F, this.getMaxHealth() * ratio));
    }

    private double baseMaxHealth = -1.0D;

    @Override
    public void die(DamageSource source) {
        this.bossEvent.removeAllPlayers();
        if (this.level() instanceof ServerLevel serverLevel) {
            SkillFx.broadcast(serverLevel, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                    this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(), 4, 1.5D, 1.0D, 1.5D, 0.0D);
        }
        super.die(source);
    }

    /**
     * 移除时清血条（WP-6.3）。
     *
     * <p>原来只在 {@link #die} 里清：区块卸载导致实体被移除、{@code /kill} 以外的移除路径
     * （例如换维度、被指令清场）都会把玩家永久挂在一条再也不更新的 Boss 血条上。</p>
     */
    @Override
    public void remove(Entity.RemovalReason reason) {
        this.bossEvent.removeAllPlayers();
        com.suwako.northstarplanetaddon.common.BossBarRegistry.unregister(this.bossEvent);
        super.remove(reason);
    }

    /**
     * 区块卸载走 {@link #onRemovedFromLevel()}（绕过 {@link #remove}）：
     * 这里必须同样清血条并注销注册表，否则玩家死后重生远离导致区块卸载时，旧血条永不消失，
     * 再次回到战斗区块重载 Boss 后会出现双血条。
     */
    @Override
    public void onRemovedFromLevel() {
        this.bossEvent.removeAllPlayers();
        com.suwako.northstarplanetaddon.common.BossBarRegistry.unregister(this.bossEvent);
        super.onRemovedFromLevel();
    }

    // ================================================================== 反逃课
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // /kill 走 LivingEntity#kill() = hurt(genericKill, MAX_VALUE)：处决类伤害必须始终生效，
        // 阶段转换的无敌窗口也不能拦（AntiCheeseHandler 的注释同样写明「管理员权限本就该能杀」）。
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return false;
        }
        if (this.isDormant()) {
            return true;
        }
        if (this.transitionTicks > 0) {
            return true;
        }
        return super.isInvulnerableTo(source) || AntiCheeseHandler.isBlocked(source);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        // 免疫击退
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean startRiding(Entity entity, boolean force) {
        return false;
    }

    // ================================================================== 金星 Boss 轨道四态循环（规格书 §2）

    /**
     * 是否启用金星 Boss 统一四态循环（COMBAT / RECOVERING / VULNERABLE / NOVA_CAST）。
     *
     * <p>水星 Boss 恒为 {@code false}；金星三 Boss（涅斐勒 / 赫菲斯托斯 / 阿佛洛狄忒）覆写为 {@code true}。</p>
     */
    public boolean usesOrbitalCycle() {
        return false;
    }

    /** 当前轨道四态（双端可读：客户端读同步位，服务端读权威状态）。 */
    public OrbitalCycleState getOrbitalCycleState() {
        if (this.level().isClientSide) {
            return OrbitalCycleState.byOrdinal(this.entityData.get(DATA_ORBITAL_STATE));
        }
        return this.orbitalCycleState;
    }

    /** 当前轨道态剩余 tick（双端可读）。 */
    public int getOrbitalStateTicks() {
        if (this.level().isClientSide) {
            return this.entityData.get(DATA_ORBITAL_TICKS);
        }
        return Math.max(0, this.orbitalStateTicks);
    }

    /** 绑定为当前掩体柱的轨道穿甲柱 UUID（无弹头硬打打断时为 {@code null}）。 */
    @Nullable
    public UUID getBoundPiercerUuid() {
        return this.boundPiercerUuid;
    }

    /** 当前 RECOVERING 态已累计的折算伤害（用于无弹头硬打 8% MaxHP 兜底打断）。 */
    public float getRecoveryDamageAccumulated() {
        return this.recoveryDamageAccumulated;
    }

    /**
     * 服务端每 tick 推进轨道四态状态机（仅在 {@link #usesOrbitalCycle()} 为 {@code true} 时运行）。
     */
    private void tickOrbitalCycle() {
        if (!(this.level() instanceof ServerLevel serverLevel) || !this.isAlive()) {
            return;
        }
        if (this.orbitalStateTicks < 0) {
            this.orbitalStateTicks = this.rollCombatDurationTicks();
        }
        switch (this.orbitalCycleState) {
            case COMBAT -> {
                if (!this.hasActiveCombatEngagement(serverLevel)) {
                    return;
                }
                if (--this.orbitalStateTicks <= 0) {
                    this.enterRecoveringState();
                }
            }
            case RECOVERING -> {
                this.recoveryHealTickCounter++;
                if (this.recoveryHealTickCounter >= 20) {
                    this.recoveryHealTickCounter = 0;
                    float heal = (float) (this.getMaxHealth()
                            * PhosphorosConfig.ORBITAL_RECOVER_HEAL_RATIO_PER_SECOND.get());
                    if (heal > 0.0F && this.getHealth() < this.getMaxHealth()) {
                        this.heal(heal);
                    }
                }
                if (this.tickCount % 4 == 0) {
                    this.emitRecoveryAuraFx(serverLevel);
                }
                if (--this.orbitalStateTicks <= 0) {
                    // 10s 未被打断：直接切回 COMBAT，不触发 VULNERABLE 与 NOVA_CAST（规格书 §2.3）
                    this.enterCombatState();
                }
            }
            case VULNERABLE -> {
                if (--this.orbitalStateTicks <= 0) {
                    this.enterNovaCastState();
                }
            }
            case NOVA_CAST -> {
                if (this.tickCount % 4 == 0) {
                    this.emitNovaShadowGuidanceFx(serverLevel);
                }
                if (--this.orbitalStateTicks <= 0) {
                    this.resolveOrbitalNova(serverLevel);
                    this.enterCombatState();
                }
            }
        }
    }

    private boolean hasActiveCombatEngagement(ServerLevel serverLevel) {
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive() && target.distanceToSqr(this) <= 64.0D * 64.0D) {
            return true;
        }
        return !serverLevel.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
                && p.distanceToSqr(this) <= 48.0D * 48.0D).isEmpty();
    }

    private int rollCombatDurationTicks() {
        int min = PhosphorosConfig.ORBITAL_COMBAT_MIN_TICKS.get();
        int max = Math.max(min, PhosphorosConfig.ORBITAL_COMBAT_MAX_TICKS.get());
        return min + this.random.nextInt(max - min + 1);
    }

    /** 切入 COMBAT 态（重置计时与掩体绑定）。 */
    public void enterCombatState() {
        this.orbitalCycleState = OrbitalCycleState.COMBAT;
        this.orbitalStateTicks = this.rollCombatDurationTicks();
        this.recoveryHealTickCounter = 0;
        this.recoveryDamageAccumulated = 0.0F;
        this.boundPiercerUuid = null;
        this.onEnterCombatState();
    }

    /** 切入 RECOVERING 态（落地减伤回血，等待轨道穿甲弹头打断）。 */
    public void enterRecoveringState() {
        this.orbitalCycleState = OrbitalCycleState.RECOVERING;
        this.orbitalStateTicks = PhosphorosConfig.ORBITAL_RECOVER_MAX_TICKS.get();
        this.recoveryHealTickCounter = 0;
        this.recoveryDamageAccumulated = 0.0F;
        this.boundPiercerUuid = null;
        this.onEnterRecoveringState();
        if (this.level() instanceof ServerLevel serverLevel) {
            this.broadcastActionBar(serverLevel,
                    Component.translatable("message.northstar_planet_addon.boss.orbital_recovering",
                            this.getDisplayName()).withStyle(ChatFormatting.GOLD),
                    48.0D);
        }
    }

    /** 切入 NOVA_CAST 态（3s 全向大招蓄力，同时在掩体柱背面绘制青白安全阴影区）。 */
    public void enterNovaCastState() {
        this.orbitalCycleState = OrbitalCycleState.NOVA_CAST;
        this.orbitalStateTicks = PhosphorosConfig.ORBITAL_NOVA_WINDUP_TICKS.get();
        this.stunTicks = 0;
        this.onEnterNovaCastState();
        if (this.level() instanceof ServerLevel serverLevel) {
            this.emitNovaShadowGuidanceFx(serverLevel);
            this.broadcastActionBar(serverLevel,
                    Component.translatable("message.northstar_planet_addon.boss.orbital_nova_charge",
                            this.getDisplayName()).withStyle(ChatFormatting.RED),
                    48.0D);
        }
    }

    /** 测试 / 调试用：直接切换至指定轨道态与剩余时长。 */
    public void forceOrbitalCycleState(OrbitalCycleState state, int ticks) {
        if (!this.usesOrbitalCycle()) {
            return;
        }
        this.orbitalCycleState = state;
        this.orbitalStateTicks = Math.max(1, ticks);
        this.entityData.set(DATA_ORBITAL_STATE, state.ordinal());
        this.entityData.set(DATA_ORBITAL_TICKS, this.orbitalStateTicks);
        this.entityData.set(DATA_WINDOW, state == OrbitalCycleState.VULNERABLE);
        if (state == OrbitalCycleState.RECOVERING) {
            this.recoveryHealTickCounter = 0;
            this.recoveryDamageAccumulated = 0.0F;
            this.boundPiercerUuid = null;
            this.onEnterRecoveringState();
        } else if (state == OrbitalCycleState.NOVA_CAST) {
            this.stunTicks = 0;
            this.onEnterNovaCastState();
        } else if (state == OrbitalCycleState.COMBAT) {
            this.onEnterCombatState();
        }
    }

    /**
     * 轨道穿甲柱落地撞击时的回血打断钩子（规格书 §1.6 & §2.3）。
     *
     * @param piercer 命中本 Boss 范围的轨道穿甲柱实体
     * @return 是否成功打断回血状态
     */
    public boolean onOrbitalPiercerInterrupt(OrbitalPiercerEntity piercer) {
        if (!this.usesOrbitalCycle() || !this.isAlive()
                || this.orbitalCycleState != OrbitalCycleState.RECOVERING) {
            return false;
        }
        int vulnerableTicks = PhosphorosConfig.ORBITAL_VULNERABLE_TICKS.get();
        int stunDuration = Math.min(vulnerableTicks, PhosphorosConfig.ORBITAL_VULNERABLE_STUN_TICKS.get());
        this.orbitalCycleState = OrbitalCycleState.VULNERABLE;
        this.orbitalStateTicks = vulnerableTicks;
        this.recoveryHealTickCounter = 0;
        this.recoveryDamageAccumulated = 0.0F;
        this.boundPiercerUuid = piercer != null ? piercer.getUUID() : null;
        if (stunDuration > 0) {
            this.stun(stunDuration);
        }
        this.openWindow(vulnerableTicks);
        this.entityData.set(DATA_ORBITAL_STATE, this.orbitalCycleState.ordinal());
        this.entityData.set(DATA_ORBITAL_TICKS, this.orbitalStateTicks);
        this.entityData.set(DATA_WINDOW, true);
        this.onOrbitalInterrupted(piercer, true);
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.3D, this.getZ(),
                    1.2F, 8.0F, 1.4F, 16, 0x5CE6E0, 0xFFF4D2, 0.55F, 36.0F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.ANVIL_BREAK, SoundSource.HOSTILE,
                    2.0F, 0.85F);
            this.broadcastActionBar(serverLevel,
                    Component.translatable("message.northstar_planet_addon.boss.orbital_interrupted",
                            this.getDisplayName()).withStyle(ChatFormatting.AQUA),
                    48.0D);
        }
        return true;
    }

    /**
     * 无弹头硬打兜底：在 {@code RECOVERING} 态累计折算伤害达到 8% MaxHP 时强行打断回血，
     * 进入减半 {@code VULNERABLE} 窗口（4.0s）且不绑定任何掩体柱（规格书 §2.3）。
     */
    public void recordRecoveryDamage(float dealtDamage) {
        if (!this.usesOrbitalCycle() || !this.isAlive()
                || this.orbitalCycleState != OrbitalCycleState.RECOVERING
                || dealtDamage <= 0.0F) {
            return;
        }
        this.recoveryDamageAccumulated += dealtDamage;
        double threshold = this.getMaxHealth() * PhosphorosConfig.ORBITAL_FALLBACK_INTERRUPT_HP_RATIO.get();
        if (this.recoveryDamageAccumulated >= threshold) {
            int vulnerableTicks = PhosphorosConfig.ORBITAL_FALLBACK_VULNERABLE_TICKS.get();
            int stunDuration = Math.min(25, vulnerableTicks / 2);
            this.orbitalCycleState = OrbitalCycleState.VULNERABLE;
            this.orbitalStateTicks = vulnerableTicks;
            this.recoveryHealTickCounter = 0;
            this.recoveryDamageAccumulated = 0.0F;
            this.boundPiercerUuid = null;
            if (stunDuration > 0) {
                this.stun(stunDuration);
            }
            this.openWindow(vulnerableTicks);
            this.entityData.set(DATA_ORBITAL_STATE, this.orbitalCycleState.ordinal());
            this.entityData.set(DATA_ORBITAL_TICKS, this.orbitalStateTicks);
            this.entityData.set(DATA_WINDOW, true);
            this.onOrbitalInterrupted(null, false);
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.HOSTILE,
                        1.8F, 0.9F);
                this.broadcastActionBar(serverLevel,
                        Component.translatable("message.northstar_planet_addon.boss.orbital_interrupted_fallback",
                                this.getDisplayName()).withStyle(ChatFormatting.YELLOW),
                        48.0D);
            }
        }
    }

    /**
     * 安全阴影区判定算法（规格书 §2.4）：遍历所有处于 {@code STATE_ANCHORED} 且距 Boss ≤ 32 格的轨道穿甲柱，
     * 任一柱子满足背面 25° 扇形（cos25° ≈ 0.906）、柱后 0.4~10.0 格、垂直高度差 ≤ 5.5 格即判定完美免伤。
     */
    public static boolean isProtectedByPiercer(Vec3 bossPos, Vec3 playerPos, Collection<OrbitalPiercerEntity> anchors) {
        if (bossPos == null || playerPos == null || anchors == null || anchors.isEmpty()) {
            return false;
        }
        for (OrbitalPiercerEntity anchor : anchors) {
            if (anchor == null || !anchor.isAlive() || !anchor.isAnchored()) {
                continue;
            }
            if (isProtectedByPillarPos(bossPos, playerPos, anchor.position())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 纯几何安全阴影区判定（供 {@link #isProtectedByPiercer} 与单元测试复用）。
     */
    public static boolean isProtectedByPillarPos(Vec3 bossPos, Vec3 playerPos, Vec3 pillarPos) {
        double bx = pillarPos.x - bossPos.x;
        double bz = pillarPos.z - bossPos.z;
        double distBossToPillar = Math.hypot(bx, bz);
        if (distBossToPillar < 0.05D || distBossToPillar > PIERCER_SCAN_RADIUS) {
            return false;
        }

        double px = playerPos.x - pillarPos.x;
        double pz = playerPos.z - pillarPos.z;
        double distPillarToPlayer = Math.hypot(px, pz);
        if (distPillarToPlayer < SHADOW_MIN_DISTANCE || distPillarToPlayer > SHADOW_MAX_DISTANCE) {
            return false;
        }

        double distBossToPlayer = Math.hypot(playerPos.x - bossPos.x, playerPos.z - bossPos.z);
        if (distBossToPlayer <= distBossToPillar) {
            return false;
        }

        if (Math.abs(playerPos.y - pillarPos.y) > SHADOW_MAX_VERTICAL_DIFF) {
            return false;
        }

        // dot(normalize(pillar - boss), normalize(player - pillar)) >= cos(25°)
        double dot = (bx * px + bz * pz) / (distBossToPillar * distPillarToPlayer);
        return dot >= SHADOW_HALF_ANGLE_COS;
    }

    /** 查找 Boss 32 格范围内全部处于 {@code STATE_ANCHORED} 的轨道穿甲柱。 */
    protected List<OrbitalPiercerEntity> findNearbyAnchoredPiercers(ServerLevel serverLevel) {
        AABB scanBox = new AABB(
                this.getX() - PIERCER_SCAN_RADIUS, this.getY() - 16.0D, this.getZ() - PIERCER_SCAN_RADIUS,
                this.getX() + PIERCER_SCAN_RADIUS, this.getY() + 16.0D, this.getZ() + PIERCER_SCAN_RADIUS);
        List<OrbitalPiercerEntity> list = new ArrayList<>(serverLevel.getEntitiesOfClass(
                OrbitalPiercerEntity.class, scanBox,
                p -> p.isAlive() && p.isAnchored()
                        && Math.hypot(p.getX() - this.getX(), p.getZ() - this.getZ()) <= PIERCER_SCAN_RADIUS));
        if (this.boundPiercerUuid != null) {
            Entity bound = serverLevel.getEntity(this.boundPiercerUuid);
            if (bound instanceof OrbitalPiercerEntity piercer && piercer.isAlive() && piercer.isAnchored()
                    && !list.contains(piercer)
                    && Math.hypot(piercer.getX() - this.getX(), piercer.getZ() - this.getZ()) <= PIERCER_SCAN_RADIUS) {
                list.add(piercer);
            }
        }
        return list;
    }

    /** 在 NOVA_CAST 3 秒蓄力期间，每 4 tick 在每根锚定弹头柱背面扇区（dist 1.8~9.5、±24°）刷出青白安全光粒。 */
    private void emitNovaShadowGuidanceFx(ServerLevel serverLevel) {
        List<OrbitalPiercerEntity> anchors = this.findNearbyAnchoredPiercers(serverLevel);
        Vec3 bossPos = this.position();
        for (OrbitalPiercerEntity pillar : anchors) {
            double bx = pillar.getX() - bossPos.x;
            double bz = pillar.getZ() - bossPos.z;
            double len = Math.hypot(bx, bz);
            if (len < 0.05D) {
                continue;
            }
            double baseAngle = Math.atan2(bz, bx);
            double py = pillar.getY() + 0.22D;
            // 扇区网格：半径 1.8 ~ 9.5，角度 -24° ~ +24°
            for (double dist = SHADOW_GUIDE_MIN_DISTANCE; dist <= SHADOW_GUIDE_MAX_DISTANCE; dist += 1.925D) {
                for (int deg = -24; deg <= 24; deg += 12) {
                    double angle = baseAngle + Math.toRadians(deg);
                    double sx = pillar.getX() + Math.cos(angle) * dist;
                    double sz = pillar.getZ() + Math.sin(angle) * dist;
                    VfxNetwork.forceParticles(serverLevel,
                            TechParticleOptions.glow(0x5CE6E0, 0xF4FFD6, 0.28F, 0.05F, 12, -0.008F),
                            sx, py, sz, 1, 0.06D, 0.04D, 0.06D, 0.01D);
                }
            }
            // 两条 ±24° 扇区边缘高亮指引线（END_ROD）
            for (int sign : new int[]{-1, 1}) {
                double edgeAngle = baseAngle + Math.toRadians(sign * SHADOW_GUIDE_HALF_ANGLE_DEGREES);
                for (double dist = SHADOW_GUIDE_MIN_DISTANCE; dist <= SHADOW_GUIDE_MAX_DISTANCE; dist += 2.3D) {
                    VfxNetwork.forceParticles(serverLevel, ParticleTypes.END_ROD,
                            pillar.getX() + Math.cos(edgeAngle) * dist, py + 0.15D,
                            pillar.getZ() + Math.sin(edgeAngle) * dist,
                            1, 0.02D, 0.02D, 0.02D, 0.0D);
                }
            }
        }
    }

    /** 结算全向大招：判定 36 格内目标是否受锚定穿甲柱掩体保护，最后崩碎所有参与掩护的穿甲柱（绝不破坏方块）。 */
    private void resolveOrbitalNova(ServerLevel serverLevel) {
        List<OrbitalPiercerEntity> anchors = this.findNearbyAnchoredPiercers(serverLevel);
        this.onOrbitalNovaDetonate(serverLevel);

        Vec3 bossPos = this.position();
        AABB blastBox = new AABB(
                bossPos.x - NOVA_DAMAGE_RADIUS, bossPos.y - 16.0D, bossPos.z - NOVA_DAMAGE_RADIUS,
                bossPos.x + NOVA_DAMAGE_RADIUS, bossPos.y + 20.0D, bossPos.z + NOVA_DAMAGE_RADIUS);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, blastBox, target -> {
            if (target == this || !target.isAlive() || target instanceof AbstractBossEntity) {
                return false;
            }
            if (target.getTags().contains(SUMMON_TAG)) {
                return false;
            }
            if (target instanceof Player player && (player.isSpectator() || player.isCreative())) {
                return false;
            }
            return Math.hypot(target.getX() - bossPos.x, target.getZ() - bossPos.z) <= NOVA_DAMAGE_RADIUS;
        });

        float novaDamage = this.getOrbitalNovaDamage();
        DamageSource novaSource = serverLevel.damageSources().indirectMagic(this, this);
        for (LivingEntity victim : targets) {
            OrbitalPiercerEntity shield = findProtectingPiercer(bossPos, victim.position(), anchors);
            if (shield != null) {
                // 受掩体完美保护：0 伤害 + 格挡音效 + 柱子正面火星
                serverLevel.playSound(null, victim.getX(), victim.getY() + 1.0D, victim.getZ(),
                        SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.5F, 0.95F);
                Vec3 toBoss = bossPos.subtract(shield.position());
                Vec3 horiz = new Vec3(toBoss.x, 0.0D, toBoss.z);
                Vec3 frontOffset = horiz.lengthSqr() > 1.0E-4D ? horiz.normalize().scale(0.8D) : Vec3.ZERO;
                VfxNetwork.forceParticles(serverLevel,
                        TechParticleOptions.spark(0x5CE6E0, 0xFFF4D2, 0.30F, 0.05F, 18, 0.03F),
                        shield.getX() + frontOffset.x, shield.getY() + 1.6D, shield.getZ() + frontOffset.z,
                        22, 0.4D, 0.8D, 0.4D, 0.22D);
                if (victim instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.northstar_planet_addon.boss.orbital_nova_blocked")
                                    .withStyle(ChatFormatting.AQUA), true);
                }
            } else {
                // 暴露区：承受高额穿透伤害 + 强击退 + 子类附加效果
                victim.hurt(novaSource, novaDamage);
                Vec3 pushDir = new Vec3(victim.getX() - bossPos.x, 0.0D, victim.getZ() - bossPos.z);
                Vec3 norm = pushDir.lengthSqr() > 1.0E-4D ? pushDir.normalize() : new Vec3(1.0D, 0.0D, 0.0D);
                victim.push(norm.x * 1.6D, 0.65D, norm.z * 1.6D);
                victim.hurtMarked = true;
                this.onOrbitalNovaHit(serverLevel, victim);
            }
        }

        // 结算完毕：范围内所有锚定穿甲柱在扛完大招后当场崩碎退场
        for (OrbitalPiercerEntity anchor : anchors) {
            anchor.shatterByBossNova();
        }
        this.boundPiercerUuid = null;
    }

    @Nullable
    private static OrbitalPiercerEntity findProtectingPiercer(Vec3 bossPos, Vec3 targetPos,
                                                            Collection<OrbitalPiercerEntity> anchors) {
        for (OrbitalPiercerEntity anchor : anchors) {
            if (anchor != null && anchor.isAlive() && anchor.isAnchored()
                    && isProtectedByPillarPos(bossPos, targetPos, anchor.position())) {
                return anchor;
            }
        }
        return null;
    }

    /** 恢复态默认脚下提示光环，子类可在 {@link #tickRecoveringState()} 中补充专属特效。 */
    protected void emitRecoveryAuraFx(ServerLevel serverLevel) {
        SkillFx.ring(serverLevel,
                TechParticleOptions.glow(0xD8FF4A, 0x5CE6E0, 0.30F, 0.06F, 14, -0.015F),
                this.getX(), this.getY() + 0.25D, this.getZ(),
                Math.max(2.6D, this.getBbWidth() * 0.65D), 16, 0.04D);
    }

    protected void broadcastActionBar(ServerLevel serverLevel, Component message, double radius) {
        double r2 = radius * radius;
        for (ServerPlayer player : serverLevel.getPlayers(p -> p.isAlive() && p.distanceToSqr(this) <= r2)) {
            player.displayClientMessage(message, true);
        }
    }

    // ------------------------------------------------------------------ 轨道循环子类钩子
    /** 每 tick 常规清理（动作倒计时、活跃酸池/弹幕等），在任何轨道态与硬直期间均会执行。 */
    protected void tickOrbitalHousekeeping() {
    }

    protected void onEnterCombatState() {
    }

    protected void onEnterRecoveringState() {
    }

    /** RECOVERING 态每 tick 逻辑（飞行 Boss 降落悬停，地面 Boss 停步开炉）。 */
    protected void tickRecoveringState() {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, this.isNoGravity() ? 0.0D : Math.min(this.getDeltaMovement().y, 0.0D), 0.0D);
    }

    /** VULNERABLE 态硬直结束后的每 tick 逻辑（默认停步/低空缓动，不出重招）。 */
    protected void tickVulnerableState() {
        this.getNavigation().stop();
        this.setDeltaMovement(this.getDeltaMovement().scale(0.8D));
    }

    protected void onOrbitalInterrupted(@Nullable OrbitalPiercerEntity piercer, boolean byOrbitalPiercer) {
    }

    protected void onEnterNovaCastState() {
    }

    /** NOVA_CAST 蓄力期每 tick 逻辑（默认原地悬停/驻足）。 */
    protected void tickNovaCastState() {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, this.isNoGravity() ? 0.0D : Math.min(this.getDeltaMovement().y, 0.0D), 0.0D);
    }

    /** 本 Boss 全向大招穿透伤害值（默认读配置 24.0F）。 */
    protected float getOrbitalNovaDamage() {
        return (float) (double) PhosphorosConfig.ORBITAL_DEFAULT_NOVA_DAMAGE.get();
    }

    /** 全向大招爆发瞬间的 Boss 专属特效与音效。 */
    protected void onOrbitalNovaDetonate(ServerLevel serverLevel) {
        VfxNetwork.shockwave(serverLevel, this.getX(), this.getY() + 0.25D, this.getZ(),
                1.5F, (float) NOVA_DAMAGE_RADIUS, 2.8F, 26,
                0xC8D93B, 0xFFF4D2, 0.95F, 56.0F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 4.0F, 0.55F);
    }

    /** 全向大招命中未受掩体保护目标时的额外效果（如酸蚀、点燃）。 */
    protected void onOrbitalNovaHit(ServerLevel serverLevel, LivingEntity victim) {
    }

    // ================================================================== 调试
    public DamageTrace getLastTrace() {
        return this.lastTrace;
    }

    public void setLastTrace(DamageTrace trace) {
        this.lastTrace = trace;
    }

    /** 让 {@code /phosphoros debug boss} 输出可读状态。 */
    public String debugLines() {
        StringBuilder builder = new StringBuilder();
        builder.append("phase=").append(this.getPhase())
                .append(" hp=").append(String.format("%.1f/%.1f", this.getHealth(), this.getMaxHealth()))
                .append(" plates=").append(String.format("%.1f", this.getTotalPlateHp()))
                .append("/").append(String.format("%.1f", this.getPlateCount() * this.plateMaxHpEach))
                .append(" window=").append(this.windowTicks)
                .append(" overload=").append(String.format("%.1f%%", 100.0D * this.overloadProgress
                        / Math.max(1.0D, PhosphorosConfig.OVERLOAD_POINTS.get())))
                .append(" overloadTicks=").append(this.overloadTicks)
                .append(" transition=").append(this.transitionTicks);
        if (this.usesOrbitalCycle()) {
            builder.append(" orbital=").append(this.orbitalCycleState)
                    .append("(").append(this.orbitalStateTicks).append(")")
                    .append(" recDmg=").append(String.format("%.1f", this.recoveryDamageAccumulated));
        }
        DamageTrace trace = this.lastTrace;
        builder.append(" last=").append(trace.kind()).append("/").append(trace.note())
                .append(" raw=").append(String.format("%.2f", trace.raw()))
                .append(" core=").append(String.format("%.2f", trace.core()));
        return builder.toString();
    }

}
