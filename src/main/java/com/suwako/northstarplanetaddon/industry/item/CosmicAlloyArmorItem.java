package com.suwako.northstarplanetaddon.industry.item;

import com.suwako.northstarplanetaddon.industry.config.IndustryConfig;
import com.suwako.northstarplanetaddon.industry.alloy.CosmicAlloySouls;
import com.suwako.northstarplanetaddon.industry.menu.SoulSlotMenu;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/**
 * 宇宙合金护甲的一件：tooltip 说明本套的被动效果。
 *
 * <p>实际效果在 {@code event.AlloyArmorEvents}（自愈 / 闪避）与
 * {@code event.CosmicGravityEvents}（工具引力）里，供氧则完全走 Northstar 的标签
 * （{@code northstar:oxygen_sealing} / {@code northstar:oxygen_sources}），这里只负责让玩家知道它有什么用。</p>
 *
 * <p>自愈间隔的文案<b>从配置换算</b>（{@code tick / 20} 秒），不写死数字 —— 玩家改配置后提示会跟着变，
 * 而且提示里只出现「秒」，不出现 tick。</p>
 */
public class CosmicAlloyArmorItem extends ArmorItem {

    // 仅修改 NeoForge 查询的生效等级。原始组件留给铁砧、砂轮和存档，避免重复翻倍。
    private static int forgeHeartLevel(int level) {
        return Math.min(level * 2, 255); // ItemEnchantments 的硬上限
    }

    @Override
    public int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        int level = super.getEnchantmentLevel(stack, enchantment);
        return level > 0 && CosmicAlloySouls.hasSoul(stack, ModItems.FORGE_HEART_SOUL.get())
                ? forgeHeartLevel(level) : level;
    }

    @Override
    public ItemEnchantments getAllEnchantments(ItemStack stack, RegistryLookup<Enchantment> lookup) {
        var base = super.getAllEnchantments(stack, lookup);
        if (base.isEmpty() || !CosmicAlloySouls.hasSoul(stack, ModItems.FORGE_HEART_SOUL.get())) {
            return base;
        }
        var effective = new ItemEnchantments.Mutable(base);
        for (var enchantment : base.keySet()) {
            effective.set(enchantment, forgeHeartLevel(base.getLevel(enchantment)));
        }
        return effective.toImmutable();
    }

    public CosmicAlloyArmorItem(Holder<ArmorMaterial> material, ArmorItem.Type type,
                                Item.Properties properties) {
        super(material, type, properties);
    }

    /**
     * 普通右键：照常穿戴。潜行 + 右键：打开这件装备的魂灵插槽界面。
     *
     * <p>装备可能在主手（快捷栏选中格）或副手，所以把<b>背包下标</b>传给菜单：
     * 主手 = {@code inventory.selected}，副手 = {@link Inventory#SLOT_OFFHAND}。</p>
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                int inventoryIndex = hand == InteractionHand.MAIN_HAND
                        ? player.getInventory().selected
                        : Inventory.SLOT_OFFHAND;
                serverPlayer.openMenu(new SimpleMenuProvider(
                                (containerId, inventory, p) -> new SoulSlotMenu(containerId, inventory, inventoryIndex),
                                Component.translatable("container.northstar_planet_addon.soul_slot")),
                        buffer -> buffer.writeVarInt(inventoryIndex));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        // 套装效果总述（四件套才完整生效）
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.set")
                .withStyle(ChatFormatting.AQUA));
        // 密封供氧：与北星宇航服同一套标签，胸甲是氧气罐
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.oxygen")
                .withStyle(ChatFormatting.GRAY));
        // 真空自愈：单件即可，逐件生效；间隔用秒显示
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.repair",
                        repairIntervalSeconds())
                .withStyle(ChatFormatting.GRAY));
        // 四件套闪避：概率同样从配置读，提示不会和实际效果脱节
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.dodge",
                        IndustryConfig.fullSetDodgeChancePercent())
                .withStyle(ChatFormatting.GRAY));

        // 魂灵插槽：内容存在装备自己的数据组件上，因此在装备栏 / 背包 / 箱子里都能看到
        ItemStack soul = CosmicAlloySouls.soulOf(stack);
        if (!soul.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.soul_slot",
                            soul.getHoverName())
                    .withStyle(ChatFormatting.GOLD));
            if (soul.is(ModItems.SULFUR_FLAME_SOUL.get())) {
                tooltip.add(Component.translatable(soul.getDescriptionId() + ".desc")
                        .withStyle(ChatFormatting.YELLOW));
            } else if (soul.is(ModItems.FORGE_HEART_SOUL.get())) {
                tooltip.add(Component.translatable("tooltip.northstar_planet_addon.soul.effect.forge_heart")
                        .withStyle(ChatFormatting.YELLOW));
            }
        } else {
            tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.soul_slot",
                            Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.soul_slot.empty"))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.cosmic_alloy.soul_slot.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /**
     * 自愈间隔的「秒」文本：整秒输出 {@code 2}，半秒输出 {@code 1.5}。
     *
     * <p>20 tick = 1 秒；用 {@link Locale#ROOT} 格式化，避免某些语言把小数点写成逗号。</p>
     */
    private static String repairIntervalSeconds() {
        int ticks = IndustryConfig.armorSelfRepairIntervalTicks();
        if (ticks % 20 == 0) {
            return Integer.toString(ticks / 20);
        }
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0D);
    }
}
