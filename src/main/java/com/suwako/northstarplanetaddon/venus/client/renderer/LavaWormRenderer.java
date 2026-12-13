package com.suwako.northstarplanetaddon.venus.client.renderer;

import com.suwako.northstarplanetaddon.venus.client.model.LavaWormModel;
import com.suwako.northstarplanetaddon.venus.entity.LavaWormEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import javax.annotation.Nullable;

/**
 * 熔管蠕虫渲染器。
 *
 * <p>模型 5.8 单位高（0.36 格）、17.9 单位长（1.12 格），判定箱 1.0×0.42 与它对齐，
 * 不需要 {@code withScale}。阴影半径 0.55 贴合它又扁又长的体型（照抄体长会得到一个假得离谱的大圆影）。</p>
 *
 * <p>{@link AutoGlowingGeoLayer} 只点亮 {@code lava_worm_glowmask.png} 里不透明的像素 ——
 * 也就是九道体节缝里的熔芯；甲片其余部分保持哑光深岩色。</p>
 *
 * <p>{@link #getRenderOffset} 负责「钻地」的视觉：实体把下沉量算在
 * {@link LavaWormEntity#getRenderSink()} 里（客户端每 tick 平滑插值），渲染器只负责整体下移，
 * 这样钻入/埋住/破土三种状态共用一条曲线，不会出现模型一帧跳进地里。</p>
 */
public class LavaWormRenderer extends GeoEntityRenderer<LavaWormEntity> {

    public LavaWormRenderer(EntityRendererProvider.Context context) {
        super(context, new LavaWormModel());
        this.shadowRadius = 0.55F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public Vec3 getRenderOffset(LavaWormEntity entity, float partialTick) {
        Vec3 base = super.getRenderOffset(entity, partialTick);
        return base.add(0.0D, entity.getRenderSink(), 0.0D);
    }

    @Override
    public RenderType getRenderType(LavaWormEntity animatable, ResourceLocation texture,
                                    @Nullable net.minecraft.client.renderer.MultiBufferSource bufferSource,
                                    float partialTick) {
        return RenderType.entityCutout(texture);
    }
}
