package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.recipe.CentrifugingRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 工业线配方类型与序列化器（PLAN §2.4）。
 *
 * <p>1.21.1 的 {@code RecipeSerializer} 只有 {@code codec()} / {@code streamCodec()} 两个方法，
 * 都来自 {@link CentrifugingRecipe} 自己的 MapCodec + StreamCodec。</p>
 */
public final class ModRecipes {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, IndustryModule.NAMESPACE);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZER =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, IndustryModule.NAMESPACE);

    /** 钛离心机配方类型，注册名 {@code centrifuging}。 */
    public static final DeferredHolder<RecipeType<?>, RecipeType<CentrifugingRecipe>> CENTRIFUGING_TYPE =
            RECIPE_TYPES.register("centrifuging", () -> new RecipeType<CentrifugingRecipe>() {
                @Override
                public String toString() {
                    return IndustryModule.NAMESPACE + ":centrifuging";
                }
            });

    /** 钛离心机配方序列化器，注册名 {@code centrifuging}。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CentrifugingRecipe>> CENTRIFUGING_SERIALIZER =
            RECIPE_SERIALIZER.register("centrifuging", () -> new RecipeSerializer<CentrifugingRecipe>() {
                @Override
                public com.mojang.serialization.MapCodec<CentrifugingRecipe> codec() {
                    return CentrifugingRecipe.CODEC;
                }

                @Override
                public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,
                        CentrifugingRecipe> streamCodec() {
                    return CentrifugingRecipe.STREAM_CODEC;
                }
            });

    private ModRecipes() {
    }
}
