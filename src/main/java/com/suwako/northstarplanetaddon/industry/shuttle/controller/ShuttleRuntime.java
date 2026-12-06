package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import com.suwako.northstarplanetaddon.industry.blockentity.RefuelingDockBlockEntity;
import com.suwako.northstarplanetaddon.industry.blockentity.RocketLoadingPlatformBlockEntity;
import com.suwako.northstarplanetaddon.industry.shuttle.data.ShuttleError;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 航线的内存态运行缓存（每 10 tick 刷新一次，不持久化）。
 *
 * <p>存在的意义：把“昂贵的检查”（实体查询、Northstar 原生燃料需求计算）与
 * “每 tick 都要做的推进”（停靠倒计时、按速率注料）分开。</p>
 */
public final class ShuttleRuntime {

    /** 已解析的停靠火箭（UUID）；null 表示当前端点没找到。 */
    @Nullable
    public UUID rocketId;

    /** 本程燃料与目标量（最近一次扫描的结果）。 */
    public int currentMb;
    public int targetMb;
    public int requiredMb;

    @Nullable
    public Fluid fuel;

    public ShuttleError planError = ShuttleError.NONE;
    public boolean capacityInsufficient;
    public boolean satisfied;

    /** 最近一次扫描的 game time。 */
    public long planTick = Long.MIN_VALUE;

    /** 端点区块是否已加载（未加载时整条航线暂停，不推进倒计时、不注料）。 */
    public boolean dockLoaded;

    /** 当前端点的加注接口坐标（缓存）。 */
    public int dockX;
    public int dockY;
    public int dockZ;

    /** 发起发射时的 game time，用于超时判定。 */
    public long launchTick = Long.MIN_VALUE;

    /** 本次进入 IN_FLIGHT 后第一次观察到 WAITING 的时间。 */
    public long waitingSince = Long.MIN_VALUE;

    /** 扫描节流计数器。 */
    public int tickCounter;

    /** 未启用时“只加油”用的接口缓存（只存内存，不持久化）。 */
    @Nullable
    public RefuelingDockBlockEntity idleDock;

    /** 当前端点解析到的装卸平台（只存内存；绑定关系在航线数据里）。 */
    @Nullable
    public RocketLoadingPlatformBlockEntity loadingPlatform;

    /** 本程是否绑定了装卸平台（决定流程要不要等「装卸完成」）。 */
    public boolean loadingRequired;

    /** 装卸平台是否已经返回「装卸完成」结果。 */
    public boolean loadingComplete;

    public void reset() {
        rocketId = null;
        currentMb = 0;
        targetMb = 0;
        requiredMb = 0;
        fuel = null;
        planError = ShuttleError.NONE;
        capacityInsufficient = false;
        satisfied = false;
        planTick = Long.MIN_VALUE;
        launchTick = Long.MIN_VALUE;
        waitingSince = Long.MIN_VALUE;
        idleDock = null;
        loadingPlatform = null;
        loadingRequired = false;
        loadingComplete = false;
    }
}
