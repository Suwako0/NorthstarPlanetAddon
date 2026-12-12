package com.suwako.northstarplanetaddon.industry.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.suwako.northstarplanetaddon.industry.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 钛离心机配方（PLAN §2.4 冻结契约）。
 *
 * <p>物品输入 + 可选流体输出 + 可选物品输出；{@code requiresVacuum} 表示必须处在真空里才能加工。
 * JSON 路径：{@code data/northstar_planet_addon/recipe/centrifuging/*.json}（1.21 单数目录）。</p>
 */
public record CentrifugingRecipe(
        Ingredient input,
        int inputCount,
        FluidStack fluidOutput,
        ItemStack itemOutput,
        int processingTime,
        boolean requiresVacuum) implements Recipe<SingleRecipeInput> {

    public static final MapCodec<CentrifugingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(CentrifugingRecipe::input),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("input_count", 1)
                            .forGetter(CentrifugingRecipe::inputCount),
                    FluidStack.OPTIONAL_CODEC.optionalFieldOf("fluid_output", FluidStack.EMPTY)
                            .forGetter(CentrifugingRecipe::fluidOutput),
                    ItemStack.OPTIONAL_CODEC.optionalFieldOf("item_output", ItemStack.EMPTY)
                            .forGetter(CentrifugingRecipe::itemOutput),
                    ExtraCodecs.POSITIVE_INT.fieldOf("processing_time")
                            .forGetter(CentrifugingRecipe::processingTime),
                    Codec.BOOL.optionalFieldOf("requires_vacuum", false).forGetter(CentrifugingRecipe::requiresVacuum))
            .apply(instance, CentrifugingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CentrifugingRecipe> STREAM_CODEC = StreamCodec.of(
            (buf, recipe) -> {
                Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.input());
                ByteBufCodecs.VAR_INT.encode(buf, recipe.inputCount());
                FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, recipe.fluidOutput());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, recipe.itemOutput());
                ByteBufCodecs.VAR_INT.encode(buf, recipe.processingTime());
                ByteBufCodecs.BOOL.encode(buf, recipe.requiresVacuum());
            },
            buf -> new CentrifugingRecipe(
                    Ingredient.CONTENTS_STREAM_CODEC.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    FluidStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf)));

    /**
     * 只比较物品种类：<b>数量由机器检查</b>（需求 3.1.3「每次配方处理消耗配方指定数量的输入物品」，
     * 所以 {@code inputCount} 不能在 {@code Ingredient} 语义里表达，也就不能在这里匹配）。
     *
     * <p>{@code requiresVacuum} 同样不在这里判定：配方本身不认识世界坐标，
     * 真空由 {@code TitaniumCentrifugeBlockEntity} 用 {@code VacuumApi.isVacuum} 检查。</p>
     */
    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        if (input == null || inputCount <= 0) {
            return false;
        }
        ItemStack stack = input.getItem(0);
        return !stack.isEmpty() && this.input.test(stack);
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return itemOutput.copy();
    }

    /** 不是「特殊」配方：让配方书 / JEI 能把它当作可展示的合成配方处理。 */
    @Override
    public boolean isSpecial() {
        return false;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        // 机器只有一个输入槽，网格尺寸概念不适用。
        return width >= 1 && height >= 1;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return itemOutput;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(input);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.CENTRIFUGING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.CENTRIFUGING_TYPE.get();
    }
}
