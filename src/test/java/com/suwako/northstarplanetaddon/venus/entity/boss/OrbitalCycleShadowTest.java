package com.suwako.northstarplanetaddon.venus.entity.boss;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 金星 Boss 全向大招「轨道穿甲柱安全阴影区」几何边界单元测试（规格书 §2.4）：
 * 背面 ±25° 扇形、柱后 0.4~10.0 格、垂直高度差 ≤ 5.5 格、柱距 Boss ≤ 32 格。
 */
class OrbitalCycleShadowTest {

    private static final Vec3 BOSS = new Vec3(0.0D, 64.0D, 0.0D);
    private static final Vec3 PILLAR = new Vec3(0.0D, 64.0D, 10.0D);

    @Test
    void protectsPlayerDirectlyBehindPillarWithinRange() {
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 10.45D), PILLAR));
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 14.0D), PILLAR));
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 19.0D), PILLAR));
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 20.0D), PILLAR));
    }

    @Test
    void enforcesHalfAngle25DegreesBoundary() {
        double dist = 5.0D;
        double rad23 = Math.toRadians(23.0D);
        double rad27 = Math.toRadians(27.0D);

        Vec3 insideCone = new Vec3(Math.sin(rad23) * dist, 64.0D, 10.0D + Math.cos(rad23) * dist);
        Vec3 outsideCone = new Vec3(Math.sin(rad27) * dist, 64.0D, 10.0D + Math.cos(rad27) * dist);

        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, insideCone, PILLAR));
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, outsideCone, PILLAR));
    }

    @Test
    void rejectsFrontSideAndOutOfRangePositions() {
        // 站在柱子朝向 Boss 的正面（距离 Boss 更近）
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 7.0D), PILLAR));
        // 距离柱子过近（< 0.4）或过远（> 10.0）
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 10.3D), PILLAR));
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 20.1D), PILLAR));
        // 柱子本身离 Boss 超过 32 格
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 64.0D, 36.0D), new Vec3(0.0D, 64.0D, 33.0D)));
    }

    @Test
    void enforcesVerticalToleranceOf5Point5Blocks() {
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 69.5D, 14.0D), PILLAR));
        assertTrue(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 58.5D, 14.0D), PILLAR));
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 69.6D, 14.0D), PILLAR));
        assertFalse(AbstractBossEntity.isProtectedByPillarPos(BOSS, new Vec3(0.0D, 58.4D, 14.0D), PILLAR));
    }
}
