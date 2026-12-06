package com.suwako.northstarplanetaddon.industry.alloy;

import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 宇宙合金装备的统一判定（PLAN §2.6，需求 §3.2.3）。
 *
 * <p>两个事件（{@code AlloyArmorEvents} 的自愈 / 闪避、{@code CosmicGravityEvents} 的引力）
 * 都只用这里的口径，避免同一个「是不是宇宙合金」的判断在不同文件里写歪。</p>
 *
 * <p>判定口径（二选一，这里的选择与理由）：</p>
 * <ul>
 *   <li><b>护甲</b>：{@code ArmorItem} 且材质 {@code Holder#value() == COSMIC_ALLOY.get()}。
 *       与工程既有的 {@code venus/combat/ArmorSetBonus#countPieces} 完全一致；比按物品成员判定更宽，
 *       但本模组只有这四件用该材质，语义等价。</li>
 *   <li><b>工具 / 剑</b>：按<b>注册物品成员</b>判定（{@link ModItems} 里的五个 {@code DeferredItem}），
 *       不用 {@code TieredItem#getTier()} —— 前者不依赖 1.21.x 里 Tier 相关类的变动，
 *       且「未来新增的宇宙合金工具必须显式加进这里」正是想要的行为。</li>
 * </ul>
 */
public final class CosmicAlloyGear {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private CosmicAlloyGear() {
    }

    /** 是不是宇宙合金护甲（头盔 / 胸甲 / 护腿 / 靴子中的任意一件）。 */
    public static boolean isArmor(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof ArmorItem armor
                && armor.getMaterial().value() == ModAlloyMaterials.COSMIC_ALLOY.get();
    }

    /** 是不是宇宙合金剑。 */
    public static boolean isSword(ItemStack stack) {
        return stack.getItem() == ModItems.COSMIC_ALLOY_SWORD.get();
    }

    /** 是不是宇宙合金工具（剑 / 镐 / 斧 / 锹 / 锄 之一）。 */
    public static boolean isTool(ItemStack stack) {
        Item item = stack.getItem();
        return item == ModItems.COSMIC_ALLOY_SWORD.get()
                || item == ModItems.COSMIC_ALLOY_PICKAXE.get()
                || item == ModItems.COSMIC_ALLOY_AXE.get()
                || item == ModItems.COSMIC_ALLOY_SHOVEL.get()
                || item == ModItems.COSMIC_ALLOY_HOE.get();
    }

    /** 四件护甲槽是否全是宇宙合金装备。 */
    public static boolean wearsFullSet(LivingEntity entity) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!isArmor(entity.getItemBySlot(slot))) {
                return false;
            }
        }
        return true;
    }
}
