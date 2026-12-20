package com.suwako.northstarplanetaddon.industry.shuttle.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ShuttleStateMachine} 关键状态转换与超时回归测试。
 *
 * <p>覆盖本次修复的两个状态机核心回归点：</p>
 * <ul>
 *   <li>加注达到目标容量时必须更新 {@code satisfied = true}，且绑定装卸平台未完成前不能提前进入停靠倒计时；</li>
 *   <li>服务器在 {@code LAUNCH_REQUESTED} 阶段重启后 {@code launchTick} 为 {@link Long#MIN_VALUE}，
 *       必须自动补记并正常触发宽限超时与丢失超时，绝不能永久卡死。</li>
 * </ul>
 */
class ShuttleStateMachineTest {

    @Test
    void refuelCompletionWaitsForLoadingPlatformBeforeAdvancingToDwell() {
        ShuttleRuntime runtime = new ShuttleRuntime();
        runtime.currentMb = 900;
        runtime.targetMb = 1000;
        runtime.loadingRequired = true;
        runtime.loadingComplete = false;
        runtime.satisfied = false;

        // 未满：既不达标也不进下一步
        assertFalse(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(runtime, 50));
        assertEquals(950, runtime.currentMb);
        assertFalse(runtime.satisfied);

        // 加满但装卸未完成：satisfied 必须置 true，但不能提前切到 WAITING_FOR_DEPARTURE
        assertFalse(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(runtime, 50));
        assertEquals(1000, runtime.currentMb);
        assertTrue(runtime.satisfied);

        // 未绑定装卸平台时：加满即刻放行
        ShuttleRuntime noPlatform = new ShuttleRuntime();
        noPlatform.currentMb = 950;
        noPlatform.targetMb = 1000;
        noPlatform.loadingRequired = false;
        assertTrue(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(noPlatform, 50));
        assertTrue(noPlatform.satisfied);

        // 绑定装卸平台且装卸已完成时：加满即刻放行
        ShuttleRuntime loaded = new ShuttleRuntime();
        loaded.currentMb = 950;
        loaded.targetMb = 1000;
        loaded.loadingRequired = true;
        loaded.loadingComplete = true;
        assertTrue(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(loaded, 50));
        assertTrue(loaded.satisfied);
    }

    @Test
    void zeroOrNegativeMovedFuelDoesNotAdvance() {
        ShuttleRuntime runtime = new ShuttleRuntime();
        runtime.currentMb = 1000;
        runtime.targetMb = 1000;
        assertFalse(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(runtime, 0));
        assertFalse(ShuttleStateMachine.recordRefuelProgressAndShouldBeginDwell(runtime, -10));
    }

    @Test
    void launchRequestedTimeoutRecoversAfterServerRestart() {
        // 模拟服务器重启：新的 ShuttleRuntime 中 launchTick 为 Long.MIN_VALUE
        ShuttleRuntime runtime = new ShuttleRuntime();
        assertEquals(Long.MIN_VALUE, runtime.launchTick);

        // 首次观测：补记 launchTick = 1000，不立即超时
        assertFalse(ShuttleStateMachine.isLaunchGraceExpired(runtime, 1000L));
        assertEquals(1000L, runtime.launchTick);

        // 40 tick 内仍在宽限期
        assertFalse(ShuttleStateMachine.isLaunchGraceExpired(runtime, 1040L));
        // 超过 40 tick 必须触发超时
        assertTrue(ShuttleStateMachine.isLaunchGraceExpired(runtime, 1041L));
    }

    @Test
    void launchLostTimeoutRecoversAfterServerRestart() {
        ShuttleRuntime runtime = new ShuttleRuntime();

        assertFalse(ShuttleStateMachine.isLaunchLostExpired(runtime, 500L));
        assertEquals(500L, runtime.launchTick);

        // 5 分钟（6000 tick）边界
        assertFalse(ShuttleStateMachine.isLaunchLostExpired(runtime, 500L + 6000L));
        assertTrue(ShuttleStateMachine.isLaunchLostExpired(runtime, 500L + 6001L));
    }
}
