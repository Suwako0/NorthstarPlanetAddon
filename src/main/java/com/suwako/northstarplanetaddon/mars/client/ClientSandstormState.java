package com.suwako.northstarplanetaddon.mars.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;

import com.suwako.northstarplanetaddon.mars.MarsModule;
import com.suwako.northstarplanetaddon.mars.network.SandstormPayload;
import com.suwako.northstarplanetaddon.mars.registry.ModItems;
import com.suwako.northstarplanetaddon.mars.world.Sandstorm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 客户端沙尘暴状态：服务端广播的 {@link SandstormPayload} 的本地镜像。
 *
 * <p>v1.10 起这是**唯一**的客户端数据源 —— 雾效（{@link SandstormFogHandler}）与 HUD
 * （{@link SandstormHud}）都读它，不再猜 {@code ClientLevel.isRaining()}。</p>
 *
 * <p>两次广播之间（服务端每秒一次）剩余时间由 {@link #onClientTick} 本地递减，
 * 所以 HUD 上的倒计时是平滑的，而不是一秒一跳。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class ClientSandstormState {

    private static boolean active;
    private static boolean intense;
    private static int windDegrees;
    private static int remainingTicks;

    /** 收到服务端广播（由 {@code ModNetwork} 的 playToClient 处理器调用）。 */
    public static void accept(SandstormPayload payload) {
        active = payload.active();
        intense = payload.intense();
        windDegrees = payload.windDegrees();
        remainingTicks = Math.max(0, payload.remainingTicks());
    }

    /** 客户端每 tick 递减剩余时间；归零立刻收尾，不再等下一个包。 */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!active) {
            return;
        }
        if (remainingTicks > 0) {
            remainingTicks--;
        }
        if (remainingTicks <= 0) {
            // 倒计时走完就同步把 active 也置 false：否则 HUD 会显示 0 秒、沙尘雾与粒子继续挂在屏幕上，
            // 一直等到「服务端下一个包」才消失 —— 断线或服务端卡顿时这个状态会永久残留。
            reset();
        }
    }

    /**
     * 断开连接（退到主菜单 / 换服 / 换存档）时清空状态。
     *
     * <p>旧实现没有任何下线钩子：从火星的沙尘暴里退出世界，再进另一个存档，客户端的
     * {@code active} 仍然是 {@code true}，于是新世界里凭空出现沙尘雾、沙尘罩与风声。
     * 详见 WP-5.1。</p>
     */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    /** 清空全部沙尘暴状态（下线 / 倒计时归零）。 */
    private static void reset() {
        active = false;
        intense = false;
        remainingTicks = 0;
    }

    public static boolean active() {
        return active;
    }

    public static boolean intense() {
        return active && intense;
    }

    public static int windDegrees() {
        return windDegrees;
    }

    public static int remainingTicks() {
        return active ? remainingTicks : 0;
    }

    public static int remainingSeconds() {
        return (remainingTicks + 19) / 20;
    }

    /** 八方位键名，用于语言文件（与命令共用 {@code Sandstorm.windKey}）。 */
    public static String windKey() {
        return Sandstorm.windKey(windDegrees);
    }

    /**
     * 头部装备是否免疫沙尘暴的**视野遮挡**。
     *
     * <p>护目镜是原设计；WP-5.1 起熔核头盔也算 —— 封闭式动力甲头盔没理由被沙子糊住眼睛，
     * 与护目镜同等减免（雾距恢复、屏幕沙尘罩取消、粒子密度降到 1/4）。</p>
     */
    public static boolean visionShielded(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SANDSTORM_GOGGLES.get())
                || player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.MOLTEN_CORE_HELMET.get());
    }

    /** 失明 / 黑暗：这两种效果已经在压缩视野，再叠沙尘雾会让玩家彻底看不见，必须让位。 */
    public static boolean hasVisionImpairingEffect(Player player) {
        return player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS);
    }

    /**
     * 是否在室内（眼睛上方看不到天空）。
     *
     * <p>沙尘暴是露天的天气：站在基地/隧道里还要被沙尘粒子糊屏、被染成红褐色，只会让玩家觉得
     * 「特效穿墙了」。室内一律不撒粒子、不铺沙尘罩、不改雾色。</p>
     */
    public static boolean indoors(Player player) {
        return !player.level().canSeeSky(BlockPos.containing(player.getEyePosition()));
    }

    private ClientSandstormState() {
    }
}
