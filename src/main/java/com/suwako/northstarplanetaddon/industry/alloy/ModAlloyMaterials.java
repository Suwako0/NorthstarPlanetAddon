package com.suwako.northstarplanetaddon.industry.alloy;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import com.suwako.northstarplanetaddon.industry.registry.ModTags;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

/**
 * 宇宙合金的护甲材质与工具等级（PLAN §2.6）。
 *
 * <p>1.21.1 的 {@code ArmorMaterial} 是记录，必须注册进 {@code Registries.ARMOR_MATERIAL}；
 * {@code ArmorItem} 收的是 {@code Holder<ArmorMaterial>}，{@link DeferredHolder} 就是 Holder。</p>
 *
 * <p>贴图层：{@code textures/models/armor/cosmic_alloy_layer_1.png}（外层）与
 * {@code _layer_2.png}（内层 / 护腿）。</p>
 */
public final class ModAlloyMaterials {

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, IndustryModule.NAMESPACE);

    /** 宇宙合金护甲：护甲 3/9/7/3，韧性 3.5，击退抗性 0.125/件，附魔能力 18。 */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> COSMIC_ALLOY =
            ARMOR_MATERIALS.register("cosmic_alloy", () -> new ArmorMaterial(
                    defense(3, 9, 7, 3, 11),
                    18,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(ModItems.COSMIC_ALLOY_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(IndustryModule.id("cosmic_alloy"))),
                    3.5F,
                    0.125F));

    /** 宇宙合金工具等级：耐久 2400 / 速度 10.0 / 额外伤害 4.0 / 附魔能力 18。 */
    public static final Tier COSMIC_ALLOY_TIER = new CosmicAlloyTier();

    private ModAlloyMaterials() {
    }

    private static EnumMap<ArmorItem.Type, Integer> defense(int helmet, int chestplate, int leggings,
                                                            int boots, int body) {
        EnumMap<ArmorItem.Type, Integer> map = new EnumMap<>(ArmorItem.Type.class);
        map.put(ArmorItem.Type.HELMET, helmet);
        map.put(ArmorItem.Type.CHESTPLATE, chestplate);
        map.put(ArmorItem.Type.LEGGINGS, leggings);
        map.put(ArmorItem.Type.BOOTS, boots);
        map.put(ArmorItem.Type.BODY, body);
        return map;
    }

    /** 工具等级（需求 §3.2：什么都能挖）。 */
    private static final class CosmicAlloyTier implements Tier {

        @Override
        public int getUses() {
            return 2400;
        }

        @Override
        public float getSpeed() {
            return 10.0F;
        }

        @Override
        public float getAttackDamageBonus() {
            return 4.0F;
        }

        /** 空标签 = 没有「挖不动 / 不掉落」的方块，等级 5 &gt; 下界合金 4。 */
        @Override
        public TagKey<Block> getIncorrectBlocksForDrops() {
            return ModTags.Blocks.INCORRECT_FOR_COSMIC_ALLOY_TOOL;
        }

        @Override
        public int getEnchantmentValue() {
            return 18;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(ModItems.COSMIC_ALLOY_INGOT.get());
        }
    }
}
