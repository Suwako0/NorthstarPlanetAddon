package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.registry.ModMobEffects;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 云鲸魂灵：穿着带该魂灵的宇宙合金装备时，获得【创造飞行】、飞行环绕云鲸光环、
 * 飞行时以正常奔跑 2 倍的速度消耗饥饿度，并减免 80% 摔落伤害。
 *
 * <ul>
 *   <li><b>创造飞行</b>：服务端每 tick 确保 {@code abilities.mayfly = true} 并同步能力包；
 *       魂灵卸下后（且不在创造/旁观模式）撤销我们授予的飞行能力并结束飞行。
 *       用玩家持久数据标记「这次 mayfly 是本模组授予的」，避免把能力写进玩家存档后
 *       离线再上线时永久残留。</li>
 *   <li><b>饥饿锁飞行</b>：生存模式下饥饿值降到 0 时无法维持飞行——立即结束当前飞行并暂时
 *       收回飞行能力；吃到食物、饥饿值恢复后重新获得飞行能力（需再次双击空格起飞）。</li>
 *   <li><b>飞行速度</b>：生存模式下魂灵授予的飞行速度减半（从 {@code abilities.flyingSpeed}
 *       的 0.05 降到 0.025）；卸下魂灵、饥饿为 0 或切到创造/旁观时恢复原速度。</li>
 *   <li><b>飞行饥饿</b>：原版奔跑是 0.1 点消耗/格；这里在 {@code abilities.flying} 时
 *       按水平位移额外收取 {@code 0.1 × 2 = 0.2} 点消耗/格。只在空中（非 onGround）生效，
 *       避免和原版落地奔跑的 0.1 叠加成 3 倍。</li>
 *   <li><b>摔落减免</b>：{@link LivingFallEvent} 的倍率乘以 {@link #FALL_DAMAGE_MULTIPLIER}
 *       （0.2 → 减免 80%）。</li>
 *   <li><b>环绕特效</b>：见客户端 {@code CloudWhaleSoulClientFx}；直接复用云鲸冠冕
 *       {@code CloudHaloLayer} 的 {@code TechVfxRenderer} 云瓣花环、立体小云团与四芒星。</li>
 * </ul>
 */
public final class CloudWhaleSoulEffect {

    /** 原版奔跑饥饿消耗：0.1 点 / 格。 */
    public static final float SPRINT_EXHAUSTION_PER_BLOCK = 0.1F;
    /** 云鲸魂灵飞行时的饥饿消耗倍率：正常奔跑的 2 倍。 */
    public static final float FLIGHT_EXHAUSTION_MULTIPLIER = 2.0F;
    /** 飞行时每格水平位移的饥饿消耗：0.2 点 / 格。 */
    public static final float FLIGHT_EXHAUSTION_PER_BLOCK =
            SPRINT_EXHAUSTION_PER_BLOCK * FLIGHT_EXHAUSTION_MULTIPLIER;
    /** 摔落伤害倍率：0.2 = 减免 80%。 */
    public static final float FALL_DAMAGE_MULTIPLIER = 0.2F;
    /** 摔落伤害减免比例：80%。 */
    public static final float FALL_DAMAGE_REDUCTION = 1.0F - FALL_DAMAGE_MULTIPLIER;
    /** 灵魂飞行速度倍率：目前速度的一半。 */
    public static final float FLIGHT_SPEED_MULTIPLIER = 0.5F;

    private static final String TAG_GRANTED_MAYFLY = "NSCloudWhaleSoulFlightGranted";
    private static final String TAG_SAVED_FLY_SPEED = "NSCloudWhaleSoulSavedFlySpeed";
    /** 单 tick 水平位移超过这个值视为传送/异常，不收取飞行饥饿。 */
    private static final double MAX_CHARGED_STEP = 16.0D;

    /** 上一次 tick 的水平位置（只在可计费的飞行 tick 之间保留）。 */
    private static final Map<Player, double[]> LAST_FLIGHT_POS = new WeakHashMap<>();

    private CloudWhaleSoulEffect() {
    }

    /** 测试 / 诊断用：清空逐 tick 的位置记录。 */
    public static void resetTracking() {
        LAST_FLIGHT_POS.clear();
    }

    /** 玩家是否正穿着带云鲸魂灵的宇宙合金装备。 */
    public static boolean hasSoul(Player player) {
        return CosmicAlloySouls.wearsSoul(player, ModItems.CLOUD_WHALE_SOUL.get());
    }

    /** 客户端渲染判定：穿着云鲸魂灵且当前处于创造飞行模式。 */
    public static boolean isFlightActive(Player player) {
        return player.isAlive() && hasSoul(player)
                && (player.getAbilities().flying || player.hasEffect(ModMobEffects.CLOUD_WHALE_FLIGHT));
    }

    /** 生存模式下饥饿值大于 0 才能维持飞行；创造/旁观模式不受饥饿限制。 */
    public static boolean canSustainFlight(Player player) {
        return player.isCreative() || player.isSpectator() || player.getFoodData().getFoodLevel() > 0;
    }

    /** 服务端玩家 tick：维护创造飞行能力 + 飞行饥饿消耗。 */
    public static void onPlayerTick(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        boolean wearing = hasSoul(player);
        CompoundTag data = player.getPersistentData();
        Abilities abilities = player.getAbilities();

        if (wearing) {
            // 创造 / 旁观模式本来就会飞；其它模式记下「这是魂灵授予的」以便卸下时回收。
            if (!player.isCreative() && !player.isSpectator()) {
                data.putBoolean(TAG_GRANTED_MAYFLY, true);
            }
            boolean starved = !canSustainFlight(player);
            if (starved) {
                // 无饥饿值：无法维持飞行，并且暂时收回飞行能力（客户端也不会再允许双击空格起飞）。
                boolean changed = false;
                if (abilities.flying) {
                    abilities.flying = false;
                    changed = true;
                }
                if (abilities.mayfly) {
                    abilities.mayfly = false;
                    changed = true;
                }
                if (changed) {
                    player.onUpdateAbilities();
                }
            } else if (!abilities.mayfly) {
                abilities.mayfly = true;
                player.onUpdateAbilities();
            }
        } else if (data.getBoolean(TAG_GRANTED_MAYFLY)) {
            data.remove(TAG_GRANTED_MAYFLY);
            if (!player.isCreative() && !player.isSpectator()) {
                boolean changed = false;
                if (abilities.mayfly) {
                    abilities.mayfly = false;
                    changed = true;
                }
                if (abilities.flying) {
                    abilities.flying = false;
                    changed = true;
                }
                if (changed) {
                    player.onUpdateAbilities();
                }
            }
        }

        // 云鲸魂灵提供的生存飞行减速：记录原速度，卸下/饥饿/创造旁观时恢复。
        boolean halveFlightSpeed = wearing && !player.isCreative() && !player.isSpectator()
                && canSustainFlight(player);
        applyFlightSpeed(player, abilities, data, halveFlightSpeed);

        // 「云鲸御风」状态效果：既作为飞行状态提示，也把飞行状态同步给其他客户端
        // （其他客户端看不到玩家自己的 abilities.flying）。无限时长，结束飞行即移除。
        boolean flyingNow = wearing && abilities.flying;
        MobEffectInstance marker = player.getEffect(ModMobEffects.CLOUD_WHALE_FLIGHT);
        if (flyingNow) {
            if (marker == null || !marker.isInfiniteDuration()) {
                if (marker != null) {
                    player.removeEffect(ModMobEffects.CLOUD_WHALE_FLIGHT);
                }
                player.addEffect(new MobEffectInstance(ModMobEffects.CLOUD_WHALE_FLIGHT,
                        -1, 0, false, true, true));
            }
        } else if (marker != null) {
            player.removeEffect(ModMobEffects.CLOUD_WHALE_FLIGHT);
        }

        // 只在真正处于飞行且离地时收取「2 倍奔跑」的额外饥饿消耗。
        boolean chargedFlight = wearing && abilities.flying && !player.isPassenger() && !player.onGround();
        if (!chargedFlight) {
            LAST_FLIGHT_POS.remove(player);
            return;
        }
        double x = player.getX();
        double z = player.getZ();
        double[] last = LAST_FLIGHT_POS.get(player);
        LAST_FLIGHT_POS.put(player, new double[]{x, z});
        if (last == null) {
            return;
        }
        double dx = x - last[0];
        double dz = z - last[1];
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal <= 0.0D || horizontal > MAX_CHARGED_STEP || Double.isNaN(horizontal)) {
            return;
        }
        player.causeFoodExhaustion((float) horizontal * FLIGHT_EXHAUSTION_PER_BLOCK);
    }

    private static void applyFlightSpeed(Player player, Abilities abilities, CompoundTag data, boolean halve) {
        boolean saved = data.contains(TAG_SAVED_FLY_SPEED, Tag.TAG_FLOAT);
        if (halve) {
            if (!saved) {
                data.putFloat(TAG_SAVED_FLY_SPEED, abilities.getFlyingSpeed());
            }
            float target = data.getFloat(TAG_SAVED_FLY_SPEED) * FLIGHT_SPEED_MULTIPLIER;
            if (Math.abs(abilities.getFlyingSpeed() - target) > 1.0E-6F) {
                abilities.setFlyingSpeed(target);
                player.onUpdateAbilities();
            }
        } else if (saved) {
            float original = data.getFloat(TAG_SAVED_FLY_SPEED);
            data.remove(TAG_SAVED_FLY_SPEED);
            if (Math.abs(abilities.getFlyingSpeed() - original) > 1.0E-6F) {
                abilities.setFlyingSpeed(original);
                player.onUpdateAbilities();
            }
        }
    }

    /** 摔落伤害减免：把原倍率再乘 0.2（总伤害 -80%）。 */
    public static void onLivingFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!hasSoul(player)) {
            return;
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * FALL_DAMAGE_MULTIPLIER);
    }
}
