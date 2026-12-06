package com.suwako.northstarplanetaddon.industry.registry;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 工业线流体。
 *
 * <p>月华萃取液 {@code lunar_extract}：still + flowing 两个 {@link Fluid}、一个
 * {@link ModFluidTypes#LUNAR_EXTRACT}。需求未要求桶与流体方块，所以既不注册桶也不注册方块 ——
 * 机械动力管道能传即可。</p>
 */
public final class ModFluids {

    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, IndustryModule.NAMESPACE);

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LUNAR_EXTRACT =
            FLUIDS.register("lunar_extract", () -> new BaseFlowingFluid.Source(properties()));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> LUNAR_EXTRACT_FLOWING =
            FLUIDS.register("lunar_extract_flowing", () -> new BaseFlowingFluid.Flowing(properties()));

    private ModFluids() {
    }

    /** 没有桶 / 没有方块，只挂流体类型与 still/flowing 两个键。 */
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(ModFluidTypes.LUNAR_EXTRACT, LUNAR_EXTRACT, LUNAR_EXTRACT_FLOWING)
                .slopeFindDistance(4)
                .levelDecreasePerBlock(1)
                .tickRate(10);
    }
}
