package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.VacuumPumpBlock;
import com.suwako.northstarplanetaddon.industry.blockentity.VacuumPumpBlockEntity;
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
import net.minecraft.world.level.block.state.BlockState;

/**
 * 真空装置转子渲染器（原生 {@link BlockEntityRenderer}，<b>不碰 Flywheel</b>）。
 *
 * <p>模型拆成两份：</p>
 * <ul>
 *   <li>{@code vacuum_pump.json} —— 不动件（壳体 / 黄铜护角 / 进气环 / 背驱轮毂），blockstate 直接引用；
 *       图标用的 {@code vacuum_pump_active.json} 只覆盖 LED 贴图变量；</li>
 *   <li>{@code vacuum_pump_rotor.json} —— 16 片叶轮 + 轮毂，只由本渲染器绘制。</li>
 * </ul>
 *
 * <p>转速来源是 Create 的「有效转速」：{@code |getSpeed()| > 0} 且开关开着就转，
 * 与真空状态 / 缓存是否满无关。用 {@code status() == WORKING} 驱动会让叶轮在「缓存满 / 非真空」时
 * 突然冻结，看起来像机器卡住；但开关关闭时机器确实不该动，所以那一层要单独挡掉。</p>
 */
public class VacuumPumpRenderer implements BlockEntityRenderer<VacuumPumpBlockEntity> {

    /** 只含转动部件的模型（Blockbench 工程里按 {@code rotor_} 前缀拆出）。 */
    public static final ModelResourceLocation ROTOR_MODEL =
            ModelResourceLocation.standalone(IndustryModule.id("block/vacuum_pump_rotor"));

    /** 角速度系数：与同模块其它机器保持一致（time * speed * K）。 */
    private static final float SPIN_SCALE = 0.3F;

    /** 兜底叶轮用的贴图（转子模型缺失时才会用到）。 */
    private static final ResourceLocation FALLBACK_TEXTURE =
            IndustryModule.id("textures/block/vacuum_pump.png");

    public VacuumPumpRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(VacuumPumpBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = blockEntity.getBlockState();
        if (!state.hasProperty(VacuumPumpBlock.FACING)) {
            return;
        }

        float speed = blockEntity.getSpeed();
        // 「关机还转」的修复：开关关掉后机器不工作、也不消耗应力，叶轮却还按 getSpeed() 空转，
        // 看起来像没关掉。所以旋转与否 = 有动力 <b>且</b> 开关开着；关着时停在固定角度。
        boolean powered = Math.abs(speed) > 0.001F && blockEntity.isEnabled();
        float time = blockEntity.getLevel() == null
                ? partialTick
                : blockEntity.getLevel().getGameTime() + partialTick;
        float spin = powered ? (time * speed * SPIN_SCALE) % 360.0F : 0.0F;

        renderRotor(state, poseStack, bufferSource, spin, packedLight, packedOverlay);
    }

    /**
     * 把拆出来的叶轮按「机体朝向 + 自转角」画出来。
     *
     * <p>叶轮绕模型自身的 <b>+Z</b>（吸气口轴线）自转，所以先摆机体朝向、再叠加自转，
     * 两者都绕方块中心 (0.5, 0.5, 0.5) 进行 —— 旋转原点放在方块角上时只有
     * {@code facing=north} 能对上。</p>
     */
    private static void renderRotor(BlockState state, PoseStack poseStack, MultiBufferSource bufferSource,
                                    float spinDegrees, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(ROTOR_MODEL);
        Direction facing = state.getValue(VacuumPumpBlock.FACING);

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        applyFacing(poseStack, facing);
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinDegrees));
        poseStack.translate(-0.5D, -0.5D, -0.5D);

        if (model == mc.getModelManager().getMissingModel()) {
            // 兜底：转子模型没被资源加载器认出来时（ModelEvent.RegisterAdditional 漏登记、
            // 或 JSON 路径写错），至少画一张会转的盘面，而不是整台机器少一截。
            renderFallbackRotor(poseStack, bufferSource, packedLight);
        } else {
            VertexConsumer buffer = bufferSource.getBuffer(RenderType.cutout());
            mc.getBlockRenderer().getModelRenderer()
                    .renderModel(poseStack.last(), buffer, null, model,
                            1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
        }
        poseStack.popPose();
    }

    /**
     * 机体朝向 → 位姿旋转。
     *
     * <p>模型正面是 <b>-Z（北）</b>，blockstate 的 {@code y:90} 对应位姿的 <b>-90</b>（不是 +90），
     * {@code x:90} 同理对应 <b>-90</b>。这张表和 {@code blockstates/vacuum_pump.json}
     * 一一对应，改一个必须改另一个。</p>
     */
    private static void applyFacing(PoseStack poseStack, Direction facing) {
        switch (facing) {
            case NORTH -> {
                // blockstate: 无附加旋转
            }
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));   // y: 180
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));    // y: 90
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-270.0F));   // y: 270
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));    // x: 90
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(-270.0F));     // x: 270
        }
    }

    /**
     * 兜底叶轮：8 片径向竖面，只用贴图上的一块纯色区域绘制，不依赖任何模型文件。
     *
     * <p>坐标以<b>方块中心为原点</b>（调用方已经 translate 到中心），所以叶轮平面是 z = -0.3，
     * 叶片从半径 0.06 伸到 0.25（= 模型空间 r 1..4）。</p>
     */
    private static void renderFallbackRotor(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(FALLBACK_TEXTURE));
        // 贴图里 blade 材质块的位置（64x64 图集的 (32,16)-(48,32) 区域），归一化到 0..1。
        float u0 = 0.5F, u1 = 0.75F, v0 = 0.25F, v1 = 0.5F;
        float z = -0.3F;
        for (int i = 0; i < 8; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(i * 45.0F));
            quad(poseStack, buffer, -0.03F, 0.06F, 0.03F, 0.25F, z, u0, v0, u1, v1, packedLight);
            poseStack.popPose();
        }
    }

    /** 一片双面竖面（局部平面 z 固定，从 (x0,y0) 到 (x1,y1)）。 */
    private static void quad(PoseStack poseStack, VertexConsumer buffer, float x0, float y0, float x1, float y1,
                             float z, float u0, float v0, float u1, float v1, int light) {
        PoseStack.Pose pose = poseStack.last();
        // 正面（法线 +Z）
        vertex(pose, buffer, x0, y0, z, u0, v0, light, 1.0F);
        vertex(pose, buffer, x1, y0, z, u1, v0, light, 1.0F);
        vertex(pose, buffer, x1, y1, z, u1, v1, light, 1.0F);
        vertex(pose, buffer, x0, y1, z, u0, v1, light, 1.0F);
        // 背面（法线 -Z，绕序反过来，贴图靠 entityCutoutNoCull 双面渲染）
        vertex(pose, buffer, x0, y1, z, u0, v1, light, -1.0F);
        vertex(pose, buffer, x1, y1, z, u1, v1, light, -1.0F);
        vertex(pose, buffer, x1, y0, z, u1, v0, light, -1.0F);
        vertex(pose, buffer, x0, y0, z, u0, v0, light, -1.0F);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z,
                               float u, float v, int light, float normalZ) {
        buffer.addVertex(pose.pose(), x, y, z)
                .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose.copy(), 0.0F, 0.0F, normalZ);
    }
}
