package com.suwako.northstarplanetaddon.industry.shuttle.refueling;

import com.lightning.northstar.contraption.rocket.RocketContraption;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageWrapper;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 接口缓存罐 → 火箭原有储罐的流体转移。
 *
 * <p>安全规则（规格书 §6.5）：</p>
 * <ol>
 *   <li>先 {@link IFluidHandler.FluidAction#SIMULATE} 再 {@link IFluidHandler.FluidAction#EXECUTE}；</li>
 *   <li>只对“模拟确认真能接收”的量做真实填充；</li>
 *   <li>扣减量 = 真实接收量（不是模拟量、不是计划量），部分接收时剩余流体留在缓存罐；</li>
 *   <li>整个“填充 + 扣减”在同一个服务端 tick 的同步逻辑内完成，不留中间态。</li>
 * </ol>
 */
public final class RefuelingService {

    private RefuelingService() {
    }

    /**
     * 尝试向火箭转移燃料。
     *
     * @return 实际转移的 mB 数（0 表示这一 tick 没有进展）
     */
    public static int transfer(RefuelingDockBlockEntity dock, RocketContraption contraption,
                               @Nullable Fluid fuel, int missingMb, int maxPerTick) {
        if (fuel == null || missingMb <= 0 || maxPerTick <= 0) {
            return 0;
        }

        FluidStack buffered = dock.bufferedFluid();
        if (buffered.isEmpty() || buffered.getFluid() != fuel) {
            return 0;
        }

        MountedFluidStorageWrapper target = contraption.getStorage().getFluids();
        if (target == null) {
            return 0;
        }

        int planned = Math.min(missingMb, Math.min(maxPerTick, dock.bufferedAmount()));
        if (planned <= 0) {
            return 0;
        }

        int acceptedSimulated = target.fill(new FluidStack(fuel, planned), IFluidHandler.FluidAction.SIMULATE);
        if (acceptedSimulated <= 0) {
            return 0;
        }

        FluidStack drainable = dock.drainForTransfer(new FluidStack(fuel, acceptedSimulated),
                IFluidHandler.FluidAction.SIMULATE);
        int amount = Math.min(acceptedSimulated, drainable.getAmount());
        if (amount <= 0) {
            return 0;
        }

        int moved = target.fill(new FluidStack(fuel, amount), IFluidHandler.FluidAction.EXECUTE);
        if (moved <= 0) {
            return 0;
        }

        FluidStack drained = dock.drainForTransfer(new FluidStack(fuel, moved), IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != moved) {
            // 理论上不会发生：amount 已经过模拟确认。真发生了也绝不二次扣减，只记录诊断。
            IndustryModule.LOGGER.warn("[industry] 加注接口扣减量与真实注入量不一致：预期 {} mB，实际 {} mB（位置 {}）",
                    moved, drained.getAmount(), dock.getBlockPos());
        }

        dock.markFluidChanged();
        // 真有过液才响（节流在方块实体里做），给玩家“正在加油”的反馈。
        dock.playTransferSound();
        return moved;
    }
}
