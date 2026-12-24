package com.suwako.northstarplanetaddon.venus.entity.boss;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 赫菲斯托斯碰撞箱外沿距、抛物线弹道求解与蒸汽炮束线段碰撞纯数学回归测试。
 */
class HephaestusCombatMathTest {

    private static AABB bossBoxAtOrigin() {
        // 11.0 × 9.9 碰撞箱：X/Z ∈ [-5.5, 5.5], Y ∈ [0, 9.9]
        return new AABB(-5.5D, 0.0D, -5.5D, 5.5D, 9.9D, 5.5D);
    }

    private static AABB playerBoxAt(double x, double y, double z) {
        return new AABB(x - 0.3D, y, z - 0.3D, x + 0.3D, y + 1.8D, z + 0.3D);
    }

    @Test
    void edgeDistanceEliminatesGiantHitboxDeadZone() {
        AABB boss = bossBoxAtOrigin();

        // 正面贴脸（中心距 5.8）：外沿距为 0，稳定在熔岩拳触发范围内
        assertEquals(0.0D, HephaestusEntity.horizontalEdgeDistance(boss, playerBoxAt(0.0D, 0.0D, 5.8D)), 1.0E-6D);

        // 45° 斜角贴脸（中心距约 8.2，旧版 centerDist <= 6.0 永远触发不了）：外沿距为 0
        assertEquals(0.0D, HephaestusEntity.horizontalEdgeDistance(boss, playerBoxAt(5.8D, 0.0D, 5.8D)), 1.0E-6D);

        // 正常近战站位：距碰撞箱正面外 2.5 格（中心距 8.3）仍可触发熔岩拳
        double meleeEdge = HephaestusEntity.horizontalEdgeDistance(boss, playerBoxAt(0.0D, 0.0D, 8.3D));
        assertEquals(2.5D, meleeEdge, 1.0E-6D);
        assertTrue(meleeEdge <= HephaestusEntity.FIST_EDGE_REACH);

        // 中距离：距外沿 7.0 格（中心距 12.8）可触发地震踏与蒸汽炮束
        double midEdge = HephaestusEntity.horizontalEdgeDistance(boss, playerBoxAt(0.0D, 0.0D, 12.8D));
        assertEquals(7.0D, midEdge, 1.0E-6D);
        assertTrue(midEdge <= HephaestusEntity.STOMP_EDGE_REACH);
        assertTrue(midEdge >= HephaestusEntity.STEAM_CANNON_MIN_EDGE_RANGE
                && midEdge <= HephaestusEntity.STEAM_CANNON_MAX_EDGE_RANGE);

        // 远距离风筝：距外沿 24.0 格仍处于熔弹齐射 / 蒸汽炮束 / 齿轮弹幕射程内
        double farEdge = HephaestusEntity.horizontalEdgeDistance(boss, playerBoxAt(0.0D, 0.0D, 29.8D));
        assertEquals(24.0D, farEdge, 1.0E-6D);
        assertTrue(farEdge <= HephaestusEntity.MAGMA_VOLLEY_MAX_EDGE_RANGE);
        assertTrue(farEdge <= HephaestusEntity.STEAM_CANNON_MAX_EDGE_RANGE);
        assertTrue(farEdge <= HephaestusEntity.GEAR_BARRAGE_MAX_EDGE_RANGE);
    }

    @Test
    void ballisticSolverLandsAccuratelyOnDiscreteTicks() {
        Vec3 start = new Vec3(2.8D, 8.4D, -1.4D);
        Vec3 target = new Vec3(18.5D, 1.0D, 14.2D);
        int ticks = HephaestusRangedSkills.MAGMA_SHELL_FLIGHT_TICKS;
        double g = HephaestusRangedSkills.MAGMA_SHELL_GRAVITY;

        Vec3 vel = HephaestusRangedSkills.solveBallisticVelocity(start, target, ticks, g);
        Vec3 pos = start;
        for (int i = 0; i < ticks; i++) {
            pos = pos.add(vel);
            vel = vel.add(0.0D, -g, 0.0D);
        }

        assertEquals(target.x, pos.x, 1.0E-6D);
        assertEquals(target.y, pos.y, 1.0E-6D);
        assertEquals(target.z, pos.z, 1.0E-6D);
    }

    @Test
    void beamSegmentDistanceMatchesExpectedGeometry() {
        Vec3 a = new Vec3(0.0D, 5.0D, 0.0D);
        Vec3 b = new Vec3(0.0D, 5.0D, 34.0D);

        assertEquals(0.0D, HephaestusRangedSkills.distancePointToSegment(new Vec3(0.0D, 5.0D, 15.0D), a, b), 1.0E-6D);
        assertEquals(1.2D, HephaestusRangedSkills.distancePointToSegment(new Vec3(1.2D, 5.0D, 15.0D), a, b), 1.0E-6D);
        assertEquals(3.0D, HephaestusRangedSkills.distancePointToSegment(new Vec3(0.0D, 5.0D, 37.0D), a, b), 1.0E-6D);
        assertEquals(2.0D, HephaestusRangedSkills.distancePointToSegment(new Vec3(0.0D, 5.0D, -2.0D), a, b), 1.0E-6D);
    }
}
