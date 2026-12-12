package com.suwako.northstarplanetaddon.fx.network;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.client.TechVfxClientHandler;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 公共特效网络通道与服务端便捷派发工具。
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class VfxNetwork {

    private static final String PROTOCOL_VERSION = "1";
    private static final double DEFAULT_BROADCAST_RANGE = 96.0D;

    private VfxNetwork() {
    }

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(TechVfxPayload.TYPE, TechVfxPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> TechVfxClientHandler.handle(payload)));
    }

    public static void send(ServerLevel level, TechVfxPayload payload, double range) {
        if (level == null || level.players().isEmpty()) {
            return;
        }
        PacketDistributor.sendToPlayersNear(level, null, payload.x(), payload.y(), payload.z(), range, payload);
    }

    public static void send(ServerLevel level, TechVfxPayload payload) {
        send(level, payload, DEFAULT_BROADCAST_RANGE);
    }

    /** 地面雷达锁定圈 + 垂直轨道定位激光。 */
    public static void targetBeacon(ServerLevel level, double x, double y, double z,
                                    float radius, float beamHeight, int duration,
                                    int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_TARGET_BEACON,
                x, y, z, radius, beamHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 高能轨道热熔光柱。 */
    public static void plasmaPillar(ServerLevel level, double x, double y, double z,
                                    float radius, float height, int duration,
                                    int coreColor, int outerColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PLASMA_PILLAR,
                x, y, z, radius, height, 0.0F, duration, coreColor, outerColor, shakeIntensity, 28.0F));
    }

    /** 贴地高速扩散冲击波环。 */
    public static void shockwave(ServerLevel level, double x, double y, double z,
                                 float startR, float endR, float height, int duration,
                                 int primaryColor, int innerColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_SHOCKWAVE_RING,
                x, y, z, startR, endR, height, duration, primaryColor, innerColor, shakeIntensity, shakeRadius));
    }

    /** 全息跃迁矩阵 + 光子传输柱。 */
    public static void warpMatrix(ServerLevel level, double x, double y, double z,
                                  float radius, float height, int duration,
                                  int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_WARP_MATRIX,
                x, y, z, radius, height, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 等离子挥拳弧光。 */
    public static void slashArc(ServerLevel level, double x, double y, double z,
                                float yawDeg, float radius, float arcDeg, int duration,
                                int primaryColor, int coreColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_SLASH_ARC,
                x, y, z, yawDeg, radius, arcDeg, duration, primaryColor, coreColor, 0.25F, 18.0F));
    }

    /** 护盾受击六边形力场波纹。 */
    public static void shieldRipple(ServerLevel level, double x, double y, double z,
                                    float radius, int duration, int primaryColor, int secondaryColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_SHIELD_RIPPLE,
                x, y, z, radius, 0.0F, 0.0F, duration, primaryColor, secondaryColor, 0.0F, 0.0F));
    }

    /** 多轴陀螺能量爆发（转阶段 / 过载 / 自爆）。 */
    public static void energyBurst(ServerLevel level, double x, double y, double z,
                                   float radius, float beamHeight, int duration,
                                   int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ENERGY_BURST,
                x, y, z, radius, beamHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 星月法阵（地面六芒星辉 + 旋转弯月 + 四芒星光点 + 可选柔光月幕，适用于预警/召唤/领域）。 */
    public static void lunarSigil(ServerLevel level, double x, double y, double z,
                                  float radius, float veilHeight, int duration,
                                  int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_LUNAR_SIGIL,
                x, y, z, radius, veilHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 星月华爆（柔光双月轮 + 升腾立体弯月 + 四芒星绽放 + 可选月华光柱，适用于转阶段/星落/梦陨）。 */
    public static void celestialBurst(ServerLevel level, double x, double y, double z,
                                      float radius, float pillarHeight, int duration,
                                      int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CELESTIAL_BURST,
                x, y, z, radius, pillarHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 3D 月光射线（起点至终点的白蓝星辉光束 + 沿程星环 + 起止星芒）。 */
    public static void moonbeamRay(ServerLevel level, double startX, double startY, double startZ,
                                   double endX, double endY, double endZ, int duration,
                                   int coreColor, int outerColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_MOONBEAM_RAY,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, coreColor, outerColor, shakeIntensity, 28.0F));
    }

    /** force 通道远距粒子分发（避免 32 格 Boss 战粒子被原版裁剪）。 */
    public static void forceParticles(ServerLevel level, ParticleOptions option,
                                      double x, double y, double z,
                                      int count, double dx, double dy, double dz, double speed) {
        if (level == null || option == null || count <= 0 || level.players().isEmpty()) {
            return;
        }
        Vec3 pos = new Vec3(x, y, z);
        for (ServerPlayer player : level.players()) {
            if (player.level() != level) {
                continue;
            }
            if (!player.blockPosition().closerToCenterThan(pos, 128.0D)) {
                continue;
            }
            level.sendParticles(player, option, true, x, y, z, count, dx, dy, dz, speed);
        }
    }
}
