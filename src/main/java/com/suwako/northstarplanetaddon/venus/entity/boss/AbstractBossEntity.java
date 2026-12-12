package com.suwako.northstarplanetaddon.venus.entity.boss;

import com.suwako.northstarplanetaddon.venus.fx.SkillFx;
import com.suwako.northstarplanetaddon.venus.combat.AntiCheeseHandler;
import com.suwako.northstarplanetaddon.venus.combat.DamageKind;
import com.suwako.northstarplanetaddon.venus.combat.DamageTrace;
import com.suwako.northstarplanetaddon.venus.combat.WeakPoint;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.item.BallisticCalibratorItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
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
    /** 硬直剩余 tick —— 期间不能移动、不能出招（墨丘利撞墙 / 撞钨锚钉）。 */
    private static final EntityDataAccessor<Integer> DATA_STUN =
            SynchedEntityData.defineId(AbstractBossEntity.class, EntityDataSerializers.INT);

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
    private DamageTrace lastTrace = DamageTrace.none();

    protected AbstractBossEntity(EntityType<? extends AbstractBossEntity> type, Level level,
                                 int plateCount, float plateHpEach, BossEvent.BossBarColor barColor) {
        super(type, level);
        this.plateMaxHpEach = plateHpEach;
        this.plateHp = new float[Math.max(0, plateCount)];
        Arrays.fill(this.plateHp, plateHpEach);
        this.bossEvent = new ServerBossEvent(this.getDisplayName(), barColor, BossEvent.BossBarOverlay.PROGRESS);
        this.bossEvent.setDarkenScreen(true);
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
    }

    // ================================================================== tick
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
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
        this.entityData.set(DATA_WINDOW, this.windowTicks > 0);
        this.entityData.set(DATA_OVERLOAD, this.overloadTicks);
        this.entityData.set(DATA_EXPOSED, this.exposedTicks);
        this.entityData.set(DATA_STUN, this.stunTicks);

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
        super.customServerAiStep();
        this.emitWeakPointMarkers();
        this.emitWindowMarkers();
        if (this.transitionTicks > 0) {
            this.getNavigation().stop();
            return;
        }
        if (this.stunTicks > 0) {
            // 硬直：站着不动、不出招。这是墨丘利撞墙 / 撞钨锚钉之后唯一的输出窗口，
            // 所以必须真的停住 —— 不能只靠 AI 目标的 MOVE 标志，否则惯性会把他推出去。
            this.getNavigation().stop();
            net.minecraft.world.phys.Vec3 motion = this.getDeltaMovement();
            this.setDeltaMovement(0.0D, Math.min(motion.y, 0.0D), 0.0D);
            return;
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

    /** 阶段切换：默认进入 1.5s 无敌演出并开窗。 */
    protected void onPhaseChanged(int from, int to) {
        this.transitionTicks = 30;
        this.openWindow(to == 3 ? 200 : 100);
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
            this.bossEvent.setProgress(Math.max(0.0F, this.getHealth() / this.getMaxHealth()));
            this.bossEvent.setName(this.getDisplayName());
            this.bossEvent.setVisible(this.isAlive());
            for (ServerPlayer player : serverLevel.getPlayers(p -> p.distanceToSqr(this) < 64.0D * 64.0D)) {
                this.bossEvent.addPlayer(player);
            }
            for (ServerPlayer player : List.copyOf(this.bossEvent.getPlayers())) {
                if (player.distanceToSqr(this) >= 64.0D * 64.0D || player.isRemoved()) {
                    this.bossEvent.removePlayer(player);
                }
            }
        }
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
        super.remove(reason);
    }

    // ================================================================== 反逃课
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // /kill 走 LivingEntity#kill() = hurt(genericKill, MAX_VALUE)：处决类伤害必须始终生效，
        // 阶段转换的无敌窗口也不能拦（AntiCheeseHandler 的注释同样写明「管理员权限本就该能杀」）。
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return false;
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
        DamageTrace trace = this.lastTrace;
        builder.append(" last=").append(trace.kind()).append("/").append(trace.note())
                .append(" raw=").append(String.format("%.2f", trace.raw()))
                .append(" core=").append(String.format("%.2f", trace.core()));
        return builder.toString();
    }

}
