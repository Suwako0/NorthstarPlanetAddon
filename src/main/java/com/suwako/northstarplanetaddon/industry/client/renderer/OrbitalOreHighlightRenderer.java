package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.industry.network.OrbitalOreHighlightPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 轨道声呐勘探柱 · 客户端 3D 透视矿物高亮渲染器。
 *
 * <p>关闭深度测试绘制半透明体积填充 + 发光 3D 边框，使玩家无需查看坐标即可直接透过岩层
 * 清晰看到每一块被声呐探测到的矿石；玩家挖掉矿石后高亮自动消失，切换维度/登出自动清空。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class OrbitalOreHighlightRenderer {

    private static final double MAX_RENDER_DIST_SQR = 96.0D * 96.0D;
    private static final int MAX_TRACKED = 384;

    private static final class Entry {
        int rgb;
        int remainingTicks;
        int totalTicks;

        Entry(int rgb, int durationTicks) {
            this.rgb = rgb;
            this.remainingTicks = durationTicks;
            this.totalTicks = Math.max(1, durationTicks);
        }
    }

    private static final Map<BlockPos, Entry> HIGHLIGHTS = new LinkedHashMap<>();
    private static ResourceKey<Level> lastDimension;

    private OrbitalOreHighlightRenderer() {
    }

    public static void accept(OrbitalOreHighlightPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ResourceKey<Level> dim = mc.level.dimension();
        if (!dim.equals(lastDimension)) {
            HIGHLIGHTS.clear();
            lastDimension = dim;
        }
        int count = Math.min(payload.positions().size(), payload.colors().size());
        int duration = Math.max(20, payload.durationTicks());
        for (int i = 0; i < count; i++) {
            BlockPos pos = payload.positions().get(i).immutable();
            int rgb = payload.colors().get(i);
            HIGHLIGHTS.put(pos, new Entry(rgb, duration));
        }
        while (HIGHLIGHTS.size() > MAX_TRACKED) {
            Iterator<BlockPos> it = HIGHLIGHTS.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            } else {
                break;
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            HIGHLIGHTS.clear();
            lastDimension = null;
            return;
        }
        ResourceKey<Level> dim = mc.level.dimension();
        if (!dim.equals(lastDimension)) {
            HIGHLIGHTS.clear();
            lastDimension = dim;
            return;
        }
        if (mc.isPaused() || HIGHLIGHTS.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<BlockPos, Entry>> it = HIGHLIGHTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Entry> pair = it.next();
            Entry entry = pair.getValue();
            entry.remainingTicks--;
            if (entry.remainingTicks <= 0 || mc.level.getBlockState(pair.getKey()).isAir()) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HIGHLIGHTS.clear();
        lastDimension = null;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        if (HIGHLIGHTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = mc.level.getGameTime() + partialTick;
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder fillBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean anyVertex = false;

        for (Map.Entry<BlockPos, Entry> pair : HIGHLIGHTS.entrySet()) {
            BlockPos pos = pair.getKey();
            double dx = pos.getX() + 0.5D - cam.x;
            double dy = pos.getY() + 0.5D - cam.y;
            double dz = pos.getZ() + 0.5D - cam.z;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQR) {
                continue;
            }
            Entry entry = pair.getValue();
            float fade = Mth.clamp(entry.remainingTicks / 30.0F, 0.0F, 1.0F);
            float pulse = 0.78F + 0.22F * Mth.sin(time * 0.14F + (pos.getX() + pos.getY() + pos.getZ()) * 0.35F);

            int r = (entry.rgb >> 16) & 0xFF;
            int g = (entry.rgb >> 8) & 0xFF;
            int b = entry.rgb & 0xFF;
            int fillAlpha = Mth.clamp(Math.round(fade * pulse * 52.0F), 0, 255);
            int edgeAlpha = Mth.clamp(Math.round(fade * pulse * 235.0F), 0, 255);

            float x0 = pos.getX() + 0.015F;
            float y0 = pos.getY() + 0.015F;
            float z0 = pos.getZ() + 0.015F;
            float x1 = pos.getX() + 0.985F;
            float y1 = pos.getY() + 0.985F;
            float z1 = pos.getZ() + 0.985F;

            // 半透明透视内核填充
            addFilledBox(fillBuf, matrix, x0, y0, z0, x1, y1, z1, r, g, b, fillAlpha);
            // 12 条立体发光棱边（用细长面片绘制，避免部分显卡 glLineWidth 被锁死 1px）
            int br = Math.min(255, r + 48);
            int bg = Math.min(255, g + 48);
            int bb = Math.min(255, b + 48);
            addWireframeBox(fillBuf, matrix, pos.getX(), pos.getY(), pos.getZ(), 0.032F, br, bg, bb, edgeAlpha);
            anyVertex = true;
        }

        if (anyVertex) {
            MeshData mesh = fillBuf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void addFilledBox(BufferBuilder buf, Matrix4f m,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     int r, int g, int b, int a) {
        if (a <= 2) {
            return;
        }
        // Bottom & Top
        quad(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        quad(buf, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        // North & South
        quad(buf, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
        quad(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        // West & East
        quad(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        quad(buf, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
    }

    private static void addWireframeBox(BufferBuilder buf, Matrix4f m,
                                        float bx, float by, float bz, float t,
                                        int r, int g, int b, int a) {
        if (a <= 2) {
            return;
        }
        float x0 = bx - 0.005F, y0 = by - 0.005F, z0 = bz - 0.005F;
        float x1 = bx + 1.005F, y1 = by + 1.005F, z1 = bz + 1.005F;
        // 4 条沿 X 棱边
        addBar(buf, m, x0, y0, z0, x1, y0 + t, z0 + t, r, g, b, a);
        addBar(buf, m, x0, y1 - t, z0, x1, y1, z0 + t, r, g, b, a);
        addBar(buf, m, x0, y0, z1 - t, x1, y0 + t, z1, r, g, b, a);
        addBar(buf, m, x0, y1 - t, z1 - t, x1, y1, z1, r, g, b, a);
        // 4 条沿 Y 棱边
        addBar(buf, m, x0, y0, z0, x0 + t, y1, z0 + t, r, g, b, a);
        addBar(buf, m, x1 - t, y0, z0, x1, y1, z0 + t, r, g, b, a);
        addBar(buf, m, x0, y0, z1 - t, x0 + t, y1, z1, r, g, b, a);
        addBar(buf, m, x1 - t, y0, z1 - t, x1, y1, z1, r, g, b, a);
        // 4 条沿 Z 棱边
        addBar(buf, m, x0, y0, z0, x0 + t, y0 + t, z1, r, g, b, a);
        addBar(buf, m, x1 - t, y0, z0, x1, y0 + t, z1, r, g, b, a);
        addBar(buf, m, x0, y1 - t, z0, x0 + t, y1, z1, r, g, b, a);
        addBar(buf, m, x1 - t, y1 - t, z0, x1, y1, z1, r, g, b, a);
    }

    private static void addBar(BufferBuilder buf, Matrix4f m,
                               float x0, float y0, float z0,
                               float x1, float y1, float z1,
                               int r, int g, int b, int a) {
        // 用两片正交的对角面片构成细杆，任何角度都清晰可见且顶点开销极低
        quad(buf, m, x0, y0, z0, x1, y0, z1, x1, y1, z1, x0, y1, z0, r, g, b, a);
        quad(buf, m, x0, y0, z1, x1, y0, z0, x1, y1, z0, x0, y1, z1, r, g, b, a);
    }

    private static void quad(BufferBuilder buf, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        buf.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        buf.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        buf.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }
}
