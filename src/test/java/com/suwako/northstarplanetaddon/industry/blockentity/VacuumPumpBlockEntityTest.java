package com.suwako.northstarplanetaddon.industry.blockentity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 真空装置「转速 → 容量」换算的单元测试（需求 3.1.1「转速与空间容量」）。
 *
 * <p>这条换算的三个断点（32 / 64 / 128 / 256 RPM）是整个真空系统的工作门槛：
 * 低于 32 直接返回 0（= 不工作），此时 {@code serverTick} 会撤销真空区域并上报 OFF。
 * 曾经的错误写法是「按转速线性插值」，于是 20 RPM 也能抽出一个 3 格的“真空”，
 * 玩家看到的现象是「机器明明不转，房间却说已经在真空了」。</p>
 *
 * <p>另外钉死符号处理：Create 的转速有正反转，容量只看绝对值。</p>
 */
class VacuumPumpBlockEntityTest {

    @Test
    void belowMinimumWorkingSpeedDoesNothing() {
        assertEquals(0, VacuumPumpBlockEntity.capacityForSpeed(0.0F));
        assertEquals(0, VacuumPumpBlockEntity.capacityForSpeed(1.0F));
        assertEquals(0, VacuumPumpBlockEntity.capacityForSpeed(16.0F));
        // 31.999 仍然不工作，32.0 才开始工作（闭区间的下界属于「工作」）。
        assertEquals(0, VacuumPumpBlockEntity.capacityForSpeed(31.999F));
    }

    @Test
    void capacityStepsAtEachBreakpoint() {
        assertEquals(8, VacuumPumpBlockEntity.capacityForSpeed(32.0F));
        assertEquals(8, VacuumPumpBlockEntity.capacityForSpeed(63.999F));
        assertEquals(27, VacuumPumpBlockEntity.capacityForSpeed(64.0F));
        assertEquals(27, VacuumPumpBlockEntity.capacityForSpeed(127.999F));
        assertEquals(64, VacuumPumpBlockEntity.capacityForSpeed(128.0F));
        assertEquals(64, VacuumPumpBlockEntity.capacityForSpeed(255.999F));
        assertEquals(125, VacuumPumpBlockEntity.capacityForSpeed(256.0F));
        // 上限固定在 125 格（最高档位的房间体积），再快不会更大。
        assertEquals(125, VacuumPumpBlockEntity.capacityForSpeed(1024.0F));
    }

    @Test
    void reversedRotationUsesAbsoluteSpeed() {
        assertEquals(8, VacuumPumpBlockEntity.capacityForSpeed(-32.0F));
        assertEquals(27, VacuumPumpBlockEntity.capacityForSpeed(-64.0F));
        assertEquals(64, VacuumPumpBlockEntity.capacityForSpeed(-128.0F));
        assertEquals(125, VacuumPumpBlockEntity.capacityForSpeed(-256.0F));
        assertEquals(0, VacuumPumpBlockEntity.capacityForSpeed(-16.0F));
    }

    @Test
    void capacityIsMonotonicInSpeed() {
        int previous = -1;
        for (float speed = 0.0F; speed <= 512.0F; speed += 0.5F) {
            int capacity = VacuumPumpBlockEntity.capacityForSpeed(speed);
            assertEquals(true, capacity >= previous,
                    "容量必须随转速单调不减：speed=" + speed + " capacity=" + capacity + " previous=" + previous);
            previous = capacity;
        }
    }
}
