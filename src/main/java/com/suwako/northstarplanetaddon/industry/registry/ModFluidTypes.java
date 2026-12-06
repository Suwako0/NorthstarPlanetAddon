package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 工业线流体类型。
 *
 * <p>月华萃取液：密度略高于水、流速偏慢（离心出来的重质液体），
 * {@code descriptionId} 用 PLAN §2.7 的 {@code fluid.northstar_planet_addon.lunar_extract}。</p>
 */
public final class ModFluidTypes {

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, IndustryModule.NAMESPACE);

    public static final DeferredHolder<FluidType, FluidType> LUNAR_EXTRACT =
            FLUID_TYPES.register("lunar_extract", () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid." + IndustryModule.NAMESPACE + ".lunar_extract")
                    // 需求 3.2.2：离心出来的液体，密度/黏度按「与水相当、略稠」取值。
                    .density(1000)
                    .viscosity(1200)
                    .temperature(300)
                    // 可选表现：微微发光的月华色液体（需求 3.2.2 未强制，PLAN §2.7 允许）。
                    .lightLevel(6)));

    private ModFluidTypes() {
    }
}
