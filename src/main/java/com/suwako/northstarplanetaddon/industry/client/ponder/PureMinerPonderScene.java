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
 * 纯净集矿器 / Pure Miner 的 Ponder 场景。
 *
 * <p>结构图 {@code pure_miner.nbt}：月岩展示台，机器 (5,1,5) 朝北（输出侧），
 * 动力从东侧（FACING 的顺时针面）接入：(6,1,5)/(7,1,5) 轴 + (8,1,5) 齿轮。</p>
 */
public final class PureMinerPonderScene {

    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(IndustryModule.id("pure_miner"))
                .addStoryBoard("pure_miner", PureMinerPonderScene::scene, IndustryPonderTags.INDUSTRY_MACHINES);
    }

    public static void scene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("pure_miner", "Pure Miner");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.9F);
        scene.idle(10);

        BlockPos machine = util.grid().at(5, 1, 5);
        BlockPos shaftA = util.grid().at(6, 1, 5);
        BlockPos shaftB = util.grid().at(7, 1, 5);
        BlockPos cogwheel = util.grid().at(8, 1, 5);
        Selection drive = util.select().fromTo(5, 1, 5, 8, 1, 5);

        // 1) 放置条件
        scene.world().showSection(util.select().position(machine), Direction.DOWN);
        scene.special().movePointOfInterest(machine);
        scene.idle(10);
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.MINER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.idle(105);

        // 2) 真空环境
        scene.overlay().showText(105)
                .sharedText(MachinePonderText.MINER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(machine));
        scene.overlay().showOutline(PonderPalette.GREEN, "vacuum", util.select().position(machine), 105);
        scene.idle(115);

        // 3) 转速 → 采掘间隔
        scene.world().showSection(util.select().position(shaftA)
                .add(util.select().position(shaftB))
                .add(util.select().position(cogwheel)), Direction.DOWN);
        scene.world().setKineticSpeed(drive, 64);
        scene.effects().rotationSpeedIndicator(machine);
        scene.effects().rotationDirectionIndicator(machine);
        scene.overlay().showText(105)
                .sharedText(MachinePonderText.MINER_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(shaftA));
        scene.idle(115);

        // 4) 钻头档位
        scene.special().movePointOfInterest(machine);
        scene.overlay().showText(105)
                .sharedText(MachinePonderText.MINER_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(machine));
        scene.idle(115);

        // 5) 维度矿池
        scene.overlay().showText(105)
                .sharedText(MachinePonderText.MINER_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.idle(115);

        // 6) 3 格缓存
        scene.overlay().showText(100)
                .sharedText(MachinePonderText.MINER_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.overlay().showOutline(PonderPalette.OUTPUT, "cache", util.select().position(machine), 100);
        scene.idle(110);

        // 7) 界面
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.MINER_7)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(machine));
        scene.overlay().showControls(util.vector().centerOf(machine).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.PURE_MINER.get()));
        scene.idle(100);

        scene.markAsFinished();
    }

    private PureMinerPonderScene() {
    }
}
