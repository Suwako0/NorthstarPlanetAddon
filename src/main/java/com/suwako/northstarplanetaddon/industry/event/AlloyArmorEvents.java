package com.suwako.northstarplanetaddon.industry.event;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloyGear;
import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.vacuum.VacuumApi;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 宇宙合金护甲的两条被动（PLAN §2.6，需求 §3.2.3 效果 1 / 2）。
 *
 * <ul>
 *   <li><b>真空自愈</b>：每 {@code alloy.armorSelfRepairIntervalTicks}（默认 40 = 2 秒）tick，
 *       玩家处在真空时，给<b>每件</b>穿着的宇宙合金装备 +1 耐久 ——
 *       四槽计时天然对齐在同一个 tick，等价于「每件独立累计一个周期」。</li>
 *   <li><b>四件套闪避</b>：{@code LivingIncomingDamageEvent} 里 20% 概率取消（仅实体来源伤害；
 *       摔落 / 窒息 / 溺水 / 火焰岩浆 / 饥饿 / 虚空 / 中毒不适用；爆炸视为适用），
 *       成功时播放图腾提示音。</li>
 * </ul>
 *
 * <p>两条都<b>只在服务端</b>执行。</p>
 *
 * <p><b>为什么自愈不再要求「没有氧气来源」</b>：本套四件现在都进了
 * {@code northstar:oxygen_sealing}，胸甲还进了 {@code northstar:oxygen_sources}（等同宇航服供氧）。
 * 若仍然要求「无氧气来源」，一旦胸甲罐里有氧，{@code VacuumApi#hasOxygen} 恒为 true，
 * 自愈就会被自己的供氧效果彻底关掉。所以判定口径改为<b>只看「是否处于真空」</b>。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class AlloyArmorEvents {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 自愈计时状态：{@code elapsed} = 已累计的 tick，{@code wornMask} = 当时的护甲槽位位图，{@code dimension} = 记录时的维度。 */
    private record RepairProgress(int elapsed, int wornMask, ResourceKey<Level> dimension) {
    }

    /**
     * 真空自愈的累计计时（每个在线玩家一份，<b>不持久化</b>）。
     *
     * <p>键是 {@code Player} <b>实例</b>（{@code Player} 没重写 equals/hashCode → 按实例判等）：</p>
     * <ul>
     *   <li>玩家下线 → 旧实例不再被强引用，{@link WeakHashMap} 条目自动消失；重登是新的
     *       {@code ServerPlayer} 实例，从 0 开始，不会「接着上次的 150 tick」；</li>
     *   <li>换维度 → 记录里带着 {@link ResourceKey 维度 key}，与当前维度不一致即归零
     *       （不依赖 1.21 里 {@code ServerPlayer} 换维度时是否重建实例）。</li>
     * </ul>
     * <p>另外「离开真空环境 / 脱下该件（{@code wornMask} 变了）/ 四件都不穿」时直接归零。</p>
     */
    private static final Map<Player, RepairProgress> REPAIR_TICKS = new WeakHashMap<>();

    private AlloyArmorEvents() {
    }

    // ================================================================ 效果 1：真空自愈

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        // 注：NeoForge 21.1 没有 LivingEvent.LivingTickEvent，实体 tick 一律用 EntityTickEvent / PlayerTickEvent。
        //     自愈只对玩家生效，所以用 PlayerTickEvent.Post 即可。
        Player player = event.getEntity();
        // 服务端权威：客户端不累计、不修耐久（PlayerTickEvent 两端都会触发）。
        if (!(player.level() instanceof ServerLevel)) {
            return;
        }

        // 条件不满足就归零：离开真空、脱下该件、换维度、下线后重进都走这一条。
        // 「是否还有氧气」<b>不</b>参与判定：这套甲自己就会供氧，带上那条会把自愈永久关掉。
        int wornMask = wornArmorMask(player);
        if (wornMask == 0 || !VacuumApi.isEntityInVacuum(player)) {
            REPAIR_TICKS.remove(player);
            return;
        }

        int interval = IndustryConfig.armorSelfRepairIntervalTicks();
        ResourceKey<Level> dimension = player.level().dimension();
        RepairProgress progress = REPAIR_TICKS.get(player);
        // 换维度，或者穿着的这一套变了（脱下 / 换上一件），就从 0 重新累计。
        boolean stale = progress == null
                || progress.wornMask() != wornMask
                || !progress.dimension().equals(dimension);
        int elapsed = stale ? 0 : progress.elapsed();
        elapsed++;
        if (elapsed < interval) {
            REPAIR_TICKS.put(player, new RepairProgress(elapsed, wornMask, dimension));
            return;
        }

        // 满一个周期：每件穿着的宇宙合金装备各 +1 耐久，然后重新计时。
        REPAIR_TICKS.put(player, new RepairProgress(0, wornMask, dimension));
        repairWornArmor(player);
    }

    /** 穿着宇宙合金护甲的槽位位图（0 = 一件都没穿）。 */
    private static int wornArmorMask(Player player) {
        int mask = 0;
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            if (CosmicAlloyGear.isArmor(player.getItemBySlot(ARMOR_SLOTS[i]))) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    /**
     * 四个护甲槽各恢复 1 点耐久（不超最大耐久）。
     *
     * <p>服务端改 {@code damage}，随玩家的容器同步给客户端；先不额外
     * {@code broadcastChanges()}，实机若 HUD 耐久条不刷新再加。</p>
     */
    private static void repairWornArmor(Player player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!CosmicAlloyGear.isArmor(stack) || stack.getDamageValue() <= 0) {
                continue;
            }
            stack.setDamageValue(Math.max(0, stack.getDamageValue() - 1));
        }
    }

    // ================================================================ 效果 2：宇宙闪避

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }

        DamageSource source = event.getSource();
        // 只对「实体发起」的攻击生效：生物近战 / 玩家近战 / 箭与三叉戟等投射物 / 实体魔法。
        // 窒息、饥饿、虚空、中毒这类环境伤害没有 getEntity()，天然被这一条挡住。
        if (source.getEntity() == null) {
            return;
        }
        // 需求排除列表：摔落 / 窒息 / 溺水 / 火焰岩浆 / 饥饿 / 虚空 / 中毒。
        // 有实体来源的只剩摔落(击退坠落等)、溺水、火焰岩浆、冻结四类，按标签排除。
        // 爆炸<b>不在</b>需求排除列表里 → 实体造成的爆炸（TNT、苦力怕）也适用。
        if (source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_FREEZING)) {
            return;
        }
        // 无视无敌的伤害（/kill、虚空伤害、部分 Boss 的处决技）不能被闪避：
        // 它们的设计意图就是"必中"，让 20% 闪避把它们挡掉会让这些机制彻底失效。
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }

        int chancePercent = IndustryConfig.fullSetDodgeChancePercent();
        if (chancePercent <= 0) {
            return;
        }
        // 四件不齐不判定（每次受击独立判定）。
        if (!CosmicAlloyGear.wearsFullSet(player)) {
            return;
        }
        if (player.getRandom().nextFloat() * 100.0F < chancePercent) {
            // 事件在伤害真正应用<b>之前</b>触发：取消 = 本次完全免疫
            // （不产生受击动画 / 击退 / 音效 / 耐久损耗）。
            event.setCanceled(true);
            // 闪避成功提示音：用图腾音效（清脆、辨识度高），服务端广播给附近玩家。
            // 高音调 + 略低音量，避免和真正的图腾救命音混淆。
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.5F);
        }
    }
}
