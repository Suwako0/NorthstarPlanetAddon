package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 钛离心机 / Titanium Centrifuge 的 Ponder 场景。
 *
 * <p>结构图 {@code titanium_centrifuge.nbt}：机器 (5,1,5) 正面朝北、背面接轴；
 * 上方溜槽 (5,2,5)，侧面管道 (6..7,1,5) 接输出罐 (8,1,5)。</p>
 */
public final class CentrifugePonderScene {

    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(IndustryModule.id("titanium_centrifuge"))
                .addStoryBoard("titanium_centrifuge", CentrifugePonderScene::scene,
                        IndustryPonderTags.INDUSTRY_MACHINES);
    }

    public static void scene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("titanium_centrifuge", "Titanium Centrifuge");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos machine = util.grid().at(5, 1, 5);
        BlockPos shaftA = util.grid().at(5, 1, 6);
        BlockPos shaftB = util.grid().at(5, 1, 7);
        BlockPos cogwheel = util.grid().at(5, 1, 8);
        BlockPos chute = util.grid().at(5, 2, 5);
        BlockPos tank = util.grid().at(8, 1, 5);

        Selection drive = util.select().fromTo(5, 1, 5, 5, 1, 8);
        Selection outputs = util.select().fromTo(6, 1, 5, 8, 2, 5);

        // 1) 机体
        scene.world().showSection(util.select().position(machine), Direction.DOWN);
        scene.special().movePointOfInterest(machine);
        scene.idle(10);
        scene.overlay().showText(85)
                .sharedText(MachinePonderText.CENTRIFUGE_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.idle(95);

        // 2) 动力：背面接轴，无最低转速
        scene.world().showSection(util.select().position(shaftA)
                .add(util.select().position(shaftB))
                .add(util.select().position(cogwheel)), Direction.DOWN);
        scene.world().setKineticSpeed(drive, 64);
        scene.effects().rotationSpeedIndicator(machine);
        scene.effects().rotationDirectionIndicator(machine);
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.CENTRIFUGE_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(shaftA));
        scene.idle(100);

        // 3) 输入
        scene.world().showSection(util.select().position(chute), Direction.DOWN);
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.CENTRIFUGE_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(chute));
        scene.overlay().showOutline(PonderPalette.INPUT, "input", util.select().position(machine), 90);
        scene.idle(100);

        // 4) 输出罐与输出槽
        scene.world().showSection(outputs, Direction.DOWN);
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.CENTRIFUGE_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(tank));
        scene.overlay().showOutline(PonderPalette.OUTPUT, "output", outputs, 95);
        scene.idle(105);

        // 5) 真空配方
        scene.overlay().showText(105)
                .sharedText(MachinePonderText.CENTRIFUGE_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.overlay().showOutline(PonderPalette.GREEN, "vacuum", util.select().position(machine), 105);
        scene.idle(115);

        // 6) 暂停规则
        scene.overlay().showText(100)
                .sharedText(MachinePonderText.CENTRIFUGE_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.idle(110);

        // 7) 界面
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.CENTRIFUGE_7)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.overlay().showControls(util.vector().centerOf(machine).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.TITANIUM_CENTRIFUGE.get()));
        scene.idle(105);

        scene.markAsFinished();
    }

    private CentrifugePonderScene() {
    }
}
