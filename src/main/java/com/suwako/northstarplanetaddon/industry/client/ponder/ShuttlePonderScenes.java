package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 自动航线控制器的 Ponder 场景。
 *
 * <p>三张场景图分别在 {@code assets/northstar_planet_addon/ponder/} 下：
 * {@code shuttle_intro.nbt}、{@code shuttle_refuel.nbt}、{@code shuttle_loading.nbt}，
 * 由仓库里的 {@code tools/ponder/PonderSchematicGen.java} 生成。场景里的坐标（{@link BlockPos}）
 * 必须与生成器打印的锚点一致，否则选区和实体方块会对不上。</p>
 *
 * <p>三个故事板都是给控制器物品注册的：玩家拿着控制器按思索键即可看到。</p>
 */
public final class ShuttlePonderScenes {

    /** 把三个故事板挂到控制器物品上（物品 id 与方块同名）。 */
    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(IndustryModule.id("shuttle_controller"))
                .addStoryBoard("shuttle_intro", ShuttlePonderScenes::intro, IndustryPonderTags.SHUTTLE_ROUTES)
                .addStoryBoard("shuttle_refuel", ShuttlePonderScenes::refuel, IndustryPonderTags.SHUTTLE_ROUTES)
                .addStoryBoard("shuttle_loading", ShuttlePonderScenes::loading, IndustryPonderTags.SHUTTLE_ROUTES);

        // 火箭加注接口 / 火箭装卸平台 各自也有一个专属场景（结构图与控制器场景共用布局）。
        helper.forComponents(IndustryModule.id("refueling_dock"))
                .addStoryBoard("shuttle_dock", DockPonderScene::scene, IndustryPonderTags.SHUTTLE_ROUTES);
        helper.forComponents(IndustryModule.id("rocket_loading_platform"))
                .addStoryBoard("shuttle_platform", PlatformPonderScene::scene, IndustryPonderTags.SHUTTLE_ROUTES);
    }

    /** 场景 1：整体流程（端点 A/B、火箭、红石、界面、装卸平台）。 */
    public static void intro(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shuttle_intro", "Automatic Shuttle Routes");
        scene.configureBasePlate(0, 0, 13);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos controller = util.grid().at(2, 1, 6);
        BlockPos platform = util.grid().at(3, 1, 6);
        BlockPos dockA = util.grid().at(8, 1, 3);
        BlockPos dockB = util.grid().at(8, 1, 9);
        BlockPos lever = util.grid().at(2, 1, 7);
        Selection rocketArea = util.select().fromTo(6, 2, 1, 10, 7, 5);

        // 1) 控制器本体
        scene.world().showSection(util.select().position(controller), Direction.DOWN);
        scene.idle(10);
        scene.special().movePointOfInterest(controller);
        scene.overlay().showText(80)
                .sharedText(ShuttlePonderText.INTRO_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(controller));
        scene.idle(90);

        // 2) 两个端点接口
        scene.world().showSection(util.select().position(dockA).add(util.select().position(dockB)), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.5, 2.0, 6.0));
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.INTRO_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA));
        scene.idle(100);

        // 3) 把火箭“降落”到 A 端
        ElementLink<WorldSectionElement> rocket =
                scene.world().showIndependentSection(rocketArea, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.5, 5.0, 3.5));
        scene.idle(20);
        scene.overlay().showText(80)
                .sharedText(ShuttlePonderText.INTRO_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(2)));
        scene.idle(90);

        // 4) 火箭必须能自主飞行
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.INTRO_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(4)));
        scene.overlay().showOutline(PonderPalette.GREEN, "rocket", rocketArea, 85);
        scene.idle(95);

        // 5) 往返飞行：起飞 → 平移 → 降落 → 返航
        scene.overlay().showText(95)
                .sharedText(ShuttlePonderText.INTRO_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(3)));
        scene.world().moveSection(rocket, new Vec3(0, 4, 0), 30);
        scene.special().movePointOfInterest(new Vec3(8.5, 8.0, 3.5));
        scene.idle(30);
        scene.world().moveSection(rocket, new Vec3(0, 0, 6), 50);
        scene.special().movePointOfInterest(new Vec3(8.5, 8.0, 9.5));
        scene.idle(55);
        scene.world().moveSection(rocket, new Vec3(0, -4, 0), 30);
        scene.idle(40);

        scene.world().moveSection(rocket, new Vec3(0, 4, 0), 30);
        scene.idle(30);
        scene.world().moveSection(rocket, new Vec3(0, 0, -6), 50);
        scene.special().movePointOfInterest(new Vec3(8.5, 8.0, 3.5));
        scene.idle(55);
        scene.world().moveSection(rocket, new Vec3(0, -4, 0), 30);
        scene.idle(30);

        // 6) 红石开关
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.special().movePointOfInterest(controller);
        scene.overlay().showText(95)
                .sharedText(ShuttlePonderText.INTRO_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(controller));
        scene.idle(25);
        scene.world().cycleBlockProperty(lever, LeverBlock.POWERED);
        scene.effects().indicateRedstone(lever);
        scene.idle(75);

        // 7) 在界面里配置
        scene.overlay().showText(95)
                .sharedText(ShuttlePonderText.INTRO_7)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(controller));
        scene.overlay().showControls(util.vector().centerOf(controller).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.SHUTTLE_CONTROLLER.get()));
        scene.idle(105);

        // 8) 可选：装卸平台
        scene.world().showSection(util.select().position(platform), Direction.DOWN);
        scene.special().movePointOfInterest(platform);
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.INTRO_8)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.idle(95);

        scene.markAsFinished();
    }

    /** 场景 2：单边加油与往返燃料门槛。 */
    public static void refuel(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shuttle_refuel", "Refuelling and Round-Trip Fuel");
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

        // 1) 控制器 + A 端 + 燃料站
        scene.world().showSection(util.select().position(controller)
                .add(fuelStation)
                .add(util.select().position(dockA)), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.0, 2.5, 3.5));
        scene.idle(15);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.REFUEL_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA));
        scene.overlay().showOutline(PonderPalette.GREEN, "dock_a", util.select().position(dockA), 90);
        scene.idle(100);

        // 2) 火箭被加满
        scene.world().showIndependentSection(rocketArea, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 5.0, 3.5));
        scene.idle(20);
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.REFUEL_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(1)));
        scene.idle(95);

        // 3) 往返用量
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.REFUEL_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA.above(3)));
        scene.overlay().showOutline(PonderPalette.BLUE, "rocket", rocketArea, 90);
        scene.idle(100);

        // 4) B 端只定位
        scene.world().showSection(util.select().position(dockB), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 2.5, 8.5));
        scene.overlay().showText(95)
                .sharedText(ShuttlePonderText.REFUEL_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockB));
        scene.overlay().showOutline(PonderPalette.RED, "dock_b", util.select().position(dockB), 95);
        scene.idle(105);

        // 5) 返程油来自 A
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.REFUEL_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dockA));
        scene.overlay().showLine(PonderPalette.GREEN,
                new Vec3(10.5, 2.5, 3.5), new Vec3(10.5, 2.5, 8.5), 90);
        scene.idle(100);

        scene.markAsFinished();
    }

    /** 场景 3：装卸平台的放置、缓存与两种模式。 */
    public static void loading(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("shuttle_loading", "Rocket Loading Platform");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos controller = util.grid().at(3, 1, 5);
        BlockPos platform = util.grid().at(4, 1, 5);
        BlockPos chute = util.grid().at(4, 2, 5);
        BlockPos dock = util.grid().at(8, 1, 5);
        Selection rocketArea = util.select().fromTo(6, 2, 3, 10, 7, 7);

        // 1) 平台紧贴控制器放置
        scene.world().showSection(util.select().position(controller)
                .add(util.select().position(platform)), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(4.5, 2.0, 5.5));
        scene.idle(15);
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.LOADING_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.overlay().showOutline(PonderPalette.GREEN, "platform", util.select().position(platform), 85);
        scene.idle(95);

        // 2) 缓存对所有面开放
        scene.world().showSection(util.select().position(chute), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.LOADING_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(chute));
        scene.overlay().showOutline(PonderPalette.BLUE, "buffer",
                util.select().fromTo(4, 1, 5, 4, 2, 5), 90);
        scene.idle(100);

        // 3) 卸货
        scene.world().showIndependentSection(rocketArea, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(8.5, 5.0, 5.5));
        scene.idle(20);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.LOADING_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(dock.above(2)));
        scene.overlay().showLine(PonderPalette.OUTPUT,
                util.vector().centerOf(dock.above(2)), util.vector().centerOf(platform.above(1)), 90);
        scene.idle(100);

        // 4) 装货
        scene.overlay().showText(85)
                .sharedText(ShuttlePonderText.LOADING_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform.above(1)));
        scene.overlay().showLine(PonderPalette.INPUT,
                util.vector().centerOf(platform.above(1)), util.vector().centerOf(dock.above(2)), 85);
        scene.idle(95);

        // 5) 装卸完成才开始停靠倒计时
        scene.special().movePointOfInterest(controller);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.LOADING_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(controller));
        scene.overlay().showOutline(PonderPalette.GREEN, "controller", util.select().position(controller), 90);
        scene.idle(100);

        // 6) 平台界面
        scene.special().movePointOfInterest(platform);
        scene.overlay().showText(90)
                .sharedText(ShuttlePonderText.LOADING_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(platform));
        scene.overlay().showControls(util.vector().centerOf(platform).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.ROCKET_LOADING_PLATFORM.get()));
        scene.idle(100);

        scene.markAsFinished();
    }

    private ShuttlePonderScenes() {
    }
}
