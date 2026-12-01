package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.suwako.northstarplanetaddon.mercury.entity.BlazingSunfishEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/**
 * 灼阳鱼王渲染器：完全复用 {@link BlazingSunfishRenderer} 的骨架、贴图与自发光层，
 * 只把整体放大 1.8 倍（设计案 5.1「复用现有资产，放大 1.8 倍」）。
 *
 * <p>没有新贴图、没有新 geo —— 这是本设计案「能用现成资产就不新建」原则的直接体现：
 * 玩家看到的是同一条鱼，但大一圈、亮一圈，在风暴里一眼可辨。</p>
 */
public class SunfishKingRenderer extends BlazingSunfishRenderer {

    /** 1.8 倍，与碰撞箱 2.8 × 2.4 对得上。 */
    private static final float KING_SCALE = 1.8F;

    /** 放大后模型中心下移，让鱼的躯干落在判定箱中部。 */
    private static final float MODEL_Y_OFFSET = -0.62F;

    public SunfishKingRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void scale(BlazingSunfishEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.translate(0.0F, MODEL_Y_OFFSET, 0.0F);
        poseStack.scale(KING_SCALE, KING_SCALE, KING_SCALE);
    }
}
