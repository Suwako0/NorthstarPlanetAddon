package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 水星 Boss 的<b>占位渲染器</b>：只画一个包围盒线框，不加载任何 geo / 动画 / 贴图。
 *
 * <h2>为什么这样做</h2>
 * <p>本轮的交付目标是「机制可玩、模型留空」：参考图还没出，硬塞一个 GeckoLib 模型只会让
 * 构建与运行都依赖不存在的资源。线框能让人在游戏里看清 Boss 的真实判定箱（墨丘利 1.6×3.2、
 * 雅努斯 2.2×4.0），正好用来验证技能距离与命中范围。</p>
 *
 * <h2>正式模型接上时改哪里</h2>
 * <ol>
 *   <li>把 {@code geo/entity/mercurius.geo.json} / {@code janus.geo.json} 与动画 JSON 放进资源目录；</li>
 *   <li>参考 {@code mars/AresRenderer}，把 {@code MercuryClient} 里这两个注册换成一个
 *       {@code GeoEntityRenderer} 子类（模型 / 贴图按分支取）；</li>
 *   <li>这个类留着做「模型丢失时的兜底」，比什么都不画（隐身 Boss）安全得多。</li>
 * </ol>
 */
public class PlaceholderBossRenderer<T extends Entity> extends EntityRenderer<T> {

    /** 线框颜色（每个 Boss 一个，便于一眼分辨真身与分身）。 */
    private final float red;
    private final float green;
    private final float blue;

    public PlaceholderBossRenderer(EntityRendererProvider.Context context, float shadowRadius,
                                   float red, float green, float blue) {
        super(context);
        this.shadowRadius = shadowRadius;
        this.shadowStrength = 0.7F;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        // 线框不采样贴图；返回原版白图只是为了满足抽象方法。
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        double halfWidth = entity.getBbWidth() * 0.5D;
        double height = entity.getBbHeight();
        poseStack.pushPose();
        VertexConsumer lines = bufferSource.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(poseStack, lines,
                -halfWidth, 0.0D, -halfWidth,
                halfWidth, height, halfWidth,
                this.red, this.green, this.blue, 1.0F);
        // 中段一圈细线，靠近看能判断朝向与体型比例
        double band = height * 0.55D;
        LevelRenderer.renderLineBox(poseStack, lines,
                -halfWidth * 0.85D, band, -halfWidth * 0.85D,
                halfWidth * 0.85D, band + 0.02D, halfWidth * 0.85D,
                this.red, this.green, this.blue, 0.6F);
        poseStack.popPose();
    }
}
