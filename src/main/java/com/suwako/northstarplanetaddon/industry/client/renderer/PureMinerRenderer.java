package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.PureMinerBlock;
import com.suwako.northstarplanetaddon.industry.blockentity.PureMinerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 纯净集矿器渲染器（原生 {@link BlockEntityRenderer}，不碰 Flywheel）。
 *
 * <p>模型被拆成两部分（见 {@code tools/split-miner-drill.ps1}）：</p>
 * <ul>
 *   <li>{@code pure_miner_body.json}：不动的机体，由 blockstate 直接渲染；</li>
 *   <li>{@code pure_miner_drill.json}：螺旋叶片 / 钻杆 / 钻尖 / 轮毂 / 轴承，本渲染器绘制。</li>
 * </ul>
 *
 * <p>钻头由「有效转速」驱动：只要接上应力（{@code |getSpeed()| > 0}）就持续自转并上下掘进，
 * 不受缓存满 / 缺钻头 / 非真空这类状态影响 —— 那些状态只决定采不采矿。</p>
 */
public class PureMinerRenderer implements BlockEntityRenderer<PureMinerBlockEntity> {

    /** 只含转动部件的模型（由 tools/split-miner-drill.ps1 从 pure_miner.json 拆出）。 */
    public static final ModelResourceLocation DRILL_MODEL =
            ModelResourceLocation.standalone(IndustryModule.id("block/pure_miner_drill"));

    /** 兜底钻头用的贴图（模型缺失时才会用到）。 */
    private static final ResourceLocation FALLBACK_TEXTURE =
            IndustryModule.id("textures/block/industry_steel.png");

    /** 掘进振幅（格）。 */
    private static final float BOB_AMPLITUDE = 0.035F;

    public PureMinerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PureMinerBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // 单体 1×1×1 机器：转速就是自身的网络速度（两格高时代的中继转发已随 WP-8.1 删除）。
        float speed = blockEntity.getSpeed();
        boolean powered = Math.abs(speed) > 0.001F;
        float time = blockEntity.getLevel() == null
                ? partialTick
                : blockEntity.getLevel().getGameTime() + partialTick;
        float angle = (time * speed * 0.3F) % 360.0F;
        float bob = powered ? Mth.sin(time * 0.25F) * BOB_AMPLITUDE : 0.0F;

        renderDrill(blockEntity.getBlockState(), poseStack, bufferSource, angle, bob, packedLight, packedOverlay);
    }

    /**
     * 模型朝向 → {@code Axis.YP.rotationDegrees} 的角度。
     *
     * <p>模型正面是 <b>-Z（北）</b>：blockstate 里 {@code facing=north} 用 {@code y:0}，
     * 所以「模型 -Z 指向 FACING」等价于「模型 +Z 指向 FACING 的反面」。
     * MC blockstate 的 {@code y:90} 对应这里的 <b>-90</b>（不是 +90）。</p>
     */
    private static float modelYRot(Direction facing) {
        return -facing.getOpposite().toYRot();
    }

    /** 把拆出来的钻头模型按「机体朝向 + 自转角」画出来。 */
    private static void renderDrill(BlockState state, PoseStack poseStack, MultiBufferSource bufferSource,
                                    float spinDegrees, float bob, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(DRILL_MODEL);
        if (model == mc.getModelManager().getMissingModel()) {
            // 兜底：拆出来的钻头模型没被资源加载器认出来时，画一个简化的四叶钻头，
            // 至少保证「转起来」这件事成立（不会因为模型缺失整台机器少一截）。
            renderFallbackDrill(state, poseStack, bufferSource, spinDegrees, bob, packedLight);
            return;
        }
        float yRot = state.hasProperty(PureMinerBlock.FACING)
                ? modelYRot(state.getValue(PureMinerBlock.FACING))
                : 0.0F;

        VertexConsumer buffer = bufferSource.getBuffer(RenderType.cutout());
        poseStack.pushPose();
        // 钻头绕方块中心的竖直轴转：先移到中心，叠加机体朝向与自转，再移回模型原点。
        poseStack.translate(0.5D, bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot + spinDegrees));
        poseStack.translate(-0.5D, 0.0D, -0.5D);
        mc.getBlockRenderer().getModelRenderer()
                .renderModel(poseStack.last(), buffer, null, model,
                        1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
        poseStack.popPose();
    }

    /** 兜底钻头：四片径向竖面，只用纯色绘制，不依赖任何模型文件。 */
    private static void renderFallbackDrill(BlockState state, PoseStack poseStack, MultiBufferSource bufferSource,
                                            float spinDegrees, float bob, int packedLight) {
        float yRot = state.hasProperty(PureMinerBlock.FACING)
                ? modelYRot(state.getValue(PureMinerBlock.FACING))
                : 0.0F;
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityCutout(FALLBACK_TEXTURE));
        poseStack.pushPose();
        poseStack.translate(0.5D, bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot + spinDegrees));
        for (int i = 0; i < 4; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(i * 90.0F));
            radialQuad(poseStack, buffer, 0.05F, 0.30F, 0.20F, 0.80F, packedLight, 0.82F, 0.86F, 0.90F, 1.0F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** 一片径向竖面（位于局部 z = 0，沿 +X 从 x0 到 x1，高度 y0 到 y1）。 */
    private static void radialQuad(PoseStack poseStack, VertexConsumer buffer, float x0, float y0, float x1, float y1,
                                   int light, float r, float g, float b, float a) {
        PoseStack.Pose pose = poseStack.last();
        vertex(pose, buffer, x0, y0, 0.0F, 0.0F, 0.0F, light, r, g, b, a);
        vertex(pose, buffer, x1, y0, 0.0F, 1.0F, 0.0F, light, r, g, b, a);
        vertex(pose, buffer, x1, y1, 0.0F, 1.0F, 1.0F, light, r, g, b, a);
        vertex(pose, buffer, x0, y1, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
        vertex(pose, buffer, x0, y1, 0.0F, 0.0F, 1.0F, light, r, g, b, a);
        vertex(pose, buffer, x1, y1, 0.0F, 1.0F, 1.0F, light, r, g, b, a);
        vertex(pose, buffer, x1, y0, 0.0F, 1.0F, 0.0F, light, r, g, b, a);
        vertex(pose, buffer, x0, y0, 0.0F, 0.0F, 0.0F, light, r, g, b, a);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z,
                               float u, float v, int light, float r, float g, float b, float a) {
        buffer.addVertex(pose.pose(), x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose.copy(), 0.0F, 0.0F, 1.0F);
    }
}
