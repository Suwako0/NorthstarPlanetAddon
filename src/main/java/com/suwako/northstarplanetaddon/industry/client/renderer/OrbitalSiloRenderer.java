package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.blockentity.OrbitalSiloBlockEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSiloStatus;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalStockSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;

/**
 * 轨道发射井渲染器（原生 {@link BlockEntityRenderer}，不碰 Flywheel）。
 *
 * <ul>
 *   <li>顶部导轨齿环随转速自转（{@code block/orbital_silo_rotor}）；</li>
 *   <li>3×3×3 井壁完整且槽内有载荷（或正在发射）时，在 3×3 井道正中央竖直渲染一根
 *       <b>~5.5 格高</b>的缩微版巨型穿甲弹体（照明弹为 ~4 格高的伞降弹体）；</li>
 *   <li>{@code LAUNCHING} 前 20 tick 原地微颤蓄力，后 20 tick 沿 +Y 加速冲出井口、直冲 64 格高空再消失。</li>
 * </ul>
 */
public class OrbitalSiloRenderer implements BlockEntityRenderer<OrbitalSiloBlockEntity> {

    public static final ModelResourceLocation ROTOR_MODEL =
            ModelResourceLocation.standalone(IndustryModule.id("block/orbital_silo_rotor"));

    /** 穿甲弹头物品模型高 23.9/16 格，缩放 3.68 后约 5.5 格高。 */
    private static final float PIERCER_SCALE = 3.68F;
    /** 穿甲弹头模型底部比原点低 3.3/16 格，缩放后需要抬起的偏移。 */
    private static final float PIERCER_BASE_LIFT = 0.20625F * PIERCER_SCALE;
    /** 照明弹物品模型高 16/16 格，缩放 4.0 后约 4.0 格高。 */
    private static final float FLARE_SCALE = 4.0F;
    /** 其余轨道载荷的默认展示比例与抬升（新载荷物品模型 16 单位高时约 3.2 格）。 */
    private static final float DEFAULT_SCALE = 3.2F;
    private static final float DEFAULT_BASE_LIFT = 0.55F;
    /** 升空段末端的上升高度（格）——弹药模型要一路冲到高空再消失，才像一次发射。 */
    public static final double LIFTOFF_TRAVEL = 64.0D;

    /** 每个载荷 id 缓存一份只读展示用 ItemStack（新载荷注册后自动按物品模型渲染）。 */
    private final Map<ResourceLocation, ItemStack> cachedPayloadStacks = new HashMap<>();

    public OrbitalSiloRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public AABB getRenderBoundingBox(OrbitalSiloBlockEntity blockEntity) {
        // 升空演出需要向上外扩到 LIFTOFF_TRAVEL 高度，避免抬头追看时被视锥剔除。
        return new AABB(blockEntity.getBlockPos()).inflate(0.5D, 0.0D, 0.5D)
                .expandTowards(0.0D, LIFTOFF_TRAVEL + 4.0D, 0.0D);
    }

    @Override
    public void render(OrbitalSiloBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float speed = blockEntity.getSpeed();
        boolean powered = Math.abs(speed) > 0.001F;
        float time = blockEntity.getLevel() == null
                ? partialTick
                : blockEntity.getLevel().getGameTime() + partialTick;
        float spin = powered ? (time * speed * 0.3F) % 360.0F : 0.0F;

        renderRotor(poseStack, bufferSource, spin, packedLight, packedOverlay);

        boolean launching = blockEntity.status() == OrbitalSiloStatus.LAUNCHING;
        if (!blockEntity.structureValid() && !launching) {
            return;
        }
        if (blockEntity.loadedPayloadCount() <= 0 && !launching) {
            return;
        }
        ResourceLocation payloadId = blockEntity.loadedPayloadId();
        if (payloadId == null) {
            payloadId = OrbitalStockSavedData.PAYLOAD_PIERCE_ROD;
        }
        float progress = launching
                ? Mth.clamp((blockEntity.launchTicks() + partialTick)
                        / (float) OrbitalSiloBlockEntity.LAUNCH_DURATION_TICKS, 0.0F, 1.0F)
                : 0.0F;
        renderPayload(blockEntity, payloadId, poseStack, bufferSource, progress, spin, time, packedLight);
    }

    private static void renderRotor(PoseStack poseStack, MultiBufferSource bufferSource,
                                    float spinDegrees, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(ROTOR_MODEL);
        if (model == mc.getModelManager().getMissingModel()) {
            return;
        }
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.cutout());
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(spinDegrees));
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        mc.getBlockRenderer().getModelRenderer()
                .renderModel(poseStack.last(), buffer, null, model,
                        1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
        poseStack.popPose();
    }

    /** 在 3×3 井道正中央竖直渲染载荷弹体：待命 / 蓄力微颤 / 加速升空。 */
    private void renderPayload(OrbitalSiloBlockEntity blockEntity, ResourceLocation payloadId,
                               PoseStack poseStack, MultiBufferSource bufferSource,
                               float launchProgress, float rotorSpin, float time, int packedLight) {
        ItemStack loaded = blockEntity.loadedPayload();
        ItemStack stack = (loaded != null && !loaded.isEmpty()) ? loaded : this.payloadStack(payloadId);
        final float scale;
        final float baseLift;
        if (OrbitalStockSavedData.PAYLOAD_PIERCE_ROD.equals(payloadId)) {
            scale = PIERCER_SCALE;
            baseLift = PIERCER_BASE_LIFT;
        } else if (OrbitalStockSavedData.PAYLOAD_FLARE_POD.equals(payloadId)) {
            scale = FLARE_SCALE;
            baseLift = 0.35F;
        } else {
            scale = DEFAULT_SCALE;
            baseLift = DEFAULT_BASE_LIFT;
        }

        // 蓄力阶段（前 50%）：原地微颤；升空阶段（后 50%）：加速冲出井口。
        float tremble = 0.0F;
        if (launchProgress > 0.0F && launchProgress <= 0.5F) {
            float charge = launchProgress / 0.5F;
            tremble = charge * 0.035F;
        }
        double rise = 0.0D;
        if (launchProgress > 0.5F) {
            float q = (launchProgress - 0.5F) / 0.5F;
            rise = LIFTOFF_TRAVEL * q * q;
        }
        double jitterX = tremble * Math.sin(time * 2.7D);
        double jitterZ = tremble * Math.cos(time * 3.1D);
        int light = (launchProgress > 0.5F || tremble > 0.0F) ? LightTexture.FULL_BRIGHT : packedLight;

        poseStack.pushPose();
        poseStack.translate(0.5D + jitterX, baseLift + rise + Math.abs(jitterX) * 0.25D, 0.5D + jitterZ);
        if (launchProgress > 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(rotorSpin * 0.4F + launchProgress * 200.0F));
        }
        poseStack.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.NONE,
                light,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                blockEntity.getLevel(),
                0);
        poseStack.popPose();
    }

    /** 按载荷注册名取物品展示栈（未注册/无物品时退回穿甲弹头）。 */
    private ItemStack payloadStack(ResourceLocation payloadId) {
        return this.cachedPayloadStacks.computeIfAbsent(payloadId, id -> {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == null || item == Items.AIR) {
                return new ItemStack(BuiltInRegistries.ITEM.get(OrbitalStockSavedData.PAYLOAD_PIERCE_ROD));
            }
            return new ItemStack(item);
        });
    }
}
