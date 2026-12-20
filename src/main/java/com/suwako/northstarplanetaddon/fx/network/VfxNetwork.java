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

    /** 机械齿轮奇幻法阵（啮合旋转双齿轮 + 十二刻度钟盘 + 可选升腾齿轮光柱，适用于蓄力/领域/预警/召唤）。 */
    public static void clockworkSigil(ServerLevel level, double x, double y, double z,
                                      float radius, float columnHeight, int duration,
                                      int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOCKWORK_SIGIL,
                x, y, z, radius, columnHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 机械齿轮爆发（多轴立体旋转齿轮 + 钟针射线 + 冲击环 + 可选震屏，适用于冲刺爆发/撞墙崩齿/转阶段）。 */
    public static void clockworkBurst(ServerLevel level, double x, double y, double z,
                                      float radius, float pillarHeight, int duration,
                                      int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOCKWORK_BURST,
                x, y, z, radius, pillarHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 3D 机械奇幻冲刺拖尾段（起点至终点的速度流光带 + 双螺旋奥术流 + 沿程垂直自旋齿轮环）。 */
    public static void dashTrail(ServerLevel level, double startX, double startY, double startZ,
                                 double endX, double endY, double endZ, int duration,
                                 int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_DASH_TRAIL,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 六角雪花冰阵（地面旋转六瓣晶雪 + 双层冰环 + 漂浮冰晶星点 + 可选寒雾冰幕，适用于夜形态冻结领域/预警）。 */
    public static void frostSigil(ServerLevel level, double x, double y, double z,
                                  float radius, float veilHeight, int duration,
                                  int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_FROST_SIGIL,
                x, y, z, radius, veilHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 烈焰日冕法阵（地面十二芒日冕火舌 + 熔金八角日印 + 跃动立体火舌 + 可选烈焰光柱，适用于昼形态日冕/陨石预警/太阳风暴）。 */
    public static void solarSigil(ServerLevel level, double x, double y, double z,
                                  float radius, float flameHeight, int duration,
                                  int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_SOLAR_SIGIL,
                x, y, z, radius, flameHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 3D 冰晶尖刺破土（六棱晶锥急速刺出 + 侧翼碎冰簇 + 地面雪花裂环，适用于夜形态冰刺突袭）。 */
    public static void iceSpike(ServerLevel level, double x, double y, double z,
                                float baseRadius, float height, int duration,
                                int primaryColor, int accentColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ICE_SPIKE,
                x, y, z, baseRadius, height, 0.0F, duration, primaryColor, accentColor, shakeIntensity, 22.0F));
    }

    /** 冰火交织双面共鸣爆发（反向旋转的日冕与雪花阵 + 冰火双螺旋升腾光带 + 倾斜双环 + 可选贯穿光柱，适用于形态切换/破防/闪现）。 */
    public static void dualConvergence(ServerLevel level, double x, double y, double z,
                                       float radius, float pillarHeight, int duration,
                                       int fireColor, int frostColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_DUAL_CONVERGENCE,
                x, y, z, radius, pillarHeight, 0.0F, duration, fireColor, frostColor, shakeIntensity, shakeRadius));
    }

    /** 3D 高压蒸汽喷柱（喷口机械齿轮阀环 + 双层高压螺旋蒸汽柱 + 疾升压力马赫环 + 顶冠蒸汽环，适用于蒸汽喷发/锅炉泄压）。 */
    public static void steamGeyser(ServerLevel level, double x, double y, double z,
                                   float radius, float height, int duration,
                                   int steamColor, int valveColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_STEAM_GEYSER,
                x, y, z, radius, height, 0.0F, duration, steamColor, valveColor, shakeIntensity, 24.0F));
    }

    /** 3D 熔炉锻锤裂地火环（熔岩裂纹脉络 + 扩张黄铜机械齿环 + 立体跃动火舌圈 + 热浪冲击环，适用于熔岩拳/熔渣落点/地震踏/过载爆发）。 */
    public static void forgeCrater(ServerLevel level, double x, double y, double z,
                                   float radius, float flameHeight, int duration,
                                   int magmaColor, int brassColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_FORGE_CRATER,
                x, y, z, radius, flameHeight, 0.0F, duration, magmaColor, brassColor, shakeIntensity, 32.0F));
    }

    /** 3D 奇幻云环法阵（蓬松云瓣花环 + 收缩预警云圈 + 环绕立体云朵与星辉 + 可选天幕风带，适用于云爆弹预警/唤鳐法阵/俯冲信标）。 */
    public static void cloudSigil(ServerLevel level, double x, double y, double z,
                                  float radius, float veilHeight, int duration,
                                  int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOUD_SIGIL,
                x, y, z, radius, veilHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 3D 奇幻云瀑绽放（双层翻涌云浪 + 立体积云朵冠 + 倾斜虹彩光环 + 闪烁星芒 + 可选升腾云柱，适用于云爆弹/转阶段/俯冲落点/碎甲）。 */
    public static void cloudBurst(ServerLevel level, double x, double y, double z,
                                  float radius, float plumeHeight, int duration,
                                  int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOUD_BURST,
                x, y, z, radius, plumeHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 3D 穿云流光云轨（起点至终点的柔光风带 + 双螺旋虹彩云丝 + 穿云音爆云环，适用于云鲸高空俯冲拖尾）。 */
    public static void cloudWake(ServerLevel level, double startX, double startY, double startZ,
                                 double endX, double endY, double endZ, int duration,
                                 int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOUD_WAKE,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 3D 奇幻云浪横扫弧光（蓬松云瓣新月浪带 + 翻涌尾流云朵 + 闪烁星尘，适用于云鲸尾扫气浪）。 */
    public static void cloudGaleArc(ServerLevel level, double x, double y, double z,
                                    float yawDeg, float radius, float arcDeg, int duration,
                                    int primaryColor, int accentColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLOUD_GALE_ARC,
                x, y, z, yawDeg, radius, arcDeg, duration, primaryColor, accentColor, shakeIntensity, 24.0F));
    }

    /** 3D 毒酸蚀阵（波浪酸液蚀环 + 双层六瓣毒莲法阵 + 升腾沸腾酸泡 + 可选酸雾垂幕与双螺旋酸带，适用于预警/结茧/酸位/召唤）。 */
    public static void acidSigil(ServerLevel level, double x, double y, double z,
                                 float radius, float veilHeight, int duration,
                                 int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ACID_SIGIL,
                x, y, z, radius, veilHeight, 0.0F, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 3D 剧毒酸潮浪弧（沿朝向涌动的波浪液态酸墙 + 荧光酸沫前缘 + 飞溅立体酸滴与毒泡，适用于阿佛洛狄忒酸浪）。 */
    public static void acidWaveArc(ServerLevel level, double x, double y, double z,
                                   float yawDeg, float radius, float arcDeg, int duration,
                                   int primaryColor, int accentColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ACID_WAVE_ARC,
                x, y, z, yawDeg, radius, arcDeg, duration, primaryColor, accentColor, shakeIntensity, 26.0F));
    }

    /** 3D 剧毒酸针穿刺射线（起点至终点的锐利酸晶毒刺 + 紫绿双螺旋酸丝 + 沿程腐蚀溅环 + 命中爆溅，适用于阿佛洛狄忒酸针连射）。 */
    public static void acidNeedleRay(ServerLevel level, double startX, double startY, double startZ,
                                     double endX, double endY, double endZ, int duration,
                                     int coreColor, int outerColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ACID_NEEDLE_RAY,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, coreColor, outerColor, shakeIntensity, 24.0F));
    }

    /** 3D 剧毒酸爆绽放（双层腐蚀波浪环 + 飞溅酸液王冠 + 倾斜紫绿轨环 + 沸腾酸泡 + 可选升腾酸柱，适用于破茧/冲击波/硫火环/转阶段/酸爆）。 */
    public static void acidBurst(ServerLevel level, double x, double y, double z,
                                 float radius, float pillarHeight, int duration,
                                 int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_ACID_BURST,
                x, y, z, radius, pillarHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 启明星圣骸 · 精准扇形/射线通道预警（外边界弧 + 双侧激光边界轨 + 随前摇推进的扇形充能填色 + 前进箭头刻度）。 */
    public static void phosphorosConeTelegraph(ServerLevel level, double x, double y, double z,
                                               float yawDeg, float radius, float arcDeg, int duration,
                                               int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_CONE_TELEGRAPH,
                x, y, z, yawDeg, radius, arcDeg, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 启明星圣骸 · 3D 激光射线精准通道预警（双侧命中边界轨 + 沿程菱形瞄准门 + 随前摇收紧的炽白中心准线）。 */
    public static void phosphorosBeamTelegraph(ServerLevel level, double startX, double startY, double startZ,
                                               double endX, double endY, double endZ, int duration,
                                               int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_BEAM_TELEGRAPH,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 启明星圣骸 · P3 启明星环圣枪光束（白青星核枪体 + 沿程旋转八芒星环 + 双螺旋耀金流光带 + 首尾星芒绽放）。 */
    public static void phosphorosStarLance(ServerLevel level, double startX, double startY, double startZ,
                                           double endX, double endY, double endZ, int duration,
                                           int coreColor, int goldColor, float shakeIntensity) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_STAR_LANCE,
                startX, startY, startZ,
                (float) (endX - startX), (float) (endY - startY), (float) (endZ - startZ),
                duration, coreColor, goldColor, shakeIntensity, 30.0F));
    }

    /** 启明星圣骸 · P2 沸腾炼金酸池（mode=0 预警倒计时收圈；mode=1 持续 5s 明确半径边界与沸腾酸液光池）。 */
    public static void phosphorosAcidPool(ServerLevel level, double x, double y, double z,
                                          float radius, float mode, float height, int duration,
                                          int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_ACID_POOL,
                x, y, z, radius, mode, height, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 启明星圣骸 · 圣殿星盘领域/全向大招精准范围预警（精确伤害半径边界光幕 + 倒计时收扩进度环 + 八芒星盘与三轴浑天仪）。 */
    public static void phosphorosAstrolabeDomain(ServerLevel level, double x, double y, double z,
                                                 float radius, float columnHeight, float style, int duration,
                                                 int primaryColor, int accentColor) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_ASTROLABE_DOMAIN,
                x, y, z, radius, columnHeight, style, duration, primaryColor, accentColor, 0.0F, 0.0F));
    }

    /** 启明星圣骸 · 全向大招/转阶段终极耀斑（贯天圣殿光柱 + 三轴浑天仪爆环 + 八芒星瓣冲击墙 + 12 枚升腾棱晶）。 */
    public static void phosphorosNovaFlare(ServerLevel level, double x, double y, double z,
                                           float maxRadius, float pillarHeight, float phase, int duration,
                                           int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_PHOSPHOROS_NOVA_FLARE,
                x, y, z, maxRadius, pillarHeight, phase, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 轨道集束温压弹 · 主弹温压核爆（白热闪爆穹顶 + 升腾温压蘑菇云火柱 + 三层马赫环 + 16 向烈焰冲击波 + 倾角过压环）。 */
    public static void thermobaricBlast(ServerLevel level, double x, double y, double z,
                                        float maxRadius, float plumeHeight, int duration,
                                        int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_THERMOBARIC_BLAST,
                x, y, z, maxRadius, plumeHeight, 0.0F, duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
    }

    /** 轨道集束温压弹 · 子母弹抛射弧光 + 二次聚能温压爆裂（弧形等离子抛射轨 + 球形白热穹顶 + 双色冲击环 + 8 向爆裂火刺）。 */
    public static void clusterSubmunition(ServerLevel level, double originX, double originZ,
                                          double bx, double by, double bz,
                                          float hitRadius, int duration,
                                          int primaryColor, int accentColor, float shakeIntensity, float shakeRadius) {
        send(level, new TechVfxPayload(TechVfxPayload.KIND_CLUSTER_SUBMUNITION,
                bx, by, bz, hitRadius, (float) (originX - bx), (float) (originZ - bz),
                duration, primaryColor, accentColor, shakeIntensity, shakeRadius));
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
