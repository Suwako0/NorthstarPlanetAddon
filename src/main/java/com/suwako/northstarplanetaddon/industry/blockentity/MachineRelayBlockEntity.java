package com.suwako.northstarplanetaddon.industry.blockentity;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.MachineOwner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 两格高机器「非宿主那半」的动能中继。
 *
 * <p>Create 的传动逐格传播，相邻方块必须是 {@code KineticBlockEntity} 才接得上。钛离心机 /
 * 纯净集矿器只有下半格有方块实体（物品、缓存、动力臂锚点都在那里），于是把轴接到上半格时
 * 完全没有反应。本类补上这一点：</p>
 * <ul>
 *   <li>它是真正的 {@link KineticBlockEntity}，所以轴/齿轮接在这一格上能正常转动；</li>
 *   <li>每 tick 把自身速度推给下面的 {@link MachineOwner}（{@code <= 0} 表示这侧没动力）；</li>
 *   <li>能力查询代理到宿主，这样漏斗/管道对着上半格也能用；</li>
 *   <li>应力只由「正在转动的这一侧」承担：宿主在转时中继报 0，反之亦然。</li>
 * </ul>
 */
public class MachineRelayBlockEntity extends KineticBlockEntity {

    public MachineRelayBlockEntity(BlockPos pos, BlockState state) {
        super(com.suwako.northstarplanetaddon.industry.registry.ModBlockEntities.MACHINE_RELAY.get(), pos, state);
    }

    @Override
    public void addBehaviours(java.util.List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) {
            return;
        }
        MachineOwner owner = owner();
        if (owner != null) {
            owner.acceptRelayedSpeed(getSpeed());
        }
    }

    /** 宿主（下方那格的方块实体）。 */
    @Nullable
    private MachineOwner owner() {
        if (level == null) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(worldPosition.below());
        return be instanceof MachineOwner machine ? machine : null;
    }

    /** 宿主在转的话，应力算宿主那份，这里报 0，避免两格重复收费。 */
    @Override
    public float calculateStressApplied() {
        MachineOwner owner = owner();
        if (owner != null && Math.abs(owner.ownSpeed()) > 0.001F) {
            this.lastStressApplied = 0.0F;
            return 0.0F;
        }
        return super.calculateStressApplied();
    }

    // ---------------------------------------------------------------- 能力代理

    @Nullable
    public IItemHandler itemHandler() {
        MachineOwner owner = owner();
        return owner == null ? null : owner.itemHandler();
    }

    @Nullable
    public IFluidHandler fluidHandler() {
        MachineOwner owner = owner();
        return owner == null ? null : owner.fluidHandler();
    }
}
