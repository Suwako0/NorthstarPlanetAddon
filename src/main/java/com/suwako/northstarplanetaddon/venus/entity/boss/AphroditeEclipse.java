package com.suwako.northstarplanetaddon.venus.entity.boss;

/** Shared timing and radii for the glyph, the two strikes and the animation. */
public final class AphroditeEclipse {
    public static final int OUTER_TICK = 36;
    public static final int INNER_TICK = 70;
    public static final int DURATION = 88;
    public static final float SPLIT = 9;
    public static final float RADIUS = 22;
    public static final float HEIGHT = 12;

    private AphroditeEclipse() {}

    public static boolean hits(boolean outer, double dx, double dy, double dz) {
        double r2 = dx * dx + dz * dz;
        if (Math.abs(dy) > HEIGHT || r2 > RADIUS * RADIUS) return false;
        return outer == (r2 >= SPLIT * SPLIT);
    }
}
