package com.suwako.northstarplanetaddon.mercury.boss;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * 一个技能 = 一个 Goal（水星 Boss 设计案 3.4 / 4.5 节：「每个技能一个 Goal，用冷却字段控制」）。
 *
 * <p>生命周期被压成三段，子类只实现三段钩子：</p>
 * <ol>
 *   <li><b>前摇</b> {@link #windupTicks()}：{@link #onWindup} 每 tick 调一次（画预警线、播前摇音效）；</li>
 *   <li><b>命中</b>：{@link #cast} 在前摇结束时调一次，技能冷却从这里开始计；</li>
 *   <li><b>持续</b> {@link #castDurationTicks()}：{@link #onCastTick} 每 tick 调一次（冲刺位移、光环跳伤害）。</li>
 * </ol>
 *
 * <p>目标在 {@link #canUse()} 时锁定（不会打到一半换人），前摇期间停止寻路 —— 水星 Boss 的难度
 * 来自「可输出窗口短」，而不是「动作看不清」，所以前摇必须站定。</p>
 */
public abstract class SkillGoal extends Goal {

    protected final MercuryBossEntity boss;
    private final String skillId;
    private final int cooldown;
    private final int windup;
    private final int castDuration;

    private int windupTicksRun;
    private int castTicksRun;
    private boolean castFired;
    private LivingEntity target;

    protected SkillGoal(MercuryBossEntity boss, String skillId, int cooldown, int windup, int castDuration) {
        this.boss = boss;
        this.skillId = skillId;
        this.cooldown = cooldown;
        this.windup = windup;
        this.castDuration = Math.max(0, castDuration);
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    // ------------------------------------------------------------------ 子类钩子
    /** 距离 / 阶段 / 形态等额外触发条件。 */
    protected abstract boolean canStart(LivingEntity target);

    /** 前摇每 tick 一次；{@code elapsed} 从 1 开始。 */
    protected void onWindup(LivingEntity target, int elapsed) {
    }

    /** 前摇结束的一刻：真正出手。 */
    protected abstract void cast(LivingEntity target);

    /** 出手后的持续阶段每 tick 一次；{@code elapsed} 从 1 开始。 */
    protected void onCastTick(LivingEntity target, int elapsed) {
    }

    /** Goal 结束（自然结束或被更高优先级抢占）。 */
    protected void onStop() {
    }

    /** 冷却可以按阶段动态变化（墨丘利 P2 冲刺冷却 −1 秒）。 */
    protected int cooldownTicks() {
        return this.cooldown;
    }

    protected int windupTicks() {
        return this.windup;
    }

    protected int castDurationTicks() {
        return this.castDuration;
    }

    // ------------------------------------------------------------------ Goal 生命周期
    @Override
    public final boolean canUse() {
        if (this.boss.isStunned() || !this.boss.isSkillReady(this.skillId)) {
            return false;
        }
        LivingEntity candidate = this.boss.getTarget();
        if (candidate == null || !candidate.isAlive() || candidate.isSpectator()) {
            return false;
        }
        if (!this.canStart(candidate)) {
            return false;
        }
        this.target = candidate;
        return true;
    }

    @Override
    public void start() {
        this.windupTicksRun = 0;
        this.castTicksRun = 0;
        this.castFired = false;
        if (this.windupTicks() <= 0) {
            this.fireCast();
        }
    }

    @Override
    public final boolean canContinueToUse() {
        if (this.target == null || !this.target.isAlive() || this.boss.isStunned()) {
            return false;
        }
        // 换形态 / 外部强制中断：技能必须在当 tick 结束，不能「夜面把昼面的陨石雨放完」。
        if (this.boss.areSkillsInterrupted()) {
            return false;
        }
        return this.windupTicksRun < this.windupTicks() || this.castTicksRun < this.castDurationTicks();
    }

    @Override
    public void tick() {
        if (this.target == null) {
            return;
        }
        if (this.windupTicksRun < this.windupTicks()) {
            this.windupTicksRun++;
            this.boss.getNavigation().stop();
            this.boss.faceTarget(this.target);
            this.onWindup(this.target, this.windupTicksRun);
            if (this.windupTicksRun >= this.windupTicks()) {
                this.fireCast();
            }
            return;
        }
        if (this.castTicksRun < this.castDurationTicks()) {
            this.castTicksRun++;
            this.onCastTick(this.target, this.castTicksRun);
        }
    }

    private void fireCast() {
        if (this.castFired || this.target == null) {
            return;
        }
        this.castFired = true;
        this.cast(this.target);
        this.boss.setSkillCooldown(this.skillId, this.cooldownTicks());
    }

    @Override
    public void stop() {
        this.onStop();
        this.target = null;
        this.windupTicksRun = 0;
        this.castTicksRun = 0;
        this.castFired = false;
    }

    public String skillId() {
        return this.skillId;
    }
}
