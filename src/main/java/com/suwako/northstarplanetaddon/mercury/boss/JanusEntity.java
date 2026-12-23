package com.suwako.northstarplanetaddon.mercury.boss;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.mercury.registry.MNASounds;
import com.suwako.northstarplanetaddon.mercury.world.SolarStormManager;
import com.suwako.northstarplanetaddon.mercury.world.SunbathManager;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import com.suwako.northstarplanetaddon.BossActionController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 雅努斯 Janus —— 水星主 Boss，罗马门神 / 双面神（设计案第 4 章）。
 *
 * <p>「两张脸分别朝向白昼与黑夜」：白天是熔金色的昼面（护甲 12、日冕光环 / 太阳风暴 / 陨石雨），
 * 夜晚是暗紫色的夜面（护甲 10、冻结领域 / 冰刺 / 视野剥夺）。血量共用一条，形态随世界时间切换，
 * 切换时 1.5 秒无敌并清空自身负面状态。</p>
 *
 * <h2>破防 = 温度错配</h2>
 * 这是全案最「水星」的一处：热梯度 2.0 的星球上，<b>温度本身就是武器</b>。
 * <ul>
 *   <li>昼面（火）周围 5 格出现冷源（冰 / 液氧冷却弹打出的液氧霜 / 北极星液态氧）→ 破防 15 秒；</li>
 *   <li>夜面（冰）周围 5 格出现热源（岩浆 / 被点着的钨加热板）→ 破防 15 秒；</li>
 *   <li>昼夜交替前后各 15 秒 → 自然窗口破防（不用道具也能打，但要等）。</li>
 * </ul>
 *
 * <p>破防期间护甲归零、受伤 ×1.5（管线处理）、击退抗性 1.0 → 0.3（{@link #knockback} 手动实现）。</p>
 */
public class JanusEntity extends MercuryBossEntity implements GeoEntity, BossActionController.Timed {

    // ------------------------------------------------------------------ 动画（GeckoLib）
    private static final RawAnimation ANIM_MARCH = RawAnimation.begin().thenLoop("glide");
    private static final RawAnimation ANIM_NOCTURNE = RawAnimation.begin().thenLoop("nocturne");
    private static final RawAnimation ANIM_EXPOSED = RawAnimation.begin().thenLoop("exposed");
    private static final RawAnimation ANIM_STORM = RawAnimation.begin().then("solar_storm", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_FORM_SWITCH =
            RawAnimation.begin().then("form_switch", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_CORONA =
            RawAnimation.begin().then("corona", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_METEOR =
            RawAnimation.begin().then("meteor", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_FREEZE =
            RawAnimation.begin().then("freeze_field", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_ICE_SPIKE =
            RawAnimation.begin().then("ice_spike", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_BLINK =
            RawAnimation.begin().then("blink", Animation.LoopType.PLAY_ONCE);
    private static final RawAnimation ANIM_DEATH =
            RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);

    /** 雅努斯冰火双面配色：昼形态烈焰熔金 / 夜形态极寒霜雪。 */
    public static final int COLOR_SOLAR_CORE = 0xFFF3C4;
    public static final int COLOR_SOLAR_GOLD = 0xFFB830;
    public static final int COLOR_SOLAR_FLAME = 0xFF5A18;
    public static final int COLOR_SOLAR_CRIMSON = 0xD92814;
    public static final int COLOR_FROST_WHITE = 0xFAEFFF;
    public static final int COLOR_FROST_CYAN = 0xC998FF;
    public static final int COLOR_FROST_BLUE = 0x9953FF;
    public static final int COLOR_FROST_INDIGO = 0x523697;

    public static final int ACTION_NONE = 0;
    public static final int ACTION_FORM_SWITCH = 1;
    public static final int ACTION_CORONA = 2;
    public static final int ACTION_METEOR = 3;
    public static final int ACTION_FREEZE = 4;
    public static final int ACTION_ICE_SPIKE = 5;
    public static final int ACTION_BLINK = 6;
    public static final int ACTION_STORM = 7;
    public static final int ACTION_AWAKEN = 8;
    public static final int ACTION_SHADOW = 9;
    private static final RawAnimation ANIM_SHADOW = RawAnimation.begin().thenPlay("shadow_call");

    private static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(JanusEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
    private static final EntityDataAccessor<Long> ACTION_START =
            SynchedEntityData.defineId(JanusEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> ACTION_LENGTH =
            SynchedEntityData.defineId(JanusEntity.class, EntityDataSerializers.INT);

    @Override
    public long actionStart() {
        return this.entityData.get(ACTION_START);
    }

    @Override
    public int actionDuration() {
        return getAction() == ACTION_NONE ? 0 : this.entityData.get(ACTION_LENGTH);
    }

    private static final RawAnimation ANIM_AWAKEN = RawAnimation.begin().thenPlay("awaken");

    /** 破防时长：15 秒（设计案 2.3 节）。 */
    public static final int EXPOSED_TICKS = 300;

    /** 形态转换的 1.5 秒无敌演出。 */
    private static final int FORM_SWITCH_TICKS = 30;

    private static final double DAY_ARMOR = 12.0D;
    private static final double NIGHT_ARMOR = 10.0D;

    /** 昼夜自然的破防窗口：交替点前后各 15 秒。 */
    private static final long NATURAL_WINDOW_TICKS = 300L;

    /**
     * 原版冷 / 热源能换来的破防时长：3 秒（WP-4.2 反逃课）。
     *
     * <p>冰、岩浆、营火是随手可放且无限量的，如果它们也给满 15 秒，雅努斯的「温度错配」就退化成
     * 「背包里带两块冰」。只有本模组的液氧霜 / 北极星液态氧 / 点燃的钨加热板才给完整
     * {@link #EXPOSED_TICKS}。</p>
     */
    private static final int VANILLA_EXPOSE_TICKS = 60;

    /** 温度源触发的内置冷却：25 秒（冷 / 热两侧各一份）。 */
    private static final int SAME_SOURCE_COOLDOWN_TICKS = 500;

    private static final EntityDataAccessor<Boolean> DATA_DAY_FORM =
            SynchedEntityData.defineId(JanusEntity.class, EntityDataSerializers.BOOLEAN);

    private boolean dayForm = true;
    private int formSwitchTicks;

    /** 上一次由「冷源 / 热源」触发的破防时刻（gameTime），配合内置冷却用。 */
    private long lastColdBreakTick = Long.MIN_VALUE;
    private long lastHeatBreakTick = Long.MIN_VALUE;

    public JanusEntity(EntityType<? extends JanusEntity> type, Level level) {
        super(type, level, 0, 0.0F, BossEvent.BossBarColor.PURPLE);
        this.xpReward = 320;
    }

    /** 设计案 4.1：480 血 / 护甲 12（昼）10（夜）/ 移速 0.25 / 击退抗性 1.0。 */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 480.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, DAY_ARMOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_DAY_FORM, true);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(ACTION_START, 0L);
        builder.define(ACTION_LENGTH, 0);
    }

    // ================================================================== GeckoLib 动画接线
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animatableCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new BossActionController<>(this, this::mainController));
    }

    /** 优先级：死亡 &gt; 一次性招式 &gt; 待机。行进时使用枪盾重步。 */
    private PlayState mainController(AnimationState<JanusEntity> state) {
        if (this.isDeadOrDying()) {
            state.getController().setAnimationSpeed(1.0D).setAnimation(ANIM_DEATH);
            return PlayState.CONTINUE;
        }
        RawAnimation action = switch (this.entityData.get(DATA_ACTION)) {
            case ACTION_AWAKEN -> ANIM_AWAKEN;
            case ACTION_FORM_SWITCH -> ANIM_FORM_SWITCH;
            case ACTION_CORONA -> ANIM_CORONA;
            case ACTION_METEOR -> ANIM_METEOR;
            case ACTION_FREEZE -> ANIM_FREEZE;
            case ACTION_ICE_SPIKE -> ANIM_ICE_SPIKE;
            case ACTION_BLINK -> ANIM_BLINK;
            case ACTION_STORM -> ANIM_STORM;
            case ACTION_SHADOW -> ANIM_SHADOW;
            default -> null;
        };
        boolean walking = walkAnimation.speed(state.getPartialTick()) > 0.04F
                || Math.hypot(getX() - xo, getZ() - zo) > 0.01;
        RawAnimation base = walking ? ANIM_MARCH : isExposedSynced() ? ANIM_EXPOSED
                : isDayFormSynced() ? ANIM_IDLE : ANIM_NOCTURNE;
        state.getController().setAnimationSpeed(1.0D).setAnimation(action != null ? action : base);
        return PlayState.CONTINUE;
    }

    /** 触发一次性动作（只走服务端，实体数据自动同步到客户端）。 */
    void playAction(int action, int ticks) {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_ACTION, action);
            this.entityData.set(ACTION_START, level().getGameTime());
            this.entityData.set(ACTION_LENGTH, ticks);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || getAction() == ACTION_NONE) return;
        long age = server.getGameTime() - actionStart();
        if (getAction() == ACTION_AWAKEN && age == 32 && isAlive()) {
            VfxNetwork.shockwave(server, getX(), getY() + 0.1, getZ(), 0.6F, 7.0F, 0.8F, 16,
                    dayForm ? COLOR_SOLAR_GOLD : COLOR_FROST_CYAN, 0xFFFFFF, 0.35F, 24);
            playSound(SoundEvents.IRON_GOLEM_STEP, 2, 0.65F);
        }
        if (age >= actionDuration()) entityData.set(DATA_ACTION, ACTION_NONE);
    }

    public void awakenAtAltar() {
        dayForm = SunbathManager.isDaytime(level());
        entityData.set(DATA_DAY_FORM, dayForm);
        playAction(ACTION_AWAKEN, 42);
        interruptSkills(42);
        if (level() instanceof ServerLevel server) {
            VfxNetwork.dualConvergence(server, getX(), getY() + 0.1, getZ(), 5, 9, 32,
                    COLOR_SOLAR_GOLD, COLOR_FROST_CYAN, 0.45F, 24);
        }
    }

    @Override
    public boolean isSkillReady(String id) {
        return getAction() == ACTION_NONE && !areSkillsInterrupted() && super.isSkillReady(id);
    }

    /** 客户端可读的当前同步动作 ID（供渲染层与骨骼特效读取）。 */
    public int getAction() {
        return this.entityData.get(DATA_ACTION);
    }

    /** 客户端可读的形态（渲染器用它决定昼/夜贴图与冰火特效）。 */
    public boolean isDayFormSynced() {
        return this.entityData.get(DATA_DAY_FORM);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new FieldGoal(this));
        this.goalSelector.addGoal(3, new BurstGoal(this));
        this.goalSelector.addGoal(4, new ShadowGoal(this));
        this.goalSelector.addGoal(5, new StormGoal(this));
        this.goalSelector.addGoal(6, new BlinkGoal(this));
        this.goalSelector.addGoal(6, new net.minecraft.world.entity.ai.goal.MoveTowardsTargetGoal(this, 0.72, 28) {
            @Override
            public boolean canUse() {
                return canApproach() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return canApproach() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 32.0F));
        // 目标选择器：没有它，SkillGoal 永远拿不到 getTarget()，六个技能一个都不会放
        this.targetSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<>(
                this, Player.class, true));
    }

    private boolean canApproach() {
        return getAction() == ACTION_NONE && !isStunned() && !areSkillsInterrupted()
                && getTarget() != null && distanceToSqr(getTarget()) > 36;
    }

    // ================================================================== 形态
    public boolean isDayForm() {
        return this.dayForm;
    }

    /** 面板 / 调试用的形态名。 */
    public String formName() {
        return this.dayForm ? "day" : "night";
    }

    private void switchForm(boolean day) {
        this.formSwitchTicks = FORM_SWITCH_TICKS;
        this.dayForm = day;
        this.entityData.set(DATA_DAY_FORM, day);
        this.removeAllEffects();
        // 中断进行中的技能：换完形态不该继续放上一面的技能（守夜面却在放日冕光环）。
        this.interruptSkills(FORM_SWITCH_TICKS);
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(), MNASounds.JANUS_SWITCH.get(), SoundSource.HOSTILE, 1.4F,
                    day ? 1.35F : 0.75F);
            // 双层音效：昼面高音 + 夜面低音
            server.playSound(null, this.blockPosition(),
                    day ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.0F, 1.0F);
            // 冰火交织形态切换爆发 + 对应元素扩散冲击波 + 火焰与雪花双粒子交汇
            VfxNetwork.dualConvergence(server, this.getX(), this.getY() + 0.15D, this.getZ(),
                    7.5F, 14.0F, FORM_SWITCH_TICKS,
                    COLOR_SOLAR_FLAME, COLOR_FROST_CYAN, 0.65F, 32.0F);
            VfxNetwork.shockwave(server, this.getX(), this.getY() + 0.12D, this.getZ(),
                    1.0F, 9.5F, 1.1F, 22,
                    day ? COLOR_SOLAR_FLAME : COLOR_FROST_CYAN,
                    day ? COLOR_SOLAR_CORE : COLOR_FROST_WHITE,
                    0.40F, 28.0F);
            double midY = this.getY() + this.getBbHeight() * 0.5D;
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.34F, 0.06F, 20, -0.015F),
                    this.getX(), midY, this.getZ(),
                    day ? 42 : 20, this.getBbWidth() * 0.65D, this.getBbHeight() * 0.45D, this.getBbWidth() * 0.65D,
                    0.12D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.32F, 0.06F, 24, 0.006F),
                    this.getX(), midY, this.getZ(),
                    day ? 20 : 42, this.getBbWidth() * 0.65D, this.getBbHeight() * 0.45D, this.getBbWidth() * 0.65D,
                    0.10D);
        }
        // 每次昼夜交替都是一次自然破防窗口
        this.expose(EXPOSED_TICKS);
        this.playAction(ACTION_FORM_SWITCH, 30);
    }

    @Override
    public boolean isDamageImmune() {
        return super.isDamageImmune() || this.formSwitchTicks > 0;
    }

    // ================================================================== tick
    @Override
    protected void tickBossAi() {
        // 入场第一件事：把形态对齐到当前世界时间（不走「切换」演出，避免一召唤就无敌 + 破防）
        if (this.tickCount == 1) {
            this.dayForm = SunbathManager.isDaytime(this.level());
            this.entityData.set(DATA_DAY_FORM, this.dayForm);
        }
        this.tickSkillCooldowns();
        this.tickLeash();
        if (this.formSwitchTicks > 0) {
            this.formSwitchTicks--;
        }

        // 每 5 秒校准一次世界时间（防 /time set day 刷窗口，设计案 4.8 节）
        if (this.tickCount % 100 == 0) {
            boolean day = SunbathManager.isDaytime(this.level());
            if (day != this.dayForm) {
                this.switchForm(day);
            }
        }

        // 温度错配 + 自然窗口，每 20 tick 判一次
        if (this.tickCount % 20 == 0 && this.formSwitchTicks == 0) {
            this.checkTemperatureExpose();
            this.checkNaturalWindow();
        }

        // 护甲档位：设计案 12（昼）/ 10（夜），破防期归零。雅努斯没有护甲板，
        // 这层原版护甲就是他唯一的常驻减伤。
        if (this.tickCount % 20 == 0) {
            var armor = this.getAttribute(Attributes.ARMOR);
            if (armor != null) {
                double base = this.dayForm ? DAY_ARMOR : NIGHT_ARMOR;
                double target = this.isExposed() ? 0.0D : base;
                if (Math.abs(armor.getBaseValue() - target) > 1.0E-4D) {
                    armor.setBaseValue(target);
                }
            }
        }

        if (this.isExposed() && this.level() instanceof ServerLevel server && this.tickCount % 6 == 0) {
            boolean flip = (this.tickCount / 6) % 2 == 0;
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.spark(0xFFFFFF, flip ? COLOR_FROST_CYAN : COLOR_SOLAR_GOLD,
                            0.22F, 0.04F, 10, 0.01F),
                    this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                    5, this.getBbWidth() * 0.5D, this.getBbHeight() * 0.35D, this.getBbWidth() * 0.5D, 0.06D);
        }
    }

    /**
     * 温度错配：昼面遇冷 / 夜面遇热 → 破防。
     *
     * <p>破防时长按来源分档（WP-4.2 反逃课）：模组的液氧霜 / 液态氧 / 点燃的钨加热板给满
     * {@link #EXPOSED_TICKS}（15 秒）；原版冰 / 岩浆 / 营火只给 {@link #VANILLA_EXPOSE_TICKS}（3 秒）。
     * <b>两类都吃 {@value #SAME_SOURCE_COOLDOWN_TICKS} tick（25 秒）的同源内置冷却</b> ——
     * 否则摆一块冰就能让 Boss 永远处在破防状态，「创造一个窗口」变成了「常驻状态」。</p>
     */
    private void checkTemperatureExpose() {
        TemperatureField.Source cold =
                TemperatureField.coldSource(this.level(), this.position(), TemperatureField.DEFAULT_RADIUS);
        TemperatureField.Source heat =
                TemperatureField.heatSource(this.level(), this.position(), TemperatureField.DEFAULT_RADIUS);
        long now = this.level().getGameTime();
        if (this.dayForm && cold != TemperatureField.Source.NONE) {
            this.applyTemperatureExpose(cold, now, true);
        } else if (!this.dayForm && heat != TemperatureField.Source.NONE) {
            this.applyTemperatureExpose(heat, now, false);
        }
    }

    /**
     * @param coldSide true = 冷源（昼面），false = 热源（夜面）；两侧各有独立的内置冷却
     */
    private void applyTemperatureExpose(TemperatureField.Source source, long now, boolean coldSide) {
        long last = coldSide ? this.lastColdBreakTick : this.lastHeatBreakTick;
        if (last != Long.MIN_VALUE && now - last < SAME_SOURCE_COOLDOWN_TICKS) {
            return;
        }
        if (coldSide) {
            this.lastColdBreakTick = now;
        } else {
            this.lastHeatBreakTick = now;
        }
        this.expose(source == TemperatureField.Source.MOD ? EXPOSED_TICKS : VANILLA_EXPOSE_TICKS);
    }

    /** 昼夜交替点前后各 15 秒：自然破防窗口（不用道具）。 */
    private void checkNaturalWindow() {
        long time = Math.floorMod(this.level().getDayTime(), 24000L);
        long nearest = Math.min(
                Math.min(circularDistance(time, 0L), circularDistance(time, 13000L)),
                circularDistance(time, 23000L));
        if (nearest <= NATURAL_WINDOW_TICKS) {
            this.expose(EXPOSED_TICKS);
        }
    }

    private static long circularDistance(long a, long b) {
        long delta = Math.floorMod(a - b, 24000L);
        return Math.min(delta, 24000L - delta);
    }

    @Override
    protected void onExposed(int ticks) {
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(), MNASounds.JANUS_CRACK.get(), SoundSource.HOSTILE, 1.2F,
                    this.dayForm ? 1.4F : 0.7F);
            server.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.8F, 0.6F);
            // 温度错配热冲击：冰火对冲共鸣 + 反向元素侵入粒子
            double midY = this.getY() + this.getBbHeight() * 0.5D;
            VfxNetwork.dualConvergence(server, this.getX(), this.getY() + 0.15D, this.getZ(),
                    5.5F, 7.5F, 22, COLOR_SOLAR_FLAME, COLOR_FROST_CYAN, 0.50F, 26.0F);
            VfxNetwork.forceParticles(server,
                    this.dayForm
                            ? TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.30F, 0.05F, 20, 0.008F)
                            : TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.30F, 0.05F, 16, -0.018F),
                    this.getX(), midY, this.getZ(),
                    28, 0.85D, 0.95D, 0.85D, 0.10D);
        }
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel server) {
            double midY = this.getY() + this.getBbHeight() * 0.5D;
            VfxNetwork.dualConvergence(server, this.getX(), this.getY() + 0.15D, this.getZ(),
                    9.5F, 18.0F, 42, COLOR_SOLAR_FLAME, COLOR_FROST_CYAN, 0.90F, 38.0F);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_CRIMSON, 0.40F, 0.06F, 28, -0.012F),
                    this.getX(), midY, this.getZ(),
                    36, 1.1D, 1.3D, 1.1D, 0.16D);
            VfxNetwork.forceParticles(server,
                    TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.36F, 0.06F, 32, 0.006F),
                    this.getX(), midY, this.getZ(),
                    36, 1.1D, 1.3D, 1.1D, 0.14D);
        }
    }

    /**
     * 破防期间击退抗性 1.0 → 0.3：常态下这套方法什么都不做（完全免疫），
     * 破防时按 0.3 系数把冲量交给物理系统，玩家终于能把他推离技能中心。
     */
    @Override
    public void knockback(double strength, double x, double z) {
        if (!this.isExposed()) {
            return;
        }
        Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(motion.x + x * strength * 0.3D, motion.y, motion.z + z * strength * 0.3D);
        this.hasImpulse = true;
    }

    // ================================================================== 存档
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("MercuryDayForm", this.dayForm);
        tag.putInt("MercuryFormSwitch", this.formSwitchTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.dayForm = !tag.contains("MercuryDayForm") || tag.getBoolean("MercuryDayForm");
        this.formSwitchTicks = tag.getInt("MercuryFormSwitch");
        // 同步位必须跟着读档后的形态一起复位：客户端的渲染器只认 DATA_DAY_FORM，
        // 漏这一行的话重进世界后「模型是昼面、判定是夜面」。
        this.entityData.set(DATA_DAY_FORM, this.dayForm);
    }

    // ================================================================== 音效
    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return MNASounds.JANUS_APPEAR.get();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return MNASounds.JANUS_CRACK.get();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return MNASounds.JANUS_DEATH.get();
    }

    // Vanilla normally skips every other goal tick. These windups are authored at 20 Hz.
    private abstract static class JanusSkill extends SkillGoal {
        JanusSkill(JanusEntity boss, String id, int cooldown, int windup, int duration) {
            super(boss, id, cooldown, windup, duration);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    // ================================================================== 技能：范围场
    /**
     * 范围场（昼面「日冕光环」/ 夜面「冻结领域」）。
     *
     * <p>昼面：半径 6、每 2 秒 6 点，持续 8 秒；
     * 夜面：半径 8、缓慢 IV（8 秒），每 3 秒 2 点。</p>
     */
    private static final class FieldGoal extends JanusSkill {

        private final JanusEntity janus;

        FieldGoal(JanusEntity boss) {
            super(boss, "field", 400, 20, 160);
            this.janus = boss;
        }

        @Override
        protected int cooldownTicks() {
            return this.janus.isDayForm() ? 400 : 360;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            double distance = this.janus.distanceTo(target);
            return this.janus.isDayForm() ? distance <= 8.0D : distance <= 10.0D;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (elapsed == 1) this.janus.playAction(this.janus.isDayForm() ? ACTION_CORONA : ACTION_FREEZE, 32);
            if (!(this.janus.level() instanceof ServerLevel server)) {
                return;
            }
            boolean day = this.janus.isDayForm();
            // 前摇音效与 3D 领域预警法阵只在第一 tick 触发一次
            if (elapsed == 1) {
                server.playSound(null, this.janus.blockPosition(), MNASounds.JANUS_CAST.get(),
                        SoundSource.HOSTILE, 1.0F, day ? 1.2F : 0.8F);
                if (day) {
                    VfxNetwork.solarSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            6.0F, 5.5F, 24, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD);
                } else {
                    VfxNetwork.frostSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            8.0F, 5.5F, 24, COLOR_FROST_CYAN, COLOR_FROST_WHITE);
                }
            }
            if (elapsed % 5 == 0) {
                TechParticleOptions opt = day
                        ? TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.28F, 0.05F, 14, -0.015F)
                        : TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.28F, 0.05F, 18, 0.006F);
                VfxNetwork.forceParticles(server, opt,
                        this.janus.getX(), this.janus.getY() + 1.8D, this.janus.getZ(),
                        10, 1.4D, 0.8D, 1.4D, 0.06D);
            }
        }

        @Override
        protected void cast(LivingEntity target) {
            // 场是持续型技能，真正的结算在 onCastTick 里
            boolean day = this.janus.isDayForm();
            if (this.janus.level() instanceof ServerLevel server) {
                if (day) {
                    VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.10D, this.janus.getZ(),
                            1.0F, 6.2F, 0.90F, 16, COLOR_SOLAR_FLAME, COLOR_SOLAR_CORE, 0.35F, 24.0F);
                    VfxNetwork.solarSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            6.0F, 0.0F, 46, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD);
                } else {
                    VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.10D, this.janus.getZ(),
                            1.0F, 8.2F, 0.90F, 18, COLOR_FROST_CYAN, COLOR_FROST_WHITE, 0.35F, 24.0F);
                    VfxNetwork.frostSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            8.0F, 0.0F, 46, COLOR_FROST_CYAN, COLOR_FROST_WHITE);
                }
            }
        }

        @Override
        protected void onCastTick(LivingEntity target, int elapsed) {
            if (!(this.janus.level() instanceof ServerLevel server)) {
                return;
            }
            boolean day = this.janus.isDayForm();
            double radius = day ? 6.0D : 8.0D;
            // 每 40 tick 续播 3D 地面日冕火阵 / 六角雪花冰阵，保持 8 秒领域全程清晰可读
            if (elapsed % 40 == 0 && elapsed < 160) {
                if (day) {
                    VfxNetwork.solarSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            6.0F, 0.0F, 46, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD);
                } else {
                    VfxNetwork.frostSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            8.0F, 0.0F, 46, COLOR_FROST_CYAN, COLOR_FROST_WHITE);
                }
            }
            // 边缘环状火焰 / 雪花自定义粒子
            if (elapsed % 6 == 0) {
                TechParticleOptions rimOpt = day
                        ? TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.28F, 0.05F, 15, -0.015F)
                        : TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.28F, 0.05F, 20, 0.007F);
                int pts = 10;
                for (int i = 0; i < pts; i++) {
                    double angle = Math.PI * 2.0D * i / pts + elapsed * 0.08D;
                    VfxNetwork.forceParticles(server, rimOpt,
                            this.janus.getX() + Math.cos(angle) * radius,
                            this.janus.getY() + (day ? 0.25D : 0.55D),
                            this.janus.getZ() + Math.sin(angle) * radius,
                            1, 0.18D, 0.18D, 0.18D, 0.02D);
                }
            }
            if (day) {
                if (elapsed % 40 == 0) {
                    VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.12D, this.janus.getZ(),
                            1.2F, 6.2F, 0.75F, 14, COLOR_SOLAR_FLAME, COLOR_SOLAR_CORE, 0.22F, 18.0F);
                    for (Player player : this.janus.nearbyPlayers(radius)) {
                        this.janus.hurtWithSkill(player, 6.0F);
                    }
                }
            } else {
                if (elapsed % 40 == 0) {
                    VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.12D, this.janus.getZ(),
                            1.2F, 8.2F, 0.70F, 16, COLOR_FROST_CYAN, COLOR_FROST_WHITE, 0.18F, 18.0F);
                    for (Player player : this.janus.nearbyPlayers(radius)) {
                        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, true));
                    }
                }
                if (elapsed % 60 == 0) {
                    for (Player player : this.janus.nearbyPlayers(radius)) {
                        this.janus.hurtWithSkill(player, 2.0F);
                    }
                }
            }
        }
    }

    // ================================================================== 技能：爆发
    /**
     * 爆发技能（昼面「陨石雨」/ 夜面「冰刺」）。
     *
     * <p>昼面：1.5 秒预警圈 → 5 颗 {@code MeteorEntity}（复用太阳风暴那套陨石）；
     * 夜面：0.8 秒前摇 → 地面升起 4 道冰刺，命中击退 + 脆弱 5 秒。</p>
     */
    private static final class BurstGoal extends JanusSkill {

        /** 每根冰刺的判定半径（WP-4.2：从 1.5 格外扩收到 0.7 格，四根刺不再连成一片）。 */
        private static final double SPIKE_HIT_RADIUS = 0.7D;
        /** 冰刺判定高度：只算刺本身，不算头顶。 */
        private static final double SPIKE_HIT_HEIGHT = 2.2D;

        private final JanusEntity janus;
        private final List<Vec3> meteorTargets = new ArrayList<>();
        /** 本轮冰刺已经推过的玩家：一次 cast 里四根刺不能对同一名玩家重复结算。 */
        private final java.util.Set<java.util.UUID> pushedThisRound = new java.util.HashSet<>();

        BurstGoal(JanusEntity boss) {
            super(boss, "burst", 360, 30, 0);
            this.janus = boss;
        }

        @Override
        protected int windupTicks() {
            return this.janus.isDayForm() ? 30 : 16;
        }

        @Override
        protected int cooldownTicks() {
            return this.janus.isDayForm() ? 360 : 240;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            double distance = this.janus.distanceTo(target);
            return this.janus.isDayForm() ? distance > 10.0D : distance <= 6.0D;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (elapsed == 1) this.janus.playAction(this.janus.isDayForm() ? ACTION_METEOR : ACTION_ICE_SPIKE, windupTicks() + 12);
            if (!(this.janus.level() instanceof ServerLevel server)) {
                return;
            }
            if (!this.janus.isDayForm()) {
                // 夜面冰刺前摇：地面亮起六角雪花凝霜预警印记
                if (elapsed == 1) {
                    VfxNetwork.frostSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                            3.0F, 2.8F, 18, COLOR_FROST_CYAN, COLOR_FROST_WHITE);
                    Vec3 dir = new Vec3(target.getX() - this.janus.getX(), 0.0D, target.getZ() - this.janus.getZ());
                    if (dir.lengthSqr() >= 1.0E-4D) {
                        Vec3 unit = dir.normalize();
                        for (int i = 1; i <= 4; i++) {
                            Vec3 p = this.janus.position().add(unit.scale(i * 1.6D));
                            VfxNetwork.frostSigil(server, p.x, p.y + 0.05D, p.z,
                                    0.95F, 0.0F, 18, COLOR_FROST_BLUE, COLOR_FROST_WHITE);
                        }
                    }
                }
                if (elapsed % 4 == 0) {
                    VfxNetwork.forceParticles(server,
                            TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.26F, 0.04F, 14, 0.005F),
                            this.janus.getX(), this.janus.getY() + 1.8D, this.janus.getZ(),
                            8, 0.9D, 0.7D, 0.9D, 0.05D);
                }
                return;
            }
            if (elapsed == 1) {
                // 选点一次，预警日冕法阵随之固定（玩家看到的法阵与光柱就是陨石落点）
                this.meteorTargets.clear();
                int count = Math.min(9, 5 + Math.max(0, this.janus.nearbyPlayers(48.0D).size() - 1));
                for (int i = 0; i < count; i++) {
                    double angle = this.janus.getRandom().nextDouble() * Math.PI * 2.0D;
                    double radius = 2.0D + this.janus.getRandom().nextDouble() * 6.0D;
                    Vec3 point = new Vec3(target.getX() + Math.cos(angle) * radius,
                            target.getY(), target.getZ() + Math.sin(angle) * radius);
                    this.meteorTargets.add(point);
                    VfxNetwork.solarSigil(server, point.x, point.y + 0.05D, point.z,
                            2.2F, 14.0F, 34, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD);
                }
                VfxNetwork.solarSigil(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                        4.2F, 9.0F, 32, COLOR_SOLAR_FLAME, COLOR_SOLAR_CORE);
            }
            if (elapsed % 5 == 0) {
                TechParticleOptions flameOpt = TechParticleOptions.flame(
                        COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.30F, 0.05F, 14, -0.018F);
                for (Vec3 point : this.meteorTargets) {
                    VfxNetwork.forceParticles(server, flameOpt,
                            point.x, point.y + 0.25D, point.z,
                            4, 0.85D, 0.25D, 0.85D, 0.04D);
                }
            }
        }

        @Override
        protected void cast(LivingEntity target) {
            if (!(this.janus.level() instanceof ServerLevel server)) {
                return;
            }
            if (this.janus.isDayForm()) {
                for (Vec3 point : this.meteorTargets) {
                    SolarStormManager.dropMeteor(server, point.x, point.z);
                    VfxNetwork.forceParticles(server,
                            TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_CRIMSON, 0.36F, 0.06F, 16, -0.02F),
                            point.x, point.y + 0.5D, point.z,
                            10, 0.9D, 0.6D, 0.9D, 0.08D);
                }
                VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.12D, this.janus.getZ(),
                        1.0F, 6.5F, 1.0F, 18, COLOR_SOLAR_FLAME, COLOR_SOLAR_CORE, 0.40F, 26.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.36F, 0.06F, 18, -0.025F),
                        this.janus.getX(), this.janus.getY() + 3.2D, this.janus.getZ(),
                        22, 0.85D, 0.55D, 0.85D, 0.14D);
                server.playSound(null, this.janus.blockPosition(), MNASounds.JANUS_CAST.get(),
                        SoundSource.HOSTILE, 1.3F, 0.7F);
                return;
            }
            // 夜面：4 道 3D 冰晶尖刺沿着 Boss → 玩家方向依次破土升起
            Vec3 dir = new Vec3(target.getX() - this.janus.getX(), 0.0D, target.getZ() - this.janus.getZ());
            if (dir.lengthSqr() < 1.0E-4D) {
                return;
            }
            Vec3 unit = dir.normalize();
            this.pushedThisRound.clear();
            for (int i = 1; i <= 4; i++) {
                Vec3 point = this.janus.position().add(unit.scale(i * 1.6D));
                VfxNetwork.iceSpike(server, point.x, point.y, point.z,
                        0.80F, 2.45F, 24 + i * 3,
                        COLOR_FROST_CYAN, COLOR_FROST_WHITE, i == 1 ? 0.38F : 0.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.32F, 0.05F, 20, 0.012F),
                        point.x, point.y + 0.8D, point.z,
                        14, 0.42D, 0.75D, 0.42D, 0.08D);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.spark(COLOR_FROST_WHITE, COLOR_FROST_BLUE, 0.22F, 0.03F, 12, 0.02F),
                        point.x, point.y + 1.1D, point.z,
                        8, 0.35D, 0.65D, 0.35D, 0.10D);
                // 每根刺用自己的小判定箱：原来的 getBoundingBox().move(...).inflate(1.5) 会让
                // 相邻两根刺的判定重叠，一名玩家在同一轮里被推 2～4 次（10 伤 ×4 + 4 次弱点）。
                AABB spikeBox = AABB.ofSize(point.add(0.0D, SPIKE_HIT_HEIGHT * 0.5D, 0.0D),
                        SPIKE_HIT_RADIUS * 2.0D, SPIKE_HIT_HEIGHT, SPIKE_HIT_RADIUS * 2.0D);
                for (Player player : this.janus.level().getEntitiesOfClass(Player.class, spikeBox,
                        player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
                    // 吸附力只结算一次：一轮冰刺 = 一次命中。
                    if (!this.pushedThisRound.add(player.getUUID())) {
                        continue;
                    }
                    this.janus.hurtWithSkill(player, 10.0F);
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0, false, true));
                    Vec3 push = unit.scale(1.2D);
                    player.push(push.x, 0.3D, push.z);
                    player.hurtMarked = true;
                }
            }
            server.playSound(null, this.janus.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, 0.9F);
        }
    }

    // ================================================================== 技能：闪现
    /** 短距闪现（通用）：距离 &gt; 12 时向玩家方向瞬移 8 格，P3 冷却减半。 */
    private static final class BlinkGoal extends JanusSkill {

        private final JanusEntity janus;

        BlinkGoal(JanusEntity boss) {
            super(boss, "blink", 240, 0, 0);
            this.janus = boss;
        }

        @Override
        protected int cooldownTicks() {
            return this.janus.getPhase() >= 3 ? 120 : 240;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            return this.janus.distanceTo(target) > 12.0D;
        }

        @Override
        protected void cast(LivingEntity target) {
            this.janus.playAction(ACTION_BLINK, 10);
            Vec3 delta = target.position().subtract(this.janus.position());
            Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
            if (flat.lengthSqr() < 1.0E-4D) {
                return;
            }
            Vec3 unit = flat.normalize();
            Vec3 destination = this.janus.position().add(unit.scale(8.0D));
            // 落点不能被方块塞住：一格一格退，最多退到脚下
            for (int i = 0; i < 8; i++) {
                if (!this.janus.level().getBlockState(net.minecraft.core.BlockPos.containing(destination)).isSuffocating(
                        this.janus.level(), net.minecraft.core.BlockPos.containing(destination))) {
                    break;
                }
                destination = destination.subtract(unit);
            }
            Vec3 origin = this.janus.position();
            this.janus.level().playSound(null, this.janus.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                    SoundSource.HOSTILE, 1.0F, 0.8F);
            this.janus.teleportTo(destination.x, destination.y, destination.z);
            if (this.janus.level() instanceof ServerLevel server) {
                boolean day = this.janus.isDayForm();
                // 门神双面跃迁：起点与落点同时绽放冰火交织门扉光环
                VfxNetwork.dualConvergence(server, origin.x, origin.y + 0.10D, origin.z,
                        2.6F, 5.0F, 16, COLOR_SOLAR_FLAME, COLOR_FROST_CYAN, 0.0F, 0.0F);
                VfxNetwork.dualConvergence(server, destination.x, destination.y + 0.10D, destination.z,
                        3.0F, 5.5F, 18, COLOR_SOLAR_FLAME, COLOR_FROST_CYAN, 0.28F, 20.0F);
                VfxNetwork.shockwave(server, destination.x, destination.y + 0.12D, destination.z,
                        0.6F, 4.2F, 0.65F, 14,
                        day ? COLOR_SOLAR_FLAME : COLOR_FROST_CYAN,
                        day ? COLOR_SOLAR_CORE : COLOR_FROST_WHITE, 0.0F, 0.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.28F, 0.04F, 16, -0.012F),
                        destination.x, destination.y + 1.8D, destination.z,
                        day ? 22 : 10, 0.65D, 1.1D, 0.65D, 0.10D);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_CYAN, 0.28F, 0.04F, 20, 0.006F),
                        destination.x, destination.y + 1.8D, destination.z,
                        day ? 10 : 22, 0.65D, 1.1D, 0.65D, 0.08D);
            }
        }
    }

    // ================================================================== 技能：视野剥夺
    /** 视野剥夺（夜面）：给附近玩家失明 4 秒，自身隐形 4 秒。 */
    private static final class ShadowGoal extends JanusSkill {

        private final JanusEntity janus;

        ShadowGoal(JanusEntity boss) {
            super(boss, "shadow", 600, 0, 0);
            this.janus = boss;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            return !this.janus.isDayForm() && this.janus.distanceTo(target) <= 24.0D;
        }

        @Override
        protected void cast(LivingEntity target) {
            this.janus.playAction(ACTION_SHADOW, 28);
            for (Player player : this.janus.nearbyPlayers(24.0D)) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, true));
            }
            this.janus.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false));
            this.janus.level().playSound(null, this.janus.blockPosition(), MNASounds.JANUS_SWITCH.get(),
                    SoundSource.HOSTILE, 0.9F, 0.6F);
            if (this.janus.level() instanceof ServerLevel server) {
                VfxNetwork.frostSigil(server, this.janus.getX(), this.janus.getY() + 0.08D, this.janus.getZ(),
                        8.5F, 5.0F, 32, COLOR_FROST_INDIGO, COLOR_FROST_CYAN);
                VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.18D, this.janus.getZ(),
                        1.0F, 14.0F, 1.5F, 22, COLOR_FROST_INDIGO, COLOR_FROST_CYAN, 0.35F, 26.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.snowflake(COLOR_FROST_WHITE, COLOR_FROST_INDIGO, 0.34F, 0.06F, 26, 0.005F),
                        this.janus.getX(), this.janus.getY() + 2.0D, this.janus.getZ(),
                        32, 1.4D, 1.2D, 1.4D, 0.12D);
            }
        }
    }

    // ================================================================== 技能：召唤太阳风暴
    /** 召唤太阳风暴（昼面）：直接调用 {@link SolarStormManager}，露天区域进入风暴 12 秒。 */
    private static final class StormGoal extends JanusSkill {

        private final JanusEntity janus;

        StormGoal(JanusEntity boss) {
            super(boss, "storm", 900, 40, 0);
            this.janus = boss;
        }

        @Override
        protected boolean canStart(LivingEntity target) {
            return this.janus.isDayForm() && this.janus.level() instanceof ServerLevel;
        }

        @Override
        protected void onWindup(LivingEntity target, int elapsed) {
            if (elapsed == 1) this.janus.playAction(ACTION_STORM, 52);
            if (!(this.janus.level() instanceof ServerLevel server)) {
                return;
            }
            if (elapsed == 1) {
                VfxNetwork.solarSigil(server, this.janus.getX(), this.janus.getY() + 0.08D, this.janus.getZ(),
                        7.5F, 22.0F, 44, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD);
            }
            if (elapsed % 4 == 0) {
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.34F, 0.06F, 18, -0.022F),
                        this.janus.getX(), this.janus.getY() + 2.2D, this.janus.getZ(),
                        16, 1.2D, 0.5D, 1.2D, 0.09D);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.spark(COLOR_SOLAR_CORE, COLOR_SOLAR_GOLD, 0.22F, 0.03F, 14, -0.015F),
                        this.janus.getX(), this.janus.getY() + 2.6D, this.janus.getZ(),
                        10, 1.0D, 0.6D, 1.0D, 0.12D);
            }
        }

        @Override
        protected void cast(LivingEntity target) {
            if (this.janus.level() instanceof ServerLevel server) {
                SolarStormManager.start(server.getServer(), 240);
                VfxNetwork.plasmaPillar(server, this.janus.getX(), this.janus.getY() + 0.05D, this.janus.getZ(),
                        2.5F, 32.0F, 36, COLOR_SOLAR_CORE, COLOR_SOLAR_FLAME, 0.85F);
                VfxNetwork.shockwave(server, this.janus.getX(), this.janus.getY() + 0.14D, this.janus.getZ(),
                        1.4F, 18.0F, 1.6F, 28, COLOR_SOLAR_FLAME, COLOR_SOLAR_GOLD, 0.70F, 36.0F);
                VfxNetwork.forceParticles(server,
                        TechParticleOptions.flame(COLOR_SOLAR_CORE, COLOR_SOLAR_CRIMSON, 0.42F, 0.07F, 24, -0.025F),
                        this.janus.getX(), this.janus.getY() + 2.4D, this.janus.getZ(),
                        40, 1.5D, 1.2D, 1.5D, 0.16D);
                server.getServer().getPlayerList().broadcastSystemMessage(
                        Component.translatable("message.northstar_planet_addon.janus.storm")
                                .withStyle(ChatFormatting.GOLD), false);
            }
        }
    }

    @Override
    public String debugLines() {
        return super.debugLines() + " form=" + this.formName() + " switch=" + this.formSwitchTicks
                + " exposed=" + this.getExposedTicks();
    }
}
