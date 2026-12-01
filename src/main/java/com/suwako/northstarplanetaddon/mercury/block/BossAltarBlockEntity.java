package com.suwako.northstarplanetaddon.mercury.block;

import com.suwako.northstarplanetaddon.mercury.registry.MNABlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Boss 祭坛的方块实体 —— 只存一件事：<b>召唤冷却的截止游戏刻</b>。
 *
 * <p>为什么不用静态 Map：祭坛是玩家摆在地图上的方块，冷却必须跟着存档走，
 * 重启服务器后冷却中的祭坛不应该立刻又能召唤。这里不挂 ticker（没有需要逐刻推进的东西），
 * 剩余时间在右键时按 {@code level.getGameTime()} 现算。</p>
 */
public class BossAltarBlockEntity extends BlockEntity {

    private long cooldownUntil;

    public BossAltarBlockEntity(BlockPos pos, BlockState state) {
        super(MNABlockEntities.BOSS_ALTAR.get(), pos, state);
    }

    /** 剩余冷却 tick（0 = 可以召唤）。 */
    public long remaining(long gameTime) {
        return Math.max(0L, this.cooldownUntil - gameTime);
    }

    public void setCooldown(long untilGameTime) {
        this.cooldownUntil = untilGameTime;
        this.setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("CooldownUntil", this.cooldownUntil);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.cooldownUntil = tag.getLong("CooldownUntil");
    }
}
