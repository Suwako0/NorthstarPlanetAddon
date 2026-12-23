package com.suwako.northstarplanetaddon.moon.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoonDeerMotionTest {
    @Test
    void changingSpeedAndSwingingNeverRestartTheStride() {
        var motion = new MoonDeerMotion();
        for (int i = 0; i < 40; i++) {
            float old = motion.phase(1);
            float yaw = motion.yaw(1);
            motion.tick(i < 12 ? 0.08 : 0.27, NMACombatAnimation.IDLE, false,
                    i >= 15 && i < 21, i < 12 ? 359 : 60, 35);
            assertEquals(old, motion.phase(0), 1e-5);
            assertTrue((1 + motion.phase(1) - old) % 1 > 0.02);
            if (i > 2) assertEquals(1, motion.weight(1));
            if (i > 16) assertEquals(1, motion.gallop(1));
            assertTrue(Math.abs(yaw - motion.yaw(1)) <= Math.toRadians(4.01));
            if (i == 24) assertEquals(0, motion.yaw(1));
        }
        for (int i = 0; i < 4; i++) motion.tick(0, NMACombatAnimation.IDLE, false, false, 0, 0);
        assertEquals(0, motion.weight(1));
        for (var action : new NMACombatAnimation[]{NMACombatAnimation.SHADOW, NMACombatAnimation.DASH,
                NMACombatAnimation.ENTRANCE, NMACombatAnimation.METEOR}) {
            motion.tick(0.5, action, false, false, 0, 0);
            assertEquals(0, motion.weight(1));
            assertEquals(motion.phase(0), motion.phase(1));
        }
    }
}
