package com.suwako.northstarplanetaddon.mercury.client.renderer;

import com.suwako.northstarplanetaddon.mercury.client.model.SandMantisModel;
import com.suwako.northstarplanetaddon.mercury.entity.SandMantisEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 伏沙石螂渲染器。
 *
 * <p>模型按 1 单位 = 1/16 格制作，体长约 0.97 格、高 0.34 格，所以不额外缩放；阴影半径 0.34
 * 贴合它贴地的体型。埋沙态靠 {@code burrow} 动画把整条骨骼链压进地面，只留背脊，不需要渲染器
 * 再平移。</p>
 */
public class SandMantisRenderer extends GeoEntityRenderer<SandMantisEntity> {

    public SandMantisRenderer(EntityRendererProvider.Context context) {
        super(context, new SandMantisModel());
        this.shadowRadius = 0.34F;
    }
}
