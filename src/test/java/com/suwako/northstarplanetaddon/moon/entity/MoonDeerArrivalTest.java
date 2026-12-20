package com.suwako.northstarplanetaddon.moon.entity;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoonDeerArrivalTest {
    @Test
    void bothBendsAndLandingSurviveRotationAndReload() {
        Vec3 altar = new Vec3(13.5, 72, -41.5);
        int duration = MoonDeerEntity.RUN_TICKS;
        for (int distance : new int[]{14, 24, 36}) {
            for (int angle : new int[]{0, 35, -35, 75, -75, 180}) {
                Vec3 axis = new Vec3(distance, 0, 0).yRot((float) Math.toRadians(angle));
                var route = new MoonDeerEntity.Arrival(altar, axis);
                Vec3 lateral = new Vec3(-axis.z, 0, axis.x).normalize();
                assertTrue(route.point(15).subtract(altar).dot(lateral) > 1);
                assertTrue(route.point(45).subtract(altar).dot(lateral) < -1);
                assertEquals(0, route.point(duration).distanceTo(altar), 1e-6);
                for (int tick = 1; tick <= duration; tick++) {
                    Vec3 point = route.point(tick);
                    assertTrue(point.y >= altar.y);
                    assertTrue(point.distanceTo(route.point(tick - 1)) < 1.3);
                    Vec3 offset = new MoonDeerEntity.Arrival(Vec3.ZERO, axis).point(tick);
                    var resumed = new MoonDeerEntity.Arrival(point.subtract(offset), axis);
                    assertEquals(0, resumed.point(duration).distanceTo(altar), 1e-6);
                }
            }
        }
    }
}
