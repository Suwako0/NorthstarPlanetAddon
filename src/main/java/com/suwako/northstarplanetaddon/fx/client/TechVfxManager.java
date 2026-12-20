package com.suwako.northstarplanetaddon.fx.client;

import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 客户端 3D 科技风几何特效实例池。
 *
 * <p>由服务端发来的紧凑网络包或客户端本地逻辑向本类注册，每 tick 推进年龄，
 * 由 {@link TechVfxRenderer} 在每帧做 {@code partialTick} 平滑插值渲染。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class TechVfxManager {

    private static final int MAX_INSTANCES = 256;

    public enum Kind {
        TARGET_BEACON,
        PLASMA_PILLAR,
        SHOCKWAVE_RING,
        WARP_MATRIX,
        SLASH_ARC,
        SHIELD_RIPPLE,
        ENERGY_BURST,
        LUNAR_SIGIL,
        CELESTIAL_BURST,
        MOONBEAM_RAY,
        CLOCKWORK_SIGIL,
        CLOCKWORK_BURST,
        DASH_TRAIL,
        FROST_SIGIL,
        SOLAR_SIGIL,
        ICE_SPIKE,
        DUAL_CONVERGENCE,
        STEAM_GEYSER,
        FORGE_CRATER,
        CLOUD_SIGIL,
        CLOUD_BURST,
        CLOUD_WAKE,
        CLOUD_GALE_ARC,
        ACID_SIGIL,
        ACID_WAVE_ARC,
        ACID_NEEDLE_RAY,
        ACID_BURST,
        PHOSPHOROS_CONE_TELEGRAPH,
        PHOSPHOROS_BEAM_TELEGRAPH,
        PHOSPHOROS_STAR_LANCE,
        PHOSPHOROS_ACID_POOL,
        PHOSPHOROS_ASTROLABE_DOMAIN,
        PHOSPHOROS_NOVA_FLARE,
        THERMOBARIC_BLAST,
        CLUSTER_SUBMUNITION
    }

    public static final class Instance {
        public final Kind kind;
        public final double x, y, z;
        public final float paramA;
        public final float paramB;
        public final float paramC;
        public final int duration;
        public final int primaryColor;
        public final int secondaryColor;
        public int age;

        Instance(Kind kind, double x, double y, double z,
                 float paramA, float paramB, float paramC,
                 int duration, int primaryColor, int secondaryColor) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.paramA = paramA;
            this.paramB = paramB;
            this.paramC = paramC;
            this.duration = Math.max(1, duration);
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
        }
    }

    private static final List<Instance> ACTIVE = new ArrayList<>();

    /**
     * 上一 tick 所在的维度。
     *
     * <p>特效坐标是世界坐标、<b>不带维度</b>：切维度后旧维度里那些「在飞行中的」特效会以同一个
     * 世界坐标画在新维度里（跨维度 flyover 时表现为天上凭空多出几道冲击波/光柱，最长要等
     * {@code duration} tick 才消失）。所以维度一变就清空活跃特效（WP-8.2）。</p>
     */
    private static ResourceKey<Level> lastDimension;

    private TechVfxManager() {
    }

    public static void add(Kind kind, double x, double y, double z,
                           float paramA, float paramB, float paramC,
                           int duration, int primaryColor, int secondaryColor) {
        if (ACTIVE.size() >= MAX_INSTANCES) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Instance(kind, x, y, z, paramA, paramB, paramC, duration, primaryColor, secondaryColor));
    }

    public static List<Instance> active() {
        return ACTIVE;
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!ACTIVE.isEmpty()) {
                ACTIVE.clear();
            }
            lastDimension = null;
            return;
        }
        // 换维度：世界坐标不再对应同一片空间，全部作废。
        ResourceKey<Level> dimension = mc.level.dimension();
        if (!dimension.equals(lastDimension)) {
            lastDimension = dimension;
            ACTIVE.clear();
        }
        if (mc.isPaused()) {
            return;
        }
        Iterator<Instance> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Instance inst = it.next();
            inst.age++;
            if (inst.age >= inst.duration) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        lastDimension = null;
    }
}
