package com.suwako.northstarplanetaddon.venus.registry;

import com.suwako.northstarplanetaddon.venus.VenusModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Sulfuric acid fluid (design chapter 8 / 12.4).
 *
 * <p>Self-contained: no third-party fluid dependency. The acid damages entities that
 * are not acid-proof through the {@code #northstar_planet_addon:acid} damage tag chain, and the
 * acid pump (see {@code AcidPumpBlock}) extracts it into buckets.</p>
 */
public final class ModFluids {

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, VenusModule.NAMESPACE);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, VenusModule.NAMESPACE);

    // 硫酸流体、液体方块与硫酸桶全部改用 Northstar Redux 的 northstar:sulfuric_acid，
    // 本模组不再自带一套（否则会出现两个「硫酸」方块与两个「硫酸桶」）。

    private ModFluids() {
    }
}