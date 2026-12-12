package com.suwako.northstarplanetaddon.industry.shuttle.integration;

import com.lightning.northstar.accessor.NorthstarLevel;
import com.lightning.northstar.contraption.FuelType;
import com.lightning.northstar.contraption.rocket.FuelCost;
import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageWrapper;
import com.simibubi.create.foundation.fluid.FluidHelper;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Northstar 燃料适配层。
 *
 * <p>三条硬规则：</p>
 * <ol>
 *   <li>燃料是否合法、{@code gj_per_mb} 多少，全部来自 Northstar 的
 *       {@link FuelType#getFuelType(Fluid)} 缓存（数据包重载后 Northstar 会重建缓存）；</li>
 *   <li>航段需求一律调用 {@link RocketContraption#calculateRequiredFuel}，
 *       <b>不复制公式</b>；</li>
 *   <li>不允许混合燃料：火箭里已经有一种合法燃料时只补同一种。</li>
 * </ol>
 *
 * <p>单位：{@code gj_per_mb} 是“每 mB 提供的 gJ”，需求 {@code FuelCost#total()} 的单位是 gJ。
 * 因此 {@code requiredMb = ceil(requiredGj / gjPerMb)}，<b>绝不把 gJ 当 mB</b>。</p>
 */
public final class NorthstarFuelAdapter {

    private NorthstarFuelAdapter() {
    }

    /** 是否为 Northstar 认可的火箭燃料（必须 {@code gj_per_mb > 0}）。 */
    @Nullable
    public static FuelType fuelTypeOf(@Nullable Fluid fluid) {
        if (fluid == null) {
            return null;
        }
        Fluid still = FluidHelper.convertToStill(fluid);
        FuelType type = FuelType.getFuelType(still);
        if (type == null || Mth.equal(type.gjPerMb(), 0f) || type.gjPerMb() < 0f) {
            return null;
        }
        return type;
    }

    public static boolean isValidRocketFuel(@Nullable FluidStack stack) {
        return stack != null && !stack.isEmpty() && fuelTypeOf(stack.getFluid()) != null;
    }

    /** 归一化到 still 流体，保证与 Northstar 燃料缓存键一致。 */
    @Nullable
    public static Fluid canonicalFluid(@Nullable Fluid fluid) {
        return fluid == null ? null : FluidHelper.convertToStill(fluid);
    }

    // ------------------------------------------------------------------ 火箭储罐读取

    @Nullable
    private static MountedFluidStorageWrapper fluids(RocketContraption contraption) {
        return contraption.getStorage().getFluids();
    }

    /** 火箭里已有的、Northstar 认可的燃料种类集合（正常应有 0 或 1 种）。 */
    public static Set<Fluid> storedFuelTypes(RocketContraption contraption) {
        Set<Fluid> result = new LinkedHashSet<>();
        MountedFluidStorageWrapper fluids = fluids(contraption);
        if (fluids == null) {
            return result;
        }
        for (int tank = 0; tank < fluids.getTanks(); tank++) {
            FluidStack stack = fluids.getFluidInTank(tank);
            if (stack.isEmpty()) {
                continue;
            }
            Fluid still = canonicalFluid(stack.getFluid());
            if (still != null && fuelTypeOf(still) != null) {
                result.add(still);
            }
        }
        return result;
    }

    /** 火箭里某种燃料的总量（mB）。 */
    public static int storedMb(RocketContraption contraption, @Nullable Fluid fluid) {
        if (fluid == null) {
            return 0;
        }
        Fluid still = canonicalFluid(fluid);
        MountedFluidStorageWrapper fluids = fluids(contraption);
        if (fluids == null || still == null) {
            return 0;
        }
        int total = 0;
        for (int tank = 0; tank < fluids.getTanks(); tank++) {
            FluidStack stack = fluids.getFluidInTank(tank);
            if (!stack.isEmpty() && canonicalFluid(stack.getFluid()) == still) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** 火箭储罐还能容纳多少该燃料（mB）。用于区分“缓存没液”和“火箭装不下”。 */
    public static int freeCapacityFor(RocketContraption contraption, @Nullable Fluid fluid) {
        return freeCapacityFor(fluids(contraption), fluid);
    }

    /**
     * 与 {@link #freeCapacityFor(RocketContraption, Fluid)} 相同，但直接接收已解析的火箭流体能力。
     *
     * <p>抽出来是为了让「氧气罐不算可加油容量」这条规则可以被单测/GameTest 直接验证
     * （不需要真的组装一艘火箭）。生产路径仍然走上面那个重载。</p>
     */
    public static int freeCapacityFor(@Nullable IFluidHandler fluids, @Nullable Fluid fluid) {
        if (fluid == null) {
            return 0;
        }
        Fluid still = canonicalFluid(fluid);
        if (fluids == null || still == null) {
            return 0;
        }
        FluidStack probe = new FluidStack(still, 1);
        int total = 0;
        for (int tank = 0; tank < fluids.getTanks(); tank++) {
            if (!fluids.isFluidValid(tank, probe)) {
                continue;
            }
            FluidStack current = fluids.getFluidInTank(tank);
            // 罐里装着别的液体（典型例子：火箭自带的氧气罐 / 氧气罐装的是 northstar:oxygen）
            // 就**不能**算作可用容量：既不能混装，也灌不进去。旧实现把它当成“整罐空着”，
            // 于是接口一直以为火箭还差很多油、每 tick 尝试转移却 0 进展 → 自动加油永远不满足。
            if (!current.isEmpty() && canonicalFluid(current.getFluid()) != still) {
                continue;
            }
            int used = current.isEmpty() ? 0 : current.getAmount();
            total += Math.max(0, fluids.getTankCapacity(tank) - used);
        }
        return total;
    }

    // ------------------------------------------------------------------ 需求计算

    /**
     * 原生航段燃料需求（gJ）。
     *
     * @param roundTrip {@code true} 时返回“去 + 回”两段之和（始发站要给一整趟往返备油）；
     *                  {@code false} 时只算 {@code from → to} 这一段。
     * @return 任何一步拿不到星球/维度数据都返回 {@link Float#NaN}，调用方必须据此拒绝起飞。
     */
    public static float requiredEnergyGj(RocketContraption contraption, ServerLevel from, ServerLevel to,
                                         boolean roundTrip) {
        var planetFrom = ((NorthstarLevel) from).northstar$planet();
        var planetTo = ((NorthstarLevel) to).northstar$planet();
        if (planetFrom == null || planetTo == null) {
            return Float.NaN;
        }

        FuelCost outbound = contraption.calculateRequiredFuel(
                planetFrom, ((NorthstarLevel) from).northstar$dimension(),
                planetTo, ((NorthstarLevel) to).northstar$dimension());
        float total = outbound.total();
        if (roundTrip) {
            // 返程必须再调一次原生计算：起点/终点反过来，着陆重力与轨道距离都不同。
            FuelCost inbound = contraption.calculateRequiredFuel(
                    planetTo, ((NorthstarLevel) to).northstar$dimension(),
                    planetFrom, ((NorthstarLevel) from).northstar$dimension());
            total += inbound.total();
        }
        return Float.isFinite(total) ? total : Float.NaN;
    }

    /** 单段需求（向后兼容的便捷入口）。 */
    public static float requiredEnergyGj(RocketContraption contraption, ServerLevel from, ServerLevel to) {
        return requiredEnergyGj(contraption, from, to, false);
    }

    /**
     * 只按“把储罐加满”算的计划，<b>不需要目的地</b>。
     *
     * <p>用于“火箭刚绑定、端点还没配齐 / 航线还没启用”时，只要它停在加注接口上就先补满油。
     * 目标量 = 当前 + 该燃料的可用剩余容量；{@code requiredMb/minimumMb} 记为 0。</p>
     */
    public static FuelPlan topOffPlan(RocketContraption contraption, @Nullable Fluid preferredFuel) {
        if (contraption.infiniteFuel) {
            return new FuelPlan(0, 0, 0, 0, null, ShuttleError.NONE, true, false);
        }

        Set<Fluid> stored = storedFuelTypes(contraption);
        if (stored.size() > 1) {
            return FuelPlan.failed(ShuttleError.FUEL_TYPE_MISMATCH);
        }

        Fluid selected = stored.isEmpty() ? canonicalFluid(preferredFuel) : stored.iterator().next();
        if (selected == null || fuelTypeOf(selected) == null) {
            return FuelPlan.failed(ShuttleError.NO_VALID_FUEL);
        }

        int currentMb = storedMb(contraption, selected);
        int freeCapacity = freeCapacityFor(contraption, selected);
        return new FuelPlan(currentMb, currentMb + freeCapacity, 0, 0,
                new FluidStack(selected, 1), ShuttleError.NONE, freeCapacity <= 0, false);
    }

    /**
     * Northstar 原生口径的“油够不够”（不含安全系数），用于区分
     * “油不够 → 继续等加注”和“结构不达标 → 报错停下”。
     */
    public static boolean nativeFuelSufficient(RocketContraption contraption, ServerLevel from, ServerLevel to,
                                               boolean roundTrip) {
        if (contraption.infiniteFuel) {
            return true;
        }
        float energy = requiredEnergyGj(contraption, from, to, roundTrip);
        if (Float.isNaN(energy)) {
            return false;
        }
        return contraption.calculateAvailableFuel() >= energy;
    }

    /**
     * 计算本程的加注计划。{@code preferredFuel} 是接口缓存罐里的燃料（火箭自身没有燃料时优先采用）。
     *
     * @param reservePercent 应急余量（%）：起飞门槛 = 需求 + 需求 × 该值。
     * @param roundTrip      {@code true} 时需求按“去 + 回”两段求和（始发站一侧）。
     * @param requireFull    {@code true} 时“达标”还要求储罐已经加满（始发站：加满才走）。
     *                       远端没有加油能力，只能按“够不够”判，不能要求加满。
     */
    public static FuelPlan plan(RocketContraption contraption, ServerLevel from, ServerLevel to,
                                int reservePercent, boolean roundTrip, boolean requireFull,
                                @Nullable Fluid preferredFuel) {
        if (contraption.infiniteFuel) {
            return new FuelPlan(0, 0, 0, 0, null, ShuttleError.NONE, true, false);
        }

        Set<Fluid> stored = storedFuelTypes(contraption);
        if (stored.size() > 1) {
            // 火箭里已经混了两种合法燃料：Northstar 会按顺序消耗，但效率/航段预算不可预测，禁止继续加注。
            return FuelPlan.failed(ShuttleError.FUEL_TYPE_MISMATCH);
        }

        Fluid selected = stored.isEmpty() ? canonicalFluid(preferredFuel) : stored.iterator().next();
        if (selected == null || fuelTypeOf(selected) == null) {
            return FuelPlan.failed(ShuttleError.NO_VALID_FUEL);
        }

        float energy = requiredEnergyGj(contraption, from, to, roundTrip);
        if (Float.isNaN(energy)) {
            return FuelPlan.failed(ShuttleError.FUEL_CALCULATION_FAILED);
        }

        FuelType type = fuelTypeOf(selected);
        if (type == null || type.gjPerMb() <= 0f) {
            return FuelPlan.failed(ShuttleError.NO_VALID_FUEL);
        }

        int requiredMb = Mth.ceil(energy / type.gjPerMb());
        // 应急余量：到达另一端时罐里至少还要剩下「本程需求 × 百分比」。
        // 于是起飞门槛 = 本程需求 + 余量。加注目标仍然是“加满储罐”，余量只是门槛。
        int reserveMb = Mth.ceil(requiredMb * Math.max(0, reservePercent) / 100.0f);
        int minimumMb = requiredMb + reserveMb;

        int currentMb = storedMb(contraption, selected);
        int freeCapacity = freeCapacityFor(contraption, selected);
        int capacityTotal = currentMb + freeCapacity;

        // 加注策略：把火箭流体储罐**塞满**，而不是刚好够这一次飞行。
        // 于是“目标量”= 当前 + 剩余可用容量；达标条件 = 不低于起飞门槛（+ 始发站要求已加满）。
        int targetMb = capacityTotal;
        boolean capacityInsufficient = capacityTotal < minimumMb;
        boolean satisfied = currentMb >= minimumMb && (!requireFull || freeCapacity <= 0);

        return new FuelPlan(currentMb, targetMb, requiredMb, minimumMb, new FluidStack(selected, 1),
                ShuttleError.NONE, satisfied, capacityInsufficient);
    }

    /**
     * 单程燃料计划快照。
     *
     * @param currentMb            火箭当前该燃料存量（mB）
     * @param targetMb             加注目标：{@code currentMb + 可用剩余容量}（即把储罐塞满）
     * @param requiredMb           Northstar 原生需求直接换算出的量（mB），便于界面展示
     * @param minimumMb            乘过安全系数的起飞门槛（mB）
     * @param fuelProbe            选中的燃料（数量固定为 1，仅用于识别流体）
     * @param error                计划失败原因
     * @param satisfied            储罐已无空位且存量不低于 {@code minimumMb}
     * @param capacityInsufficient 储罐全部容量仍低于起飞门槛
     */
    public record FuelPlan(
            int currentMb,
            int targetMb,
            int requiredMb,
            int minimumMb,
            @Nullable FluidStack fuelProbe,
            ShuttleError error,
            boolean satisfied,
            boolean capacityInsufficient
    ) {

        public static FuelPlan failed(ShuttleError error) {
            return new FuelPlan(0, 0, 0, 0, null, error, false, false);
        }

        public boolean ok() {
            return error == ShuttleError.NONE;
        }

        @Nullable
        public Fluid fuel() {
            return fuelProbe == null ? null : fuelProbe.getFluid();
        }

        public int missingMb() {
            return Math.max(0, targetMb - currentMb);
        }
    }
}
