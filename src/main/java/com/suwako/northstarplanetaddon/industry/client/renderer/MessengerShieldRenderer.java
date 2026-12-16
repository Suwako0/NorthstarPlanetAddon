package com.suwako.northstarplanetaddon.industry.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.northstarplanetaddon.industry.client.model.MessengerShieldModel;
import com.suwako.northstarplanetaddon.industry.entity.MessengerShieldEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import javax.annotation.Nullable;

/**
 * 信使护罩渲染器。
 *
 * <p>模型在 Blockbench 中以护罩中心为原点（y=0 是球体赤道），这里整体上移到玩家胸口
 * （+{@link #CENTER_Y}），并加一点悬浮呼吸；护罩展开的前 5 tick 从 0.82 倍放大到 1 倍。</p>
 *
 * <p><b>光影兼容</b>：用普通受光的 {@link RenderType#entityTranslucent}，不再用
 * {@code entityTranslucentEmissive}。后者是全亮自发光通道，Iris / 光影包会把它当成
 * 强发光体叠加 Bloom，再叠加 128×512 贴图里接近白色的条纹，整个护罩会烧成一团白。
 * 贴图本身也已改成深青蓝底色 + 透明度（能量板约 25%–45%、金框约 60%–80%）。</p>
 */
public class MessengerShieldRenderer extends GeoEntityRenderer<MessengerShieldEntity> {

    /** 模型 y=0（护罩腰环）在玩家脚底坐标上的高度偏移。 */
    private static final double CENTER_Y = 1.28D;

    public MessengerShieldRenderer(EntityRendererProvider.Context context) {
        super(context, new MessengerShieldModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(MessengerShieldEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float age = entity.tickCount + partialTick;
        float appear = Mth.clamp((entity.tickCount + partialTick) / 5.0F, 0.0F, 1.0F);
        float scale = 0.82F + 0.18F * (1.0F - (1.0F - appear) * (1.0F - appear));
        float bob = Mth.sin(age * 0.12F) * 0.035F;
        poseStack.pushPose();
        poseStack.translate(0.0D, CENTER_Y + bob, 0.0D);
        poseStack.scale(scale, scale, scale);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(MessengerShieldEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }
}
