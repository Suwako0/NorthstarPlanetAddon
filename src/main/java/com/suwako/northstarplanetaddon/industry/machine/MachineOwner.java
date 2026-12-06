package com.suwako.northstarplanetaddon.industry.machine;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 两格高机器的「宿主」接口：真正干活的那半（下半格）实现它。
 *
 * <p>为什么需要它：Create 的传动是**逐格传播**的——相邻方块必须是 {@code KineticBlockEntity}
 * 才能接上。两格高的机器只在半格上有方块实体时，把轴接到另一半上完全没有反应，玩家会以为
 * 「接不上应力」。所以另半格挂一个 {@link com.suwako.northstarplanetaddon.industry.blockentity.MachineRelayBlockEntity}
 * 作中继：它自己接动能，然后把速度转发给宿主（本接口的 {@link #acceptRelayedSpeed(float)}）。</p>
 */
public interface MachineOwner {

    /** 中继那半把速度推过来（每 tick 调用；0 表示中继那侧没有动力）。 */
    void acceptRelayedSpeed(float speed);

    /** 中继那侧当前的速度（宿主用它算应力归属）。 */
    float relayedSpeed();

    /** 真正生效的转速：自身网络有速度就用自身，否则用中继转发的。 */
    default float effectiveSpeed() {
        float own = ownSpeed();
        if (Math.abs(own) > 0.001F) {
            return own;
        }
        return relayedSpeed();
    }

    /** 方块实体自身的网络速度。 */
    float ownSpeed();

    /** 物品能力（可为 null）。中继那半会把能力查询代理过来。 */
    @Nullable
    IItemHandler itemHandler();

    /** 流体能力（可为 null）。 */
    @Nullable
    IFluidHandler fluidHandler();
}
