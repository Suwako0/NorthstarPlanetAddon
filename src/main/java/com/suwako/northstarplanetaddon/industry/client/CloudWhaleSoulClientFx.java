package com.suwako.northstarplanetaddon.industry.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.NorthstarPlanetAddon;
import com.suwako.northstarplanetaddon.fx.TechParticleOptions;
import com.suwako.northstarplanetaddon.fx.client.TechVfxRenderer;
import com.suwako.northstarplanetaddon.industry.soul.CloudWhaleSoulEffect;
import com.suwako.northstarplanetaddon.venus.entity.boss.NepheleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 云鲸魂灵的飞行环绕特效（纯客户端）。
 *
 * <p>复刻云鲸 BOSS 冠冕光环 {@code NepheleRenderer.CloudHaloLayer#renderCrownCloudHalo}
 * 的同一套 {@link TechVfxRenderer} 绘制原语：两条蓬松云瓣水平花环、6 朵/星交错的环绕小元素、
 * 一轮倾斜的虹彩云丝环。飞到头顶上方（约 1.48 格）缩到适合玩家的尺寸（{@code scale = 0.66}），
 * 只在玩家穿着云鲸魂灵并且处于创造飞行模式（{@code abilities.flying}）时显示。</p>
 *
 * <p>同时每 5 tick 客户端本地补一朵沿环缓慢飘散的云絮、每 15 tick 一颗小星粒；
 * 云絮用非加色云粒子，光影下不会像高亮特效一样被 Bloom 放大。</p>
 */
@EventBusSubscriber(modid = NorthstarPlanetAddon.MODID, value = Dist.CLIENT)
public final class CloudWhaleSoulClientFx {

    private static final double MAX_RENDER_DIST_SQR = 96.0D * 96.0D;
    private static final double MAX_PARTICLE_DIST_SQR = 48.0D * 48.0D;

    private CloudWhaleSoulClientFx() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;

        for (Player player : level.players()) {
            if (!CloudWhaleSoulEffect.isFlightActive(player)) {
                continue;
            }
            double dx = player.getX() - cam.x;
            double dy = player.getY() - cam.y;
            double dz = player.getZ() - cam.z;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQR) {
                continue;
            }
            if (vc == null) {
                vc = buffers.getBuffer(RenderType.lightning());
            }
            Vec3 pos = player.getPosition(partialTick);
            float time = player.tickCount + partialTick;
            poseStack.pushPose();
            poseStack.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
            renderCloudOrbit(poseStack, vc, time);
            poseStack.popPose();
        }
        if (vc != null) {
            buffers.endBatch(RenderType.lightning());
        }
    }

    /** 与 NepheleRenderer 的 crown cloud halo 同源，只是缩到玩家尺度。 */
    private static void renderCloudOrbit(PoseStack poseStack, VertexConsumer vc, float time) {
        float scale = 0.66F;
        float y = 1.48F + 0.06F * Mth.sin(time * 0.12F);
        float rot = time * 0.025F * 0.90F;
        float pulse = 0.84F + 0.16F * Mth.sin(time * 0.14F);
        float alpha = 0.55F * pulse;

        int primary = NepheleEntity.COLOR_SKY_MIST;
        int accent = NepheleEntity.COLOR_AZURE_HALO;
        int white = NepheleEntity.COLOR_CLOUD_WHITE;

        // 1. 两条水平蓬松云瓣花环（外大内小、反向轻旋）
        Matrix4f m = poseStack.last().pose();
        TechVfxRenderer.drawCloudWreathXZ(m, vc, y,
                1.38F * scale, 0.22F * scale, 10, 0.18F * scale, rot, primary, alpha * 0.76F);
        TechVfxRenderer.drawCloudWreathXZ(m, vc, y + 0.03F,
                1.22F * scale, 0.14F * scale, 8, 0.10F * scale, -rot * 1.3F, 0xFFFFFF, alpha * 0.62F);

        // 2. 6 朵沿环漂浮的小云团 / 交错闪烁的四芒星
        for (int i = 0; i < 6; i++) {
            float ang = rot * 0.8F + i * (Mth.TWO_PI / 6.0F);
            float r = 1.56F * scale;
            float bob = 0.14F * Mth.sin(time * 0.16F + i * 1.1F);
            if ((i & 1) == 0) {
                TechVfxRenderer.drawCloudPuff3D(m, vc,
                        Mth.cos(ang) * r, y + bob, Mth.sin(ang) * r,
                        0.24F * scale, primary, white, alpha * 0.66F);
            } else {
                float twinkle = 0.70F + 0.30F * Mth.sin(time * 0.32F + i * 1.7F);
                TechVfxRenderer.drawStar3D(m, vc,
                        Mth.cos(ang) * r, y + bob + 0.06F, Mth.sin(ang) * r,
                        0.24F * scale * twinkle, 0.06F * scale * twinkle,
                        accent, alpha * 0.90F * twinkle);
            }
        }

        // 3. 倾斜的虹彩云丝环（对应云鲸 P2+ 的副光环）
        poseStack.pushPose();
        poseStack.translate(0.0F, y + 0.03F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(10.0F * Mth.sin(time * 0.08F)));
        TechVfxRenderer.drawCloudWreathXZ(poseStack.last().pose(), vc, 0.08F,
                1.72F * scale, 0.18F * scale, 8, 0.11F * scale, -rot * 1.1F,
                accent, alpha * 0.46F);
        poseStack.popPose();
    }

    /** 客户端本地云絮/星粒：只在穿着云鲸魂灵且飞行模式时出现。 */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        long gameTime = level.getGameTime();
        boolean cloudTick = gameTime % 5L == 0L;
        boolean starTick = gameTime % 15L == 0L;
        if (!cloudTick && !starTick) {
            return;
        }
        for (Player player : level.players()) {
            if (!CloudWhaleSoulEffect.isFlightActive(player)
                    || player.distanceToSqr(mc.player) > MAX_PARTICLE_DIST_SQR) {
                continue;
            }
            RandomSource rand = player.getRandom();
            double ang = rand.nextDouble() * Mth.TWO_PI;
            double r = 0.75D + rand.nextDouble() * 0.32D;
            double px = player.getX() + Math.cos(ang) * r;
            double py = player.getY() + 1.32D + rand.nextDouble() * 0.34D;
            double pz = player.getZ() + Math.sin(ang) * r;
            if (cloudTick) {
                level.addParticle(
                        TechParticleOptions.cloud(NepheleEntity.COLOR_CLOUD_WHITE,
                                NepheleEntity.COLOR_AZURE_HALO, 0.26F, 0.04F, 18, -0.002F),
                        px, py, pz,
                        -Math.sin(ang) * 0.018D, 0.012D, Math.cos(ang) * 0.018D);
            }
            if (starTick) {
                level.addParticle(
                        TechParticleOptions.star(NepheleEntity.COLOR_STAR_GOLD,
                                NepheleEntity.COLOR_SKY_MIST, 0.20F, 0.03F, 16, -0.004F),
                        px, py + 0.12D, pz, 0.0D, 0.018D, 0.0D);
            }
        }
    }
}
