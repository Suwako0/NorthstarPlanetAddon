package com.suwako.northstarplanetaddon.industry.soul;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.network.chat.Component;
import com.suwako.northstarplanetaddon.industry.entity.SulfurCloneEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.ArmorHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 宇宙合金装备上魂灵效果的事件入口。
 *
 * <p>战斗和移动效果只在<b>服务端</b>、且魂灵所在的那件宇宙合金装备正<b>实际穿在身上</b>时触发：
 * 放在背包 / 箱子里的魂灵装备不会生效。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class CosmicAlloySoulEvents {

    // 原版提示直接读取存档等级。先替换原版附魔行，保留其他模组追加的说明及隐藏标记。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onForgeHeartTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!CosmicAlloySouls.hasSoul(stack, ModItems.FORGE_HEART_SOUL.get())) {
            return;
        }
        var stored = stack.getTagEnchantments();
        var lines = event.getToolTip();
        for (var enchantment : stored.keySet()) {
            int index = lines.indexOf(Enchantment.getFullname(enchantment, stored.getLevel(enchantment)));
            if (index < 0) {
                continue;
            }
            int level = stack.getEnchantmentLevel(enchantment);
            var name = Enchantment.getFullname(enchantment, level).copy();
            // 原版仅提供 I 到 X，超出时优先使用资源包翻译，否则显示数字。
            if (level > 10) {
                var parts = name.getSiblings();
                parts.set(parts.size() - 1, Component.translatableWithFallback(
                        "enchantment.level." + level, Integer.toString(level)));
            }
            lines.set(index, name);
        }
    }

    @SubscribeEvent
    public static void onSulfurHit(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0 && event.getSource().getEntity() instanceof SulfurCloneEntity clone
                && !event.getEntity().level().isClientSide) {
            clone.alertVictim(event.getEntity());
        }
        if (event.getNewDamage() > 0 && event.getEntity().level() instanceof ServerLevel level
                && event.getSource().getEntity() instanceof Player owner && event.getEntity() != owner) {
            SulfurFlameSoulEffect.trySummon(level, owner);
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level) {
            SulfurFlameSoulEffect.dismiss(event.getEntity(), level.getServer().getLevel(event.getFrom()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SulfurFlameSoulEffect.dismiss(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player owner) SulfurFlameSoulEffect.dismiss(owner);
    }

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
     * 双面魂灵：日间玩家攻击造成伤害时，在被攻击实体位置召唤日冕光环（20 秒冷却）。
     */
    @SubscribeEvent
    public static void onDualityAttack(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof Player caster)) {
            return;
        }
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (!DualitySoulEffect.hasSoul(caster)) {
            return;
        }
        DualitySoulEffect.onPlayerDealtDamage(level, caster, event.getEntity());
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
        if (event.getSource().getEntity() instanceof SulfurCloneEntity clone && clone.belongsTo(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        MessengerSoulEffect.onIncomingDamage(event);
    }

    /** 云鲸魂灵：维护创造飞行能力，并在飞行时按奔跑的 2 倍收取饥饿消耗。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        SulfurFlameSoulEffect.checkExpiry(event.getEntity());
        CloudWhaleSoulEffect.onPlayerTick(event.getEntity());
        DualitySoulEffect.onPlayerTick(event.getEntity());
    }

    /** 云鲸魂灵：摔落伤害减免 80%。 */
    @SubscribeEvent
    public static void onLivingFall(LivingFallEvent event) {
        CloudWhaleSoulEffect.onLivingFall(event);
    }

    /**
     * 熔核魂灵：某一件宇宙合金装备损失耐久时，该件独立掷 30% 概率召唤一只友方恶魔蛾。
     *
     * <p>只在「即将被扣耐久的那个部位」上检查魂灵：头盔带熔核魂灵、胸甲没带时，
     * 只有头盔被扣耐久才会判定。30% 概率按「该部位护甲每次损失耐久」独立计算。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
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
