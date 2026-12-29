package com.suwako.northstarplanetaddon.venus.combat;

import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity;
import com.suwako.northstarplanetaddon.venus.config.PhosphorosConfig;
import com.suwako.northstarplanetaddon.venus.entity.boss.AbstractBossEntity;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEntity;
import com.suwako.northstarplanetaddon.venus.item.BallisticCalibratorItem;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * 护甲板 / 本体伤害管线（设计草案 2.3 节，务必按此顺序执行）。
 *
 * <pre>
 * 1. 相位切换 / 无敌 → 取消
 * 2. 分类
 * 3. 乘数（护甲板 / 本体）
 * 4. 单次上限 R3
 * 5. 每人 20 tick 滑动窗口 R4
 * 6. 结算：先扣护甲板，溢出 30% 进本体
 * 7. 弱点 / 过载累积
 * 8. 固定减伤后返回给事件的最终本体伤害
 * </pre>
 *
 * <p>关键点：TaCZ 的 {@code tacz:bullet_ignore_armor} 会绕过原版护甲，
 * 所以限制只能放在 {@code LivingIncomingDamageEvent} 这一层（见 {@code CombatEvents}）。</p>
 */
public final class BossDamagePipeline {

    /** 弱点命中额外过载值：近战 0.5、其它 0.7、弹道 1.0（第 2.4 节）。 */
    private static final double OVERLOAD_MELEE = 0.5D;
    private static final double OVERLOAD_RANGED = 1.0D;
    private static final double OVERLOAD_OTHER = 0.7D;

    /** 酸蚀矛对护甲板 ×1.2（第 6.2 节）。 */
    private static final float ACID_SPEAR_PLATE_BONUS = 1.2F;

    /** 破防期本体受伤倍率（设计案 2.3 节：受伤 ×1.5）。 */
    private static final float EXPOSED_DAMAGE_MULTIPLIER = 1.5F;

    /**
     * @return 应当作用到本体生命值上的最终伤害；0 表示整次伤害被吸收
     */
    public static float process(AbstractBossEntity boss, DamageSource source, float amount) {
        DamageKind kind = DamageClassifier.classify(source);
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        Player player = attacker instanceof Player p ? p : null;

        // ------------------------------------------------ 0. 处决类伤害（/kill、bosskill 一类指令）
        // LivingEntity#kill() = hurt(genericKill, Float.MAX_VALUE)：genericKill 没有任何实体来源，
        // 分类器会把它判成 ENVIRONMENT，然后在第 2 步被整条丢弃 → 事件被取消 → /kill 杀不死 Boss。
        // 处决伤害必须原样放行：不判无敌 / 过渡、不算环境免疫、不限单次上限、不吃 DPS 窗口与固定减伤。
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            boss.setLastTrace(new DamageTrace(kind, amount, 0.0F, amount, "execute"));
            return amount;
        }

        // ------------------------------------------------ 1. 相位切换 / 无敌
        if (boss.isDamageImmune()) {
            boss.onImmuneHit(source, amount);
            boss.setLastTrace(DamageTrace.blocked(kind, amount, "immune/transition"));
            return 0.0F;
        }

        // ------------------------------------------------ 1.5 轨道穿甲柱撞击伤（绕过减伤与 R3/R4，规格书 §2.2）
        if (source.getDirectEntity() instanceof OrbitalPiercerEntity) {
            float impact = Math.max(0.0F, amount);
            boss.setLastTrace(new DamageTrace(kind, amount, 0.0F, impact, "orbitalPiercer"));
            return impact;
        }

        // ------------------------------------------------ 2. 环境伤害完全免疫
        if (kind == DamageKind.ENVIRONMENT) {
            boss.setLastTrace(DamageTrace.blocked(kind, amount, "environment"));
            return 0.0F;
        }

        // ------------------------------------------------ 分支 B：金星三 Boss 统一轨道四态循环
        // 弹反单独按本次命中分摊，不再叠加轨道常态减伤。实际反击等命中通过无敌帧检查。
        if (boss instanceof AphroditeEntity queen && queen.parrying()) {
            boss.setLastTrace(new DamageTrace(kind, amount, 0, amount * .1F, "parry"));
            return amount;
        }
        if (boss.usesOrbitalCycle()) {
            return processOrbitalCycle(boss, source, amount, kind, player);
        }

        // ------------------------------------------------ 分支 A：水星三 Boss（保持现有代码 100% 不变）

        // ------------------------------------------------ 3. 乘数
        // 破防（水星 Boss 机制，设计案 2.3 节）：护甲板整体失效，全身伤害一致、本体 ×1.5。
        // 金星三个 Boss 从不进入破防，这一支对它们恒为 false。
        boolean plates = boss.usesArmorPlates();
        boolean exposed = boss.platesDisabled();
        boolean hasPlate = plates && boss.hasLivingPlate() && !exposed;
        float plateMultiplier = kind.plateMultiplier();
        if (kind == DamageKind.MELEE && attacker != null
                && attacker.getMainHandItem().is(ModItems.ACIDIC_SPEAR.get())) {
            plateMultiplier *= ACID_SPEAR_PLATE_BONUS;
        }
        if (kind == DamageKind.BALLISTIC && player != null
                && BallisticCalibratorItem.isCarriedBy(player)) {
            plateMultiplier *= (float) (1.0D + BallisticCalibratorItem.PLATE_DAMAGE_BONUS);
        }
        if (hasPlate && boss.isOverloaded()) {
            plateMultiplier *= (float) (double) PhosphorosConfig.OVERLOAD_PLATE_BONUS.get();
        }

        float plateDamage;
        float coreDamage;
        // 无护甲板 Boss（水星三只）：全身命中判定一致 —— 不再区分近战/弹道/爆炸的分类本体倍率，
        // 一律按原始伤害结算；分类只保留在「每人 DPS 窗口」与「单次上限」上。
        float coreMultiplier = plates ? kind.coreMultiplier() : 1.0F;
        if (hasPlate) {
            // R1：护甲板未破时，本体只吃 10% × 本体乘数
            plateDamage = amount * plateMultiplier;
            coreDamage = amount * 0.10F * coreMultiplier;
        } else {
            // R5：本体只在窗口期 / 破防期全额，其余时间 5% 刮痧
            //     —— 但这条只对「有护甲板体系的 Boss」成立。水星 Boss 没有护甲板
            //     （usesArmorPlates() == false），全身命中判定一致，永远吃全额；
            //     破防期仍然额外 ×1.5。
            plateDamage = 0.0F;
            float windowFactor = !plates || exposed || boss.isWindowOpen() ? 1.0F : 0.05F;
            coreDamage = amount * coreMultiplier * windowFactor;
            if (exposed) {
                // 破防：受伤 ×1.5（不叠加倍率，重复触发只刷新时间）
                coreDamage *= EXPOSED_DAMAGE_MULTIPLIER;
            }
        }

        // ------------------------------------------------ 4. 单次上限 R3
        float cap = kind.hitCap();
        plateDamage = Math.min(plateDamage, cap);
        coreDamage = Math.min(coreDamage, cap);

        // ------------------------------------------------ 5. 每人滑动窗口 R4
        String note = hasPlate ? "plate" : (exposed ? "exposed" : (boss.isWindowOpen() ? "window" : "closed"));
        if (player != null) {
            float requested = plateDamage + coreDamage;
            float allowed = boss.consumeDpsBudget(player.getUUID(), kind, requested);
            if (allowed < requested && requested > 1.0E-4F) {
                float scale = allowed / requested;
                plateDamage *= scale;
                coreDamage *= scale;
                note += "+dpsCapped";
            }
        } else if (kind.perPlayerDpsCap() <= 0.0F) {
            boss.setLastTrace(DamageTrace.blocked(kind, amount, "noSource"));
            return 0.0F;
        }

        // ------------------------------------------------ 6. 结算：先扣护甲板
        boolean hadPlate = hasPlate;
        float absorbed = plateDamage > 0.0F ? boss.damagePlates(plateDamage) : 0.0F;
        if (plateDamage > absorbed) {
            // 溢出伤害的 30% 进入本体
            coreDamage += (plateDamage - absorbed) * 0.30F;
        }
        if (hadPlate && !boss.hasLivingPlate()) {
            // 最后一块板被打碎：立刻开窗（第 2.4 节职责 C 的收益）
            boss.openWindow(60);
            note += "+plateBreak";
        }

        // ------------------------------------------------ 7. 弱点 / 过载
        Vec3 hitPosition = hitPosition(boss, source, attacker, kind);
        if (hitPosition != null && boss.tryHitWeakPoint(hitPosition, attacker, kind)) {
            note += "+weakPoint";
        }

        // ------------------------------------------------ 8. 固定减伤（跳过原版护甲）
        float reduction = (float) (double) PhosphorosConfig.BOSS_FIXED_DAMAGE_REDUCTION.get();
        coreDamage *= (1.0F - reduction);

        boss.setLastTrace(new DamageTrace(kind, amount, absorbed, coreDamage, note));
        return Math.max(0.0F, coreDamage);
    }

    /**
     * 分支 B：金星 Boss 轨道四态循环伤害结算（规格书 §2.2）。
     *
     * <p>彻底废除护甲板、5% 关窗刮痧与旧弱点过载；伤害倍率直接由 {@link AbstractBossEntity.OrbitalCycleState}
     * 决定，并保留 R3 单次上限与 R4 每人 DPS 滑动窗口以防止枪械模组瞬秒。</p>
     */
    private static float processOrbitalCycle(AbstractBossEntity boss, DamageSource source, float amount,
                                             DamageKind kind, @Nullable Player player) {
        AbstractBossEntity.OrbitalCycleState state = boss.getOrbitalCycleState();
        float stateMultiplier = switch (state) {
            case COMBAT -> (float) (double) PhosphorosConfig.ORBITAL_COMBAT_DAMAGE_MULTIPLIER.get();
            case RECOVERING -> (float) (double) PhosphorosConfig.ORBITAL_RECOVERING_DAMAGE_MULTIPLIER.get();
            case VULNERABLE -> (float) (double) PhosphorosConfig.ORBITAL_VULNERABLE_DAMAGE_MULTIPLIER.get();
            case NOVA_CAST -> (float) (double) PhosphorosConfig.ORBITAL_NOVA_CAST_DAMAGE_MULTIPLIER.get();
        };

        float coreDamage = amount * stateMultiplier;

        // R3 单次上限：VULNERABLE 窗口期按 1.5x 放宽单次上限，避免重击吃满倍率时被截断
        float cap = kind.hitCap();
        if (state == AbstractBossEntity.OrbitalCycleState.VULNERABLE) {
            cap *= 1.5F;
        }
        coreDamage = Math.min(coreDamage, cap);

        // R4 每人滑动窗口
        String note = "orbital:" + state.name().toLowerCase(java.util.Locale.ROOT);
        if (player != null) {
            float allowed = boss.consumeDpsBudget(player.getUUID(), kind, coreDamage);
            if (allowed < coreDamage && coreDamage > 1.0E-4F) {
                coreDamage = allowed;
                note += "+dpsCapped";
            }
        } else if (kind.perPlayerDpsCap() <= 0.0F) {
            boss.setLastTrace(DamageTrace.blocked(kind, amount, "noSource"));
            return 0.0F;
        }

        coreDamage = Math.max(0.0F, coreDamage);

        // RECOVERING 态累计折算伤害（达到 8% MaxHP 触发无弹头兜底打断）
        if (state == AbstractBossEntity.OrbitalCycleState.RECOVERING && coreDamage > 0.0F
                && !(source.getDirectEntity() instanceof OrbitalSentryGunEntity)) {
            boss.recordRecoveryDamage(coreDamage);
        }

        boss.setLastTrace(new DamageTrace(kind, amount, 0.0F, coreDamage, note));
        return coreDamage;
    }

    /**
     * 命中位置。
     *
     * <p>WP-6.3：近战原来直接返回 {@code attacker.position()} —— 那是<b>脚底</b>。弱点球装在胸口/肩上，
     * 于是「贴脸砍弱点」永远判定失败，只有弹道（用弹丸位置）能吃到弱点加成。
     * 现在近战改为「玩家视线与 Boss 碰撞箱求交」，取交点为命中点；求不到交点时退到 Boss 躯干中心。</p>
     */
    @Nullable
    private static Vec3 hitPosition(AbstractBossEntity boss, DamageSource source,
                                    @Nullable LivingEntity attacker, DamageKind kind) {
        Entity direct = source.getDirectEntity();
        boolean melee = kind == DamageKind.MELEE && attacker instanceof Player;
        if (melee) {
            Player player = (Player) attacker;
            Vec3 start = player.getEyePosition();
            Vec3 end = start.add(player.getLookAngle().scale(6.0D));
            java.util.Optional<Vec3> intersection = boss.getBoundingBox().inflate(0.35D).clip(start, end);
            return intersection.orElseGet(() -> boss.position().add(0.0D, boss.getBbHeight() * 0.55D, 0.0D));
        }
        if (direct != null) {
            return direct.position();
        }
        return attacker != null ? attacker.getEyePosition() : null;
    }

    private BossDamagePipeline() {
    }
}
