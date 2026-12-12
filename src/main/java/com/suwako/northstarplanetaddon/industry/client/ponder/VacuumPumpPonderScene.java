package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.block.VacuumPumpBlock;
import com.suwako.northstarplanetaddon.industry.block.VacuumSensorBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 真空装置 / Vacuum Pump 的 Ponder 场景。
 *
 * <p>结构图 {@code vacuum_pump.nbt}：5×5×3 的密闭房间（内部 75 格空气），
 * 四面墙与屋顶全部是玻璃（四角钛柱），避免 Ponder 默认镜头从西北看时被实心墙挡住；
 * 吸气口在 (9,2,6)（朝西进房间），传感器在 (6,2,9)（朝南、探头朝房间），
 * 贴合面外侧红石灯 (6,2,10) 与墙内指示灯 (5,2,9)；动力从背面 (10,2,6) 的轴接入。</p>
 */
public final class VacuumPumpPonderScene {

    public static void register(net.createmod.ponder.api.registration.PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(IndustryModule.id("vacuum_pump"))
                .addStoryBoard("vacuum_pump", VacuumPumpPonderScene::scene, IndustryPonderTags.INDUSTRY_MACHINES);
        // 真空传感器没有自己的结构图：它就是这场 Ponder 里的第 5 步，所以直接复用同一份
        // storyboard 挂在传感器的物品上 —— 否则玩家拿着传感器在 Ponder 索引里找不到任何说明。
        helper.forComponents(IndustryModule.id("vacuum_sensor"))
                .addStoryBoard("vacuum_pump", VacuumPumpPonderScene::scene, IndustryPonderTags.INDUSTRY_MACHINES);
    }

    public static void scene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("vacuum_pump", "Vacuum Pump");
        scene.configureBasePlate(0, 0, 13);
        scene.showBasePlate();
        scene.scaleSceneView(0.85F);
        scene.idle(10);

        BlockPos pump = util.grid().at(9, 2, 6);
        BlockPos shaft = util.grid().at(10, 2, 6);
        BlockPos cogwheel = util.grid().at(11, 2, 6);
        BlockPos sensor = util.grid().at(6, 2, 9);
        BlockPos supportLamp = util.grid().at(6, 2, 10);
        BlockPos indicatorLamp = util.grid().at(5, 2, 9);
        BlockPos glass = util.grid().at(4, 2, 9);

        Selection room = util.select().fromTo(3, 1, 3, 9, 4, 9)
                .substract(util.select().fromTo(4, 1, 4, 8, 3, 8))
                .substract(util.select().position(pump))
                .substract(util.select().position(sensor))
                .substract(util.select().position(indicatorLamp));
        Selection drive = util.select().fromTo(9, 2, 6, 11, 2, 6);
        Selection sensorParts = util.select().position(sensor)
                .add(util.select().position(supportLamp))
                .add(util.select().position(indicatorLamp));

        // 1) 密闭房间
        scene.world().showSection(room, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 2.5, 6.5));
        scene.idle(20);
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.VAC_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(glass));
        scene.idle(105);

        // 2) 吸气口与背面动力
        scene.world().showSection(util.select().position(pump)
                .add(util.select().position(shaft))
                .add(util.select().position(cogwheel)), Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(9.5, 2.5, 6.5));
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.VAC_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(pump));
        scene.idle(105);

        // 3) 转速 → 容量
        scene.world().setKineticSpeed(drive, 256);
        scene.effects().rotationSpeedIndicator(pump);
        scene.effects().rotationDirectionIndicator(pump);
        scene.world().cycleBlockProperty(pump, VacuumPumpBlock.POWERED);
        scene.overlay().showText(100)
                .sharedText(MachinePonderText.VAC_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(pump));
        scene.idle(110);

        // 4) 开关不消耗应力
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.VAC_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(pump));
        scene.idle(25);
        scene.world().cycleBlockProperty(pump, VacuumPumpBlock.POWERED);
        scene.idle(60);
        scene.world().cycleBlockProperty(pump, VacuumPumpBlock.POWERED);
        scene.idle(30);

        // 5) 真空传感器（可选件）
        scene.world().showSection(sensorParts, Direction.DOWN);
        scene.special().movePointOfInterest(new Vec3(6.5, 2.5, 8.5));
        scene.overlay().showText(120)
                .sharedText(MachinePonderText.VAC_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(sensor));
        scene.idle(130);
        scene.world().cycleBlockProperty(sensor, VacuumSensorBlock.POWERED);
        scene.world().setBlock(supportLamp, litLamp(true), false);
        scene.world().setBlock(indicatorLamp, litLamp(true), false);
        scene.effects().indicateRedstone(sensor);
        scene.idle(40);

        // 6) 叠加容量
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.VAC_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(pump));
        scene.idle(100);

        // 7) 破一个口 → 未密封
        scene.world().setBlock(glass, Blocks.AIR.defaultBlockState(), false);
        scene.world().cycleBlockProperty(sensor, VacuumSensorBlock.POWERED);
        scene.world().setBlock(supportLamp, litLamp(false), false);
        scene.world().setBlock(indicatorLamp, litLamp(false), false);
        scene.overlay().showText(95)
                .sharedText(MachinePonderText.VAC_7)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(glass));
        scene.idle(105);
        scene.world().setBlock(glass, Blocks.GLASS.defaultBlockState(), false);
        scene.world().cycleBlockProperty(sensor, VacuumSensorBlock.POWERED);
        scene.world().setBlock(supportLamp, litLamp(true), false);
        scene.world().setBlock(indicatorLamp, litLamp(true), false);
        scene.idle(40);

        // 8) 界面
        scene.overlay().showText(90)
                .sharedText(MachinePonderText.VAC_8)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(pump));
        scene.overlay().showControls(util.vector().centerOf(pump).add(0.0, 0.4, 0.0), Pointing.RIGHT, 80)
                .rightClick();
        scene.idle(100);

        scene.markAsFinished();
    }

    private static net.minecraft.world.level.block.state.BlockState litLamp(boolean lit) {
        return Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, lit);
    }

    private VacuumPumpPonderScene() {
    }
}
