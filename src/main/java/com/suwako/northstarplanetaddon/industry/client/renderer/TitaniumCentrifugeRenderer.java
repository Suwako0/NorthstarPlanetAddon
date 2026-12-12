package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.TitaniumCentrifugeBlock;
import com.suwako.northstarplanetaddon.industry.blockentity.TitaniumCentrifugeBlockEntity;
import com.suwako.northstarplanetaddon.industry.machine.CentrifugeStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 钛离心机转子渲染器（原生 {@link BlockEntityRenderer}，不碰 Flywheel）。
 *
 * <p>模型拆成两份：</p>
 * <ul>
 *   <li>{@code titanium_centrifuge.json} —— 不动件（框架、立柱、舷窗环、侧管、背板），blockstate 直接引用；</li>
 *   <li>{@code titanium_centrifuge_rotor.json} —— 离心碗（两级 8 边形碟 + 中轴），只由本渲染器绘制。</li>
 * </ul>
 *
 * <p>转子的自转轴 = 方块 {@code FACING} 轴（观察窗法线方向），所以先摆朝向、再叠加自转，
 * 两者都绕方块中心进行。状态语义沿用原实现：只有 {@link CentrifugeStatus#isRunning()} 时转，
 * 转速取 {@code getSpeed()}（单体机器只有自身网络速度）。</p>
 */
public class TitaniumCentrifugeRenderer implements BlockEntityRenderer<TitaniumCentrifugeBlockEntity> {

    /** 只含转动部件的模型（Blockbench 工程里按 {@code rotor_} 前缀拆出）。 */
    public static final ModelResourceLocation ROTOR_MODEL =
            ModelResourceLocation.standalone(IndustryModule.id("block/titanium_centrifuge_rotor"));

    private static final float SPIN_SCALE = 0.3F;

    public TitaniumCentrifugeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TitaniumCentrifugeBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = blockEntity.getBlockState();
        if (!state.hasProperty(TitaniumCentrifugeBlock.FACING)) {
            return;
        }

        CentrifugeStatus status = blockEntity.status();
        // 转动只看「有没有应力」：按 status 驱动会让机器在"待料 / 非真空 / 缓存满"时看起来卡死。
        // 单体 1×1×1 机器：转速就是自身的网络速度（两格高时代的中继转发已随 WP-8.1 删除）。
        float speed = blockEntity.getSpeed();
        boolean powered = Math.abs(speed) > 0.001F;
        float time = blockEntity.getLevel() == null
                ? partialTick
                : blockEntity.getLevel().getGameTime() + partialTick;
        float spin = powered ? (time * speed * SPIN_SCALE) % 360.0F : 0.0F;

        renderRotor(state, poseStack, bufferSource, spin, packedLight, packedOverlay);
    }

    private static void renderRotor(BlockState state, PoseStack poseStack, MultiBufferSource bufferSource,
                                    float spinDegrees, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(ROTOR_MODEL);
        if (model == mc.getModelManager().getMissingModel()) {
            // 转子模型未登记 / 路径写错时不画任何东西也比画错几何安全：方块本体仍在。
            return;
        }
        Direction facing = state.getValue(TitaniumCentrifugeBlock.FACING);

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        applyFacing(poseStack, facing);
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinDegrees));
        poseStack.translate(-0.5D, -0.5D, -0.5D);

        VertexConsumer buffer = bufferSource.getBuffer(RenderType.cutout());
        mc.getBlockRenderer().getModelRenderer()
                .renderModel(poseStack.last(), buffer, null, model,
                        1.0F, 1.0F, 1.0F, packedLight, packedOverlay);

        poseStack.popPose();
    }

    /**
     * 机体朝向 → 位姿旋转，逐项对应 {@code blockstates/titanium_centrifuge.json}。
     *
     * <p>模型正面是 <b>-Z（北）</b>：blockstate 的 {@code y: 90} 对应位姿 <b>-90</b>，
     * {@code x: 90} 同理对应 <b>-90</b>。改一个必须同时改另一个。</p>
     */
    private static void applyFacing(PoseStack poseStack, Direction facing) {
        switch (facing) {
            case NORTH -> {
                // blockstate: 无附加旋转
            }
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-270.0F));
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(-270.0F));
        }
    }
}
