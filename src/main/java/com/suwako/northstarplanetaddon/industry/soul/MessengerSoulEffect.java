package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.network.VfxNetwork;
import com.suwako.northstarplanetaddon.industry.effect.MessengerShieldEffect;
import com.suwako.northstarplanetaddon.industry.entity.MessengerShieldEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 信使魂灵：玩家受到单次 ≥3 点伤害时展开防护罩，持续期间免疫任何伤害。
 *
 * <ul>
 *   <li><b>触发</b>：{@code LivingDamageEvent.Post} 里最终实际掉血 ≥ {@link #MIN_DAMAGE}；
 *       只在穿戴着镶嵌信使魂灵的宇宙合金装备时生效。</li>
 *   <li><b>防护罩</b>：{@link ModMobEffects#MESSENGER_SHIELD} 效果 70 tick（3.5 秒），
 *       期间 {@code LivingIncomingDamageEvent} 全部取消（{@code /kill} 的 generic_kill 除外，
 *       与项目里阿瑞斯护盾的处理口径一致）。</li>
 *   <li><b>冷却</b>：同一玩家 400 tick（20 秒）内最多触发一次。</li>
 *   <li><b>表现</b>：服务端生成一只 {@link MessengerShieldEntity}（Blockbench 建模的
 *       能量护罩 + 旋转光环，跟随玩家）；展开瞬间和挡下攻击时通过项目内 {@code VfxNetwork}
 *       发出护盾波纹 / 能量爆发与星屑粒子。</li>
 * </ul>
 */
public final class MessengerSoulEffect {

    /** 触发护罩的最小单次伤害。 */
    public static final float MIN_DAMAGE = 3.0F;
    /** 护罩持续时间：3.5 秒。 */
    public static final int SHIELD_DURATION_TICKS = 70;
    /** 触发冷却：20 秒。 */
    public static final long COOLDOWN_TICKS = 400L;
    /** 护罩被连续攻击时，两次受击波纹特效的最小间隔（tick）。 */
    private static final long BLOCK_FX_INTERVAL_TICKS = 6L;

    // 光影包会把高亮度加色特效用 Bloom 放大，这里用更克制的青蓝 / 暗金 / 淡青
    private static final int COLOR_PRIMARY = 0x39B9D1;
    private static final int COLOR_ACCENT = 0xC79A3D;
    private static final int COLOR_WHITE = 0xB8F2F8;

    /** 上次展开护罩时的服务器 tick（按玩家实例弱引用，玩家下线后自动回收）。 */
    private static final Map<Player, Long> LAST_TRIGGER = new WeakHashMap<>();
    /** 上次播放「挡下攻击」波纹的服务器 tick。 */
    private static final Map<Player, Long> LAST_BLOCK_FX = new WeakHashMap<>();

    private MessengerSoulEffect() {
    }

    /** 测试 / 诊断用：清空冷却记录。 */
    public static void resetCooldowns() {
        LAST_TRIGGER.clear();
        LAST_BLOCK_FX.clear();
    }

    /** 玩家受到伤害后（主效果入口；调用方已确认服务端 + 穿着了带信使魂灵的宇宙合金装备）。 */
    public static void onPlayerDamaged(ServerLevel level, Player player, float damage) {
        if (damage < MIN_DAMAGE) {
            return;
        }
        if (player.hasEffect(ModMobEffects.MESSENGER_SHIELD)) {
            return;
        }
        long now = level.getServer().getTickCount();
        Long last = LAST_TRIGGER.get(player);
        if (last != null && now - last < COOLDOWN_TICKS) {
            return;
        }
        LAST_TRIGGER.put(player, now);
        openShield(level, player);
    }

    /** 展开防护罩：挂效果 + 生成 Blockbench 护罩实体 + 项目 fx 库的展开特效。 */
    private static void openShield(ServerLevel level, Player player) {
        player.addEffect(new MobEffectInstance(ModMobEffects.MESSENGER_SHIELD,
                SHIELD_DURATION_TICKS, 0, false, true, true));
        MessengerShieldEntity shield = MessengerShieldEntity.create(level, player, SHIELD_DURATION_TICKS);
        level.addFreshEntity(shield);

        double x = player.getX();
        double y = player.getY() + 1.05D;
        double z = player.getZ();
        // 展开：六边形力场波纹 + 金/青星屑（项目 fx 库；去掉高亮能量爆发避免光影下过曝）
        VfxNetwork.shieldRipple(level, x, y, z, 1.55F, 12, COLOR_PRIMARY, COLOR_ACCENT);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.star(COLOR_WHITE, COLOR_PRIMARY, 0.24F, 0.04F, 16, -0.004F),
                x, y + 0.2D, z, 14, 1.15D, 1.15D, 1.15D, 0.03D);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.ring(COLOR_ACCENT, COLOR_PRIMARY, 0.30F, 1.10F, 12),
                x, player.getY() + 0.08D, z, 1, 0.2D, 0.0D, 0.2D, 0.0D);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.85F, 1.35F);
    }

    /**
     * 护罩期间免疫一切伤害；每次挡下攻击（节流）播放护盾波纹与格挡音效。
     * {@code /kill} 的 {@code generic_kill} 不拦（与项目其它无敌护盾一致）。
     */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!player.hasEffect(ModMobEffects.MESSENGER_SHIELD)) {
            return;
        }
        if (event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return;
        }
        event.setCanceled(true);

        long now = level.getServer().getTickCount();
        Long last = LAST_BLOCK_FX.get(player);
        if (last != null && now - last < BLOCK_FX_INTERVAL_TICKS) {
            return;
        }
        LAST_BLOCK_FX.put(player, now);
        VfxNetwork.shieldRipple(level, player.getX(), player.getY() + 1.05D, player.getZ(),
                1.65F, 10, COLOR_PRIMARY, COLOR_ACCENT);
        VfxNetwork.forceParticles(level,
                TechParticleOptions.spark(COLOR_WHITE, COLOR_PRIMARY, 0.20F, 0.03F, 10, 0.02F),
                player.getX(), player.getY() + 1.05D, player.getZ(), 8, 0.9D, 0.7D, 0.9D, 0.12D);
        level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                SoundSource.PLAYERS, 0.85F, 1.35F);
    }

    /** 玩家当前是否处于信使护罩状态。 */
    public static boolean isShielded(Player player) {
        return player.hasEffect(ModMobEffects.MESSENGER_SHIELD);
    }

    /** 主色（测试 / 外部粒子复用）。 */
    public static int primaryColor() {
        return COLOR_PRIMARY;
    }
}
