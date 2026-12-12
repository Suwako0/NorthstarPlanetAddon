package com.suwako.northstarplanetaddon.venus.network;

/**
 * 客户端季风缓存（纯数据，服务端也能安全加载）。
 *
 * <p>只由 {@link AcidMonsoonPayload} 的处理器写入，HUD / 气压计读取。
 * 刻意不引用任何客户端渲染类，避免服务端因为类加载而踩到 {@code net.minecraft.client.*}。</p>
 */
public final class ClientMonsoonCache {

    private static boolean active;
    private static int remainingTicks;
    private static int daysToNext;
    private static long receivedAtMillis;

    public static void update(AcidMonsoonPayload payload) {
        active = payload.active();
        remainingTicks = payload.remainingTicks();
        daysToNext = payload.daysToNext();
        receivedAtMillis = System.currentTimeMillis();
    }

    /** 会话结束 / 维度切换时清空，避免在别的星球屏幕上挂着金星天气。 */
    public static void reset() {
        active = false;
        remainingTicks = 0;
        daysToNext = 0;
        receivedAtMillis = 0L;
    }

    /** 两次包之间本地递减，倒计时不会一跳一跳。 */
    private static int decayedRemaining() {
        long elapsed = (System.currentTimeMillis() - receivedAtMillis) / 50L;
        return (int) Math.max(0L, remainingTicks - elapsed);
    }

    public static boolean isActive() {
        return active && decayedRemaining() > 0;
    }

    public static int remainingTicks() {
        return Math.max(0, decayedRemaining());
    }

    public static int remainingSeconds() {
        return remainingTicks() / 20;
    }

    public static int daysToNext() {
        return daysToNext;
    }

    private ClientMonsoonCache() {
    }
}
