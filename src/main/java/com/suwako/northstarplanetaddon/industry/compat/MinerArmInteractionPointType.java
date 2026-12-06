package com.suwako.northstarplanetaddon.industry.compat;

import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import com.suwako.northstarplanetaddon.industry.block.PureMinerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 纯净集矿器的机械动力臂交互点类型（PLAN §4.5）。
 *
 * <p>Create 6.0.10 <b>没有</b>「任意带 {@code IItemHandler} 的方块都能被动力臂操作」的通用回退：
 * 动力臂只在 {@code CreateBuiltInRegistries.ARM_INTERACTION_POINT_TYPE} 这个白名单里
 * 按 {@code getPriority()} 从高到低找第一个 {@code canCreatePoint} 为真的类型。
 * 因此要让动力臂能绑定集矿器并自动填装钻头，必须注册自己的类型。</p>
 *
 * <p>单体 1×1×1：整台机器只有一个方块实体，交互点用 {@code Direction.UP} 上下文查
 * {@code Capabilities.ItemHandler.BLOCK}（已核实 {@code ArmInteractionPoint#getHandler}），
 * 直接落到这一格即可查到组合 handler。</p>
 */
public class MinerArmInteractionPointType extends ArmInteractionPointType {

    @Override
    public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof PureMinerBlock;
    }

    @Nullable
    @Override
    public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) {
        // 通用交互点即可：插入走 ItemHandlerHelper.insertItem(handler, ...)，
        // 提取按槽位号查询组合 handler；槽 0 钻头只允许插入、不允许外部抽出，
        // 槽 1–3 缓存才是对外产出（见 PureMinerBlockEntity 的 combinedInv）。
        return new ArmInteractionPoint(this, level, pos, state);
    }
}
