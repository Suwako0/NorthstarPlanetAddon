package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 水星 Boss 基类 —— 在 {@link AbstractBossEntity} 的护甲板 / 窗口体系之上补三件水星专属的东西：
 *
 * <ol>
 *   <li><b>破防 / 硬直</b>：状态本身住在 {@code AbstractBossEntity}（伤害管线要读它），这里只提供
 *       「撞墙硬直 + 破防同一时刻」这类组合调用；</li>
 *   <li><b>技能冷却表</b>：每个技能一个冷却键，{@code Goal} 只问 {@link #isSkillReady(String)}，
 *       不把 if-else 状态机塞进 {@code tick()}；</li>
 *   <li><b>场地与昼夜</b>：晨昏线竞技场的中心 / 半径、以及「昼夜交替前后 10 秒变慢」这条水星环境规则。</li>
 * </ol>
 *
 * <p>昼夜判定按 100 tick 校准一次，用来挡 {@code /time set day} 刷窗口（设计案 4.8 节）；
 * 过渡期（{@code twilightTicks}）移速 −60%、攻击加虚弱，收益低于破防但窗口很长。</p>
 *
 * <p><b>贴图 / 模型</b>：本类与它的子类目前只有线框占位渲染器（{@code PlaceholderBossRenderer}），
 * 真正的 GeckoLib geo / animation / png 在参考图完成后再补，见 {@code docs/MERCURY-BOSS-ART-PROMPTS.md}。</p>
 */
public abstract class MercuryBossEntity extends AbstractBossEntity {

    /** 昼夜交替过渡时长（设计案 3.5 节：日出 / 日落前后各 10 秒）。 */
    public static final int TWILIGHT_TICKS = 200;

    /** 昼夜校准间隔：每 5 秒读一次世界时间，防 /time 刷破防窗口。 */
    private static final int DAYLIGHT_POLL_INTERVAL = 100;

    /** 技能冷却剩余 tick，键 = 技能 id。 */
    private final Map<String, Integer> skillCooldowns = new HashMap<>();

    /** 晨昏线竞技场中心；null 表示「没有绑定场地」，所有场地约束自动失效。 */
    @Nullable
    private Vec3 arenaCenter;

    private double arenaRadius;

    /** 昼夜交替剩余 tick（>0 表示正处在日出 / 日落过渡窗口）。 */
    private int twilightTicks;

    /** 上次校准到的昼夜状态：1 白天 / 0 夜晚 / -1 尚未校准。 */
    private int lastDaylightFlag = -1;

    /** 进入过渡期前的移动速度基准，用来还原。 */
    private double baseMoveSpeed = -1.0D;

    protected MercuryBossEntity(EntityType<? extends MercuryBossEntity> type, Level level,
                                int plateCount, float plateHpEach, BossEvent.BossBarColor barColor) {
        super(type, level, plateCount, plateHpEach, barColor);
        this.setPersistenceRequired();
    }

    // ================================================================== 冷却表
    public boolean isSkillReady(String id) {
        return this.skillCooldowns.getOrDefault(id, 0) <= 0;
    }

    public void setSkillCooldown(String id, int ticks) {
        this.skillCooldowns.put(id, Math.max(0, ticks));
    }

    public int getSkillCooldown(String id) {
        return this.skillCooldowns.getOrDefault(id, 0);
    }

    /** 每 tick 递减一次；子类在 {@code tickBossAi()} 的第一行调用。 */
    protected void tickSkillCooldowns() {
        if (this.skillCooldowns.isEmpty()) {
            return;
        }
        this.skillCooldowns.replaceAll((id, ticks) -> Math.max(0, ticks - 1));
    }

    // ================================================================== 场地
    /** 绑定一块圆形竞技场（中心 + 半径），用于脱困传送与脱战判定。 */
    public void setArena(Vec3 center, double radius) {
        this.arenaCenter = center;
        this.arenaRadius = radius;
    }

    @Nullable
    public Vec3 getArenaCenter() {
        return this.arenaCenter;
    }

    public boolean hasArena() {
        return this.arenaCenter != null && this.arenaRadius > 0.0D;
    }

    public boolean isInsideArena(Vec3 position) {
        return !this.hasArena() || position.distanceTo(this.arenaCenter) <= this.arenaRadius;
    }

    /** 卡住 / 脱困：传送回场地中心，保留阶段与血量。 */
    public void returnToArenaCenter() {
        if (this.arenaCenter == null) {
            return;
        }
        this.getNavigation().stop();
        this.teleportTo(this.arenaCenter.x, this.arenaCenter.y, this.arenaCenter.z);
        this.setDeltaMovement(Vec3.ZERO);
    }

    // ================================================================== 昼夜
    /**
     * 每 {@value #DAYLIGHT_POLL_INTERVAL} tick 读一次世界时间。
     *
     * @return true 表示这一次校准发现了昼夜切换（调用方据此进入过渡期）
     */
    protected boolean pollDaylightChange() {
        if (this.tickCount % DAYLIGHT_POLL_INTERVAL != 0) {
            return false;
        }
        return this.forceDaylightPoll();
    }

    /** 立即校准一次（召唤入场时用）。 */
    protected boolean forceDaylightPoll() {
        boolean day = this.level().isDay();
        int flag = day ? 1 : 0;
        int previous = this.lastDaylightFlag;
        this.lastDaylightFlag = flag;
        return previous != -1 && previous != flag;
    }

    public boolean isDaylight() {
        return this.lastDaylightFlag != 0;
    }

    /** 进入昼夜过渡期：移速 −60%、攻击加虚弱（攻速手感近似）。 */
    public void startTwilight() {
        this.twilightTicks = TWILIGHT_TICKS;
    }

    public boolean isTwilight() {
        return this.twilightTicks > 0;
    }

    public int getTwilightTicks() {
        return this.twilightTicks;
    }

    /** 过渡期的移动速度 / 虚弱维护，子类在 {@code tickBossAi()} 里调用。 */
    protected void tickTwilight() {        if (this.twilightTicks > 0) {
            this.twilightTicks--;
            this.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.WEAKNESS, 40, 0, false, false));
        }
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (this.baseMoveSpeed <= 0.0D) {
            this.baseMoveSpeed = speed.getBaseValue();
        }
        double target = this.isTwilight() ? this.baseMoveSpeed * 0.4D : this.baseMoveSpeed;
        if (Math.abs(speed.getBaseValue() - target) > 1.0E-5D) {
            speed.setBaseValue(target);
        }
    }

    /**
     * 永久改移动速度基准（阶段加成用：墨丘利 P3 移速 +10%）。
     *
     * <p>必须走这里而不是直接改属性 —— 过渡期结束后 {@link #tickTwilight()} 会把速度还原成
     * 它记录的基准值，直接改属性会在下一次过渡结束时被抹掉。</p>
     */
    protected void buffBaseMoveSpeed(double factor) {
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (this.baseMoveSpeed <= 0.0D) {
            this.baseMoveSpeed = speed.getBaseValue();
        }
        this.baseMoveSpeed *= factor;
        if (!this.isTwilight()) {
            speed.setBaseValue(this.baseMoveSpeed);
        }
    }

    // ================================================================== 反逃课
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // 设计案 3.1：免疫火焰、摔落、窒息、太阳风暴（火焰走 EntityType#fireImmune，
        // 太阳风暴走 SolarStormImmune 接口，这里补摔落与窒息）。
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    /** 目标丢失计时：160 tick（8 秒）没有目标就回满血、清状态、重置场地。 */
    protected void tickLeash() {
        LivingEntity target = this.getTarget();
        boolean hasTarget = target != null && target.isAlive()
                && target.distanceTo(this) <= this.getAttributeValue(Attributes.FOLLOW_RANGE) + 8.0D;
        if (hasTarget) {
            this.leashTicks = 0;
            return;
        }
        if (++this.leashTicks >= 160) {
            this.leashTicks = 0;
            this.resetEncounter();
        }
    }

    private int leashTicks;

    /** 脱战重置：血回满、清负面、清分身（子类覆盖）。 */
    protected void resetEncounter() {
        this.setHealth(this.getMaxHealth());
        this.removeAllEffects();
        this.setTarget(null);
        this.returnToArenaCenter();
        this.clearSummons();
    }

    /** 清理召唤物（分身 / 残影 / 陨石落点）的钩子。 */
    protected void clearSummons() {
    }

    // ================================================================== 存档
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.arenaCenter != null) {
            tag.putDouble("MercuryArenaX", this.arenaCenter.x);
            tag.putDouble("MercuryArenaY", this.arenaCenter.y);
            tag.putDouble("MercuryArenaZ", this.arenaCenter.z);
            tag.putDouble("MercuryArenaRadius", this.arenaRadius);
        }
        tag.putInt("MercuryTwilight", this.twilightTicks);
        tag.putInt("MercuryDaylight", this.lastDaylightFlag);
        CompoundTag cooldowns = new CompoundTag();
        this.skillCooldowns.forEach(cooldowns::putInt);
        tag.put("MercurySkillCooldowns", cooldowns);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("MercuryArenaRadius")) {
            this.arenaCenter = new Vec3(tag.getDouble("MercuryArenaX"), tag.getDouble("MercuryArenaY"),
                    tag.getDouble("MercuryArenaZ"));
            this.arenaRadius = tag.getDouble("MercuryArenaRadius");
        }
        this.twilightTicks = tag.getInt("MercuryTwilight");
        this.lastDaylightFlag = tag.contains("MercuryDaylight") ? tag.getInt("MercuryDaylight") : -1;
        CompoundTag cooldowns = tag.getCompound("MercurySkillCooldowns");
        for (String key : cooldowns.getAllKeys()) {
            this.skillCooldowns.put(key, cooldowns.getInt(key));
        }
    }

    // ================================================================== 工具
    /** 把目标转成玩家（水星 Boss 只打玩家：怪群会被 Boss 的 AOE 直接清掉，反而干扰判定）。 */
    @Nullable
    protected Player targetPlayer() {
        return this.getTarget() instanceof Player player ? player : null;
    }

    /**
     * 用「技能伤害」打一名玩家：伤害类型挂在 {@code boss_mechanic} 标签上，因此仍会经过
     * {@code BossDamagePipeline} 的护甲 / 破防结算，环境伤害式的绕过不会发生。
     */
    protected void hurtWithSkill(Player player, float amount) {
        if (player == null || player.isCreative() || player.isSpectator()) {
            return;
        }
        player.hurt(com.suwako.northstarplanetaddon.mercury.registry.MNADamageTypes
                .source(this.level(), com.suwako.northstarplanetaddon.mercury.registry.MNADamageTypes.BOSS_SKILL, this), amount);
    }

    /** 面向目标（水平）。 */
    protected void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (net.minecraft.util.Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    /** 半径内所有存活玩家（排除创造 / 旁观）。 */
    protected java.util.List<Player> nearbyPlayers(double radius) {
        return this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(radius),
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator());
    }

    /** 玩家 UUID 的稳定字符串，给分身 / 窃取这类需要归属的机制用。 */
    protected static String describe(@Nullable UUID id) {
        return id == null ? "-" : id.toString();
    }
}
