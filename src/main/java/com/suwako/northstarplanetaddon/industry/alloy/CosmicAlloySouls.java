package com.suwako.northstarplanetaddon.industry.alloy;

import com.suwako.northstarplanetaddon.industry.item.SoulItem;
import com.suwako.northstarplanetaddon.industry.registry.ModComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 宇宙合金装备「魂灵插槽」的读写入口。
 *
 * <p>装备上的组件只存魂灵物品的注册名（{@link ModComponents#SOUL}）；本类负责把它解析成
 * {@link ItemStack} 给界面 / tooltip 使用。后续实现魂灵实际效果时，也从
 * {@link #soulOf(ItemStack)} 读取当前镶嵌的魂灵即可，不需要再碰 NBT 或方块实体。</p>
 */
public final class CosmicAlloySouls {

    /** 有魂灵插槽的四个护甲槽。 */
    public static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private CosmicAlloySouls() {
    }

    /** 装备上镶嵌的魂灵（没有 / 不是宇宙合金装备 / 注册名失效时返回 {@link ItemStack#EMPTY}）。 */
    public static ItemStack soulOf(ItemStack armor) {
        if (!CosmicAlloyGear.isArmor(armor)) {
            return ItemStack.EMPTY;
        }
        ResourceLocation id = armor.get(ModComponents.SOUL);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        return item instanceof SoulItem ? new ItemStack(item) : ItemStack.EMPTY;
    }

    /** 装备的魂灵插槽是否已有魂灵。 */
    public static boolean hasSoul(ItemStack armor) {
        return !soulOf(armor).isEmpty();
    }

    /** 装备的魂灵插槽里是不是指定的那个魂灵。 */
    public static boolean hasSoul(ItemStack armor, Item soulItem) {
        return soulOf(armor).is(soulItem);
    }

    /**
     * 实体当前<b>实际穿着</b>的宇宙合金装备里，是否有任意一件镶嵌了指定魂灵。
     *
     * <p>魂灵效果只在装备真正穿在身上时生效：背包里有魂灵装备不算。</p>
     */
    public static boolean wearsSoul(LivingEntity entity, Item soulItem) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (hasSoul(entity.getItemBySlot(slot), soulItem)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 把魂灵写进装备的插槽。
     *
     * <p>传空栈 = 清空插槽；传非魂灵物品 = 忽略（槽位只接受 {@link SoulItem}）。</p>
     */
    public static void setSoul(ItemStack armor, ItemStack soul) {
        if (!CosmicAlloyGear.isArmor(armor)) {
            return;
        }
        if (soul.isEmpty()) {
            armor.remove(ModComponents.SOUL);
            return;
        }
        if (!(soul.getItem() instanceof SoulItem)) {
            return;
        }
        armor.set(ModComponents.SOUL, BuiltInRegistries.ITEM.getKey(soul.getItem()));
    }

    /** 取下装备上的魂灵并返回它（空槽返回 {@link ItemStack#EMPTY}）。 */
    public static ItemStack removeSoul(ItemStack armor) {
        ItemStack soul = soulOf(armor);
        if (!soul.isEmpty()) {
            armor.remove(ModComponents.SOUL);
        }
        return soul;
    }
}
