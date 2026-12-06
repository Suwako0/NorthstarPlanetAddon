package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 火箭装卸平台 / Rocket Loading Platform 的 Ponder 场景。
 *
 * <p>结构图 {@code shuttle_platform.nbt} 与控制器「装卸」场景的
 * {@code shuttle_loading.nbt} 使用同一张布局，因此坐标与
 * {@link ShuttlePonderScenes#loading} 一致：控制器 (3,1,5)、平台 (4,1,5)、
 * 溜槽 (4,2,5)、接口 (8,1,5)。</p>
 */
public final class PlatformPonderScene {

    public static void scene(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shuttle_platform", "Rocket Loading Platform");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos controller = util.grid().at(3, 1, 5);
        BlockPos platform = util.grid().at(4, 1, 5);
        BlockPos chute = util.grid().at(4, 2, 5);
        BlockPos dock = util.grid().at(8, 1, 5);
        Selection platformAndChute = util.select().fromTo(4, 1, 5, 4, 2, 5);
        Selection rocketArea = util.select().fromTo(6, 2, 3, 10, 7, 7);

        // 1) 紧贴控制器自动绑定
        scene.world().showSection(util.select().position(controller)
                .add(util.select().position(platform)), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(4.5, 2.0, 5.5));
        scene.idle(15);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.PLATFORM_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.overlay().showOutline(PonderPalette.GREEN, "platform", util.select().position(platform), 90);
        scene.idle(100);

        // 2) 9 格缓存对所有面开放
        scene.world().showSection(util.select().position(chute), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.PLATFORM_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(chute));
        scene.overlay().showOutline(PonderPalette.BLUE, "buffer", platformAndChute, 90);
        scene.idle(100);

        // 3) 卸货
        scene.world().showIndependentSection(rocketArea, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.5, 5.0, 5.5));
        scene.idle(20);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.PLATFORM_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dock.above(2)));
        scene.overlay().showLine(PonderPalette.OUTPUT,
                util.vector().centerOf(dock.above(2)), util.vector().centerOf(platform.above(1)), 90);
        scene.idle(100);

        // 4) 装货
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.PLATFORM_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform.above(1)));
        scene.overlay().showLine(PonderPalette.INPUT,
                util.vector().centerOf(platform.above(1)), util.vector().centerOf(dock.above(2)), 85);
        scene.idle(95);

        // 5) 只在 A 端装卸，且要等它完成
        scene.special().movePointOfInterest(controller);
        scene.overlay().showText(95)
                .sharedText(ShuttlePonderText.PLATFORM_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(controller));
        scene.overlay().showOutline(PonderPalette.GREEN, "controller", util.select().position(controller), 95);
        scene.idle(105);

        // 6) 平台界面
        scene.special().movePointOfInterest(platform);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.PLATFORM_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.overlay().showControls(util.vector().centerOf(platform).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.ROCKET_LOADING_PLATFORM.get()));
        scene.idle(100);

        // 7) 拆掉平台 = 解除绑定
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.PLATFORM_7)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.world().hideSection(platformAndChute, Direction.DOWN);
        scene.idle(100);

        scene.markAsFinished();
    }

    private PlatformPonderScene() {
    }
}
