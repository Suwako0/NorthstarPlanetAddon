package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.ArmorHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 宇宙合金装备上魂灵效果的事件入口。
 *
 * <p>所有效果都只在<b>服务端</b>、且魂灵所在的那件宇宙合金装备正<b>实际穿在身上</b>时触发：
 * 放在背包 / 箱子里的魂灵装备不会生效。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class CosmicAlloySoulEvents {

    private CosmicAlloySoulEvents() {
    }

    /**
     * 眠月魂灵：玩家攻击造成伤害时，以受击目标为中心召来月之雨。
     *
     * <p>用 {@link LivingDamageEvent.Post} 而不是「开始攻击」事件：只有伤害真正结算
     * （未被闪避 / 无敌帧吃掉 / 被护盾完全挡下）才算「造成伤害」。</p>
     */
    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof Player caster)) {
            return;
        }
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (!CosmicAlloySouls.wearsSoul(caster, ModItems.SLEEPING_MOON_SOUL.get())) {
            return;
        }
        SleepingMoonSoulEffect.onPlayerDealtDamage(level, caster, event.getEntity());
    }

    /**
     * 信使魂灵：玩家受到单次 ≥3 点伤害后展开防护罩（20 秒冷却、持续 3.5 秒）。
     */
    @SubscribeEvent
    public static void onPlayerDamaged(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (event.getNewDamage() < MessengerSoulEffect.MIN_DAMAGE) {
            return;
        }
        if (!CosmicAlloySouls.wearsSoul(player, ModItems.MESSENGER_SOUL.get())) {
            return;
        }
        MessengerSoulEffect.onPlayerDamaged(level, player, event.getNewDamage());
    }

    /** 信使魂灵：防护罩持续期间免疫任何伤害（/kill 除外）。 */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        MessengerSoulEffect.onIncomingDamage(event);
    }

    /**
     * 熔核魂灵：某一件宇宙合金装备损失耐久时，该件独立掷 30% 概率召唤一只友方恶魔蛾。
     *
     * <p>只在「即将被扣耐久的那个部位」上检查魂灵：头盔带熔核魂灵、胸甲没带时，
     * 只有头盔被扣耐久才会判定。30% 概率按「该部位护甲每次损失耐久」独立计算。</p>
     */
    @SubscribeEvent
    public static void onArmorHurt(ArmorHurtEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        for (EquipmentSlot slot : CosmicAlloySouls.ARMOR_SLOTS) {
            if (event.getNewDamage(slot) <= 0.0F) {
                continue;
            }
            ItemStack armor = event.getArmorItemStack(slot);
            if (!CosmicAlloySouls.hasSoul(armor, ModItems.MOLTEN_CORE_SOUL.get())) {
                continue;
            }
            if (player.getRandom().nextFloat() < MoltenCoreSoulEffect.SUMMON_CHANCE) {
                MoltenCoreSoulEffect.trySummonAllyMoth(level, player);
            }
        }
    }
}
