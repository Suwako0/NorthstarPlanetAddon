package com.suwako.northstarplanetaddon.venus.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 金星世界级持久状态（WP-6.4）：云鲸击杀解锁 + 硫酸季风的计时锚点。
 *
 * <p>为什么必须落盘：这两件东西都是「一次性解锁 / 跨重载延续」的语义 ——</p>
 * <ul>
 *   <li>{@code nepheleDefeated}：击败涅斐勒之后玩家才被允许从云海穿云下潜到
 *       {@code northstar:venus} 地表。放在静态字段里，服务器一重启权限就丢了，
 *       玩家会被云海重新弹回，等于进度清零。</li>
 *   <li>{@code monsoonEnd / nextMonsoonRoll}：季风是按游戏时间算的，重启后从 0 重来
 *       会让「气压计预报下一次季风」说谎。</li>
 * </ul>
 *
 * <p>存在<b>主世界</b>的 {@code DimensionDataStorage} 里：季风与解锁是整个世界（跨维度）的唯一状态，
 * 挂到某一个金星维度上会在该维度未加载时读不到。</p>
 */
public final class VenusWorldState extends SavedData {

    private static final String DATA_NAME = "northstar_planet_addon_venus_world";

    private static final String KEY_NEPHELE = "NepheleDefeated";
    private static final String KEY_MONSOON_END = "MonsoonEndGameTime";
    private static final String KEY_NEXT_ROLL = "NextMonsoonRollGameTime";
    private static final String KEY_APHRODITE_FIRST = "AphroditeFirstKillDone";

    private boolean nepheleDefeated;
    private boolean aphroditeFirstKillDone;
    private long monsoonEndGameTime;
    private long nextMonsoonRollGameTime;

    public static VenusWorldState get(ServerLevel anyLevel) {
        return anyLevel.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(VenusWorldState::new, VenusWorldState::load),
                DATA_NAME);
    }

    private static VenusWorldState load(CompoundTag tag, HolderLookup.Provider registries) {
        VenusWorldState state = new VenusWorldState();
        state.nepheleDefeated = tag.getBoolean(KEY_NEPHELE);
        state.aphroditeFirstKillDone = tag.getBoolean(KEY_APHRODITE_FIRST);
        state.monsoonEndGameTime = tag.getLong(KEY_MONSOON_END);
        state.nextMonsoonRollGameTime = tag.getLong(KEY_NEXT_ROLL);
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean(KEY_NEPHELE, this.nepheleDefeated);
        tag.putBoolean(KEY_APHRODITE_FIRST, this.aphroditeFirstKillDone);
        tag.putLong(KEY_MONSOON_END, this.monsoonEndGameTime);
        tag.putLong(KEY_NEXT_ROLL, this.nextMonsoonRollGameTime);
        return tag;
    }

    // ------------------------------------------------------------------ 云鲸解锁

    /** 是否已经击败过涅斐勒（= 允许穿云下潜到金星地表）。 */
    public boolean isNepheleDefeated() {
        return this.nepheleDefeated;
    }

    public void setNepheleDefeated(boolean defeated) {
        if (this.nepheleDefeated != defeated) {
            this.nepheleDefeated = defeated;
            this.setDirty();
        }
    }

    // ------------------------------------------------------------------ 首杀保底
    /** 阿佛洛狄忒是否已经被首杀过（首杀 100% 掉启明星核，之后回到概率掉落）。 */
    public boolean isAphroditeFirstKillDone() {
        return this.aphroditeFirstKillDone;
    }

    public void setAphroditeFirstKillDone(boolean done) {
        if (this.aphroditeFirstKillDone != done) {
            this.aphroditeFirstKillDone = done;
            this.setDirty();
        }
    }

    // ------------------------------------------------------------------ 季风
    public long monsoonEndGameTime() {
        return this.monsoonEndGameTime;
    }

    public void setMonsoonEndGameTime(long gameTime) {
        this.monsoonEndGameTime = gameTime;
        this.setDirty();
    }

    public long nextMonsoonRollGameTime() {
        return this.nextMonsoonRollGameTime;
    }

    public void setNextMonsoonRollGameTime(long gameTime) {
        this.nextMonsoonRollGameTime = gameTime;
        this.setDirty();
    }
}
