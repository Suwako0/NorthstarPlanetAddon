package com.suwako.northstarplanetaddon.venus.item;

import com.suwako.northstarplanetaddon.venus.registry.ModComponents;
import com.suwako.northstarplanetaddon.venus.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 硫火背负罐（{@code sulfur_backpack}）—— 火焰喷射器的"背负系统"。
 *
 * <p>硫火喷射器自身不再存燃料：喷火时从**穿戴在胸甲槽的背负罐**里扣。罐子 2000 mB，
 * 喷火约 100 mB/s，所以一罐 20 秒。手持罐子、另一只手拿硫磺晶体右键可以补充
 * （每颗晶体 +500 mB）。</p>
 *
 * <p>外观由 {@code SulfurBackpackArmorModel} 通过 {@code ArmorDecoLayer} 渲染在玩家背后；
 * 原版护甲层用的是两张 64x32 全透明贴图，所以穿上它不会出现原版甲面。</p>
 */
public class SulfurBackpackItem extends ArmorItem {

    /** 满罐容量（mB）。 */
    public static final int FUEL_CAPACITY = 2000;
    /** 一颗硫磺晶体补多少 mB。 */
    public static final int FUEL_PER_CRYSTAL = 500;

    public SulfurBackpackItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties.component(ModComponents.CHARGE, FUEL_CAPACITY));
    }

    /** 玩家身上穿着的背负罐；没穿返回 {@link ItemStack#EMPTY}。 */
    public static ItemStack worn(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof SulfurBackpackItem ? chest : ItemStack.EMPTY;
    }

    /** 剩余燃料；没穿时返回 -1。 */
    public static int fuelOf(Player player) {
        ItemStack pack = worn(player);
        return pack.isEmpty() ? -1 : pack.getOrDefault(ModComponents.CHARGE, 0);
    }

    /** 扣燃料（不会扣成负数）。 */
    public static void consume(Player player, int amount) {
        ItemStack pack = worn(player);
        if (pack.isEmpty()) {
            return;
        }
        pack.set(ModComponents.CHARGE, Math.max(0, pack.getOrDefault(ModComponents.CHARGE, 0) - amount));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pack = player.getItemInHand(hand);
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack additive = player.getItemInHand(other);
        if (!additive.is(ModItems.SULFUR_CRYSTAL.get())) {
            // WP-6.2：默认分支必须交回给底层（ArmorItem / IItemExtension 的右键穿戴），
            // 原来直接 pass 会让「手持背负罐右键」这一下被吞掉，罐子永远穿不上。
            return super.use(level, player, hand);
        }
        int fuel = pack.getOrDefault(ModComponents.CHARGE, 0);
        if (fuel >= FUEL_CAPACITY) {
            return InteractionResultHolder.fail(pack);
        }
        if (!level.isClientSide) {
            pack.set(ModComponents.CHARGE, Math.min(FUEL_CAPACITY, fuel + FUEL_PER_CRYSTAL));
            additive.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(pack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int fuel = stack.getOrDefault(ModComponents.CHARGE, 0);
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.sulfur_backpack.fuel", fuel, FUEL_CAPACITY)
                .withStyle(fuel > 0 ? ChatFormatting.GOLD : ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.northstar_planet_addon.sulfur_backpack.hint")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
