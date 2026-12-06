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
 * 火箭加注接口 / Refueling Dock 的 Ponder 场景。
 *
 * <p>结构图 {@code shuttle_dock.nbt} 与控制器「加注」场景的
 * {@code shuttle_refuel.nbt} 使用同一张布局（由
 * {@code tools/ponder/PonderSchematicGen.java} 同时写出），因此这里的坐标与
 * {@link ShuttlePonderScenes#refuel} 一致：控制器 (2,1,5)、A 端 (6,1,3)、B 端 (6,1,8)、
 * 储罐 (10,1,3)、泵 (9,1,3)。</p>
 */
public final class DockPonderScene {

    public static void scene(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shuttle_dock", "Refueling Dock");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos controller = util.grid().at(2, 1, 5);
        BlockPos dockA = util.grid().at(6, 1, 3);
        BlockPos dockB = util.grid().at(6, 1, 8);
        Selection fuelStation = util.select().fromTo(10, 1, 3, 10, 2, 3)
                .add(util.select().fromTo(7, 1, 3, 9, 1, 3));
        Selection rocketArea = util.select().fromTo(4, 2, 1, 8, 7, 5);

        // 1) 接口本体：着陆平台 + 停靠锚点
        scene.world().showSection(util.select().position(dockA), Direction.DOWN);
        scene.special().movePointOfInterest(dockA);
        scene.idle(10);
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.DOCK_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA));
        scene.overlay().showOutline(PonderPalette.GREEN, "dock_a", util.select().position(dockA), 85);
        scene.idle(95);

        // 2) 在控制器里绑定端点
        scene.world().showSection(util.select().position(controller), Direction.DOWN);
        scene.special().movePointOfInterest(controller);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.DOCK_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(controller));
        scene.idle(100);

        // 3) 只进不出的燃料缓存
        scene.world().showSection(fuelStation, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.5, 2.5, 3.5));
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.DOCK_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(util.grid().at(9, 1, 3)));
        scene.overlay().showOutline(PonderPalette.BLUE, "fuel",
                util.select().fromTo(7, 1, 3, 10, 2, 3), 90);
        scene.idle(100);

        // 4) 停靠的火箭被加满
        scene.world().showIndependentSection(rocketArea, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 5.0, 3.5));
        scene.idle(20);
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.DOCK_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(2)));
        scene.idle(95);

        // 5) B 端拒收燃料
        scene.world().showSection(util.select().position(dockB), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 2.5, 8.5));
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.DOCK_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockB));
        scene.overlay().showOutline(PonderPalette.RED, "dock_b", util.select().position(dockB), 90);
        scene.idle(100);

        // 6) 接口界面：别名 / 缓存 / 端点归属 / 解除绑定
        scene.special().movePointOfInterest(dockA);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.DOCK_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA));
        scene.overlay().showControls(util.vector().centerOf(dockA).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.REFUELING_DOCK.get()));
        scene.idle(100);

        scene.markAsFinished();
    }

    private DockPonderScene() {
    }
}
