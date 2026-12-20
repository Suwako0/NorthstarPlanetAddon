package com.suwako.northstarplanetaddon.industry.client.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.suwako.northstarplanetaddon.industry.IndustryModule;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalFlareEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPayloadDropEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalPiercerEntity;
import com.suwako.northstarplanetaddon.industry.orbital.OrbitalSentryGunEntity;
import com.suwako.northstarplanetaddon.industry.registry.ModEntities;
import com.suwako.northstarplanetaddon.industry.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * 轨道发射井使用方式 + 全部 8 款轨道弹头效果 Ponder 思索场景。
 */
public final class OrbitalPonderScenes {

    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        // 发射井核心 / 井壁 / 定位信标：主场景为发射井使用与信标呼叫教程
        helper.forComponents(
                        IndustryModule.id("orbital_silo"),
                        IndustryModule.id("orbital_silo_wall"),
                        IndustryModule.id("orbital_designator"))
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        // 8 款弹头：先演自身效果，再附带发射井使用教程标签页
        helper.forComponents(IndustryModule.id("orbital_piercer_rod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::piercerScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_flare_pod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::flareScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_cluster_missile"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::clusterScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_shelter_pod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::shelterScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_supply_pod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::supplyScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_weather_rod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::weatherScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_scanner_pod"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::scannerScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);

        helper.forComponents(IndustryModule.id("orbital_sentry_gun"))
                .addStoryBoard("orbital_arena", OrbitalPonderScenes::sentryScene, IndustryPonderTags.ORBITAL_STRIKE)
                .addStoryBoard("orbital_silo", OrbitalPonderScenes::siloUsageScene, IndustryPonderTags.ORBITAL_STRIKE);
    }

    // ------------------------------------------------------------------ 1. 轨道发射井使用方式

    public static void siloUsageScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_silo", "Orbital Silo");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.82F);
        scene.idle(10);

        BlockPos corePos = util.grid().at(5, 2, 5);
        BlockPos shaftTop = util.grid().at(5, 4, 5);
        Selection drive = util.select().fromTo(5, 1, 5, 8, 1, 5);
        Selection coreOnly = util.select().position(corePos);
        Selection wallLayer1 = util.select().fromTo(4, 2, 4, 6, 2, 6).substract(coreOnly);
        Selection wallLayer2 = util.select().fromTo(4, 3, 4, 6, 3, 6).substract(util.select().position(5, 3, 5));
        Selection wallLayer3 = util.select().fromTo(4, 4, 4, 6, 4, 6).substract(util.select().position(5, 4, 5));
        Selection fullSilo = util.select().fromTo(4, 2, 4, 6, 4, 6);

        // 步骤 1：展示核心与 3×3×3 空心井壁搭建
        scene.world().showSection(coreOnly, Direction.DOWN);
        scene.idle(12);
        scene.world().showSection(wallLayer1, Direction.DOWN);
        scene.idle(8);
        scene.world().showSection(wallLayer2, Direction.DOWN);
        scene.idle(8);
        scene.world().showSection(wallLayer3, Direction.DOWN);
        scene.idle(12);

        scene.overlay().showOutline(PonderPalette.BLUE, "silo_walls", fullSilo, 90);
        scene.overlay().showText(95)
                .sharedText(OrbitalPonderText.SILO_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(corePos));
        scene.idle(105);

        // 步骤 2：中央井道与井口露天要求
        scene.overlay().showOutline(PonderPalette.GREEN, "sky_shaft",
                util.select().fromTo(5, 3, 5, 5, 5, 5), 95);
        scene.overlay().showText(95)
                .sharedText(OrbitalPonderText.SILO_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().topOf(shaftTop));
        scene.idle(105);

        // 步骤 3：从底部接入 ≥64 RPM 动力
        scene.world().showSection(drive, Direction.WEST);
        scene.world().setKineticSpeed(drive, 64);
        scene.world().setKineticSpeed(coreOnly, 64);
        scene.effects().rotationSpeedIndicator(corePos);
        scene.overlay().showText(95)
                .sharedText(OrbitalPonderText.SILO_3)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(util.grid().at(7, 1, 5)));
        scene.idle(105);

        // 步骤 4：装填弹头并点火升空入库
        scene.overlay().showControls(util.vector().topOf(shaftTop), Pointing.DOWN, 55)
                .rightClick()
                .withItem(new ItemStack(ModItems.ORBITAL_PIERCER_ROD.get()));
        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.SILO_4)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(corePos));
        scene.idle(35);
        // 模拟点火尾焰与升空粒子
        for (int i = 0; i < 6; i++) {
            scene.effects().emitParticles(new Vec3(5.5, 2.5 + i * 0.7, 5.5),
                    scene.effects().simpleParticleEmitter(ParticleTypes.FLAME, new Vec3(0, 0.25, 0)), 8, 1);
            scene.effects().emitParticles(new Vec3(5.5, 2.5 + i * 0.7, 5.5),
                    scene.effects().simpleParticleEmitter(ParticleTypes.CAMPFIRE_COSY_SMOKE, new Vec3(0, 0.15, 0)), 5, 1);
            scene.idle(5);
        }
        scene.idle(45);

        // 步骤 5：轨道定位信标潜行右键打开轮盘
        scene.overlay().showControls(new Vec3(5.5, 5.2, 5.5), Pointing.DOWN, 85)
                .rightClick()
                .whileSneaking()
                .withItem(new ItemStack(ModItems.ORBITAL_DESIGNATOR.get()));
        scene.overlay().showText(95)
                .sharedText(OrbitalPonderText.SILO_5)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 4.5, 5.5));
        scene.idle(105);

        // 步骤 6：普通右键锁定 32 格内落点呼叫空投
        scene.overlay().showControls(new Vec3(8.5, 1.5, 5.5), Pointing.DOWN, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.ORBITAL_DESIGNATOR.get()));
        scene.overlay().showText(90)
                .sharedText(OrbitalPonderText.SILO_6)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(8.5, 1.0, 5.5));
        scene.idle(100);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 2. 轨道穿甲弹头

    public static void piercerScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_piercer_rod", "Orbital Piercer Rod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.68F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPiercerEntity entity = new OrbitalPiercerEntity(ModEntities.ORBITAL_PIERCER.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder();
            return entity;
        });
        scene.effects().emitParticles(new Vec3(5.5, 1.5, 5.5),
                scene.effects().simpleParticleEmitter(ParticleTypes.END_ROD, new Vec3(0, 0.15, 0)), 18, 2);
        scene.idle(15);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.PIERCER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 4.5, 5.5));
        scene.idle(110);

        // 标示掩体阴影安全区
        scene.overlay().showOutline(PonderPalette.BLUE, "shadow_zone",
                util.select().fromTo(4, 1, 7, 6, 3, 9), 100);
        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.PIERCER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.0, 8.0));
        scene.idle(115);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 3. 轨道照明弹

    public static void flareScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_flare_pod", "Orbital Flare Pod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.75F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalFlareEntity entity = new OrbitalFlareEntity(ModEntities.ORBITAL_FLARE.get(), level);
            entity.setPos(5.5, 3.0, 5.5);
            entity.configureForPonder();
            return entity;
        });
        scene.effects().emitParticles(new Vec3(5.5, 4.2, 5.5),
                scene.effects().simpleParticleEmitter(ParticleTypes.END_ROD, new Vec3(0, -0.06, 0)), 16, 3);
        scene.idle(15);

        scene.overlay().showOutline(PonderPalette.MEDIUM, "light_area",
                util.select().fromTo(2, 1, 2, 8, 1, 8), 100);
        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.FLARE_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 5.0, 5.5));
        scene.idle(110);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.FLARE_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 3.2, 5.5));
        scene.idle(110);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 4. 轨道集束温压弹

    public static void clusterScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_cluster_missile", "Orbital Cluster Missile");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.78F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(ModEntities.ORBITAL_CLUSTER_MISSILE.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder(0.0F);
            return entity;
        });
        scene.idle(15);

        scene.overlay().showOutline(PonderPalette.RED, "blast_zone",
                util.select().fromTo(2, 1, 2, 8, 2, 8), 105);
        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.CLUSTER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 3.0, 5.5));
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3.0;
            Vec3 burstPos = new Vec3(5.5 + Math.cos(ang) * 2.8, 1.4, 5.5 + Math.sin(ang) * 2.8);
            scene.effects().emitParticles(burstPos,
                    scene.effects().simpleParticleEmitter(ParticleTypes.EXPLOSION, Vec3.ZERO), 1, 1);
            scene.effects().emitParticles(burstPos,
                    scene.effects().simpleParticleEmitter(ParticleTypes.FLAME, new Vec3(0, 0.14, 0)), 10, 1);
            scene.idle(14);
        }
        scene.idle(25);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.CLUSTER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.0, 5.5));
        scene.idle(110);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 5. 轨道应急庇护舱

    public static void shelterScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_shelter_pod", "Orbital Shelter Pod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.76F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(ModEntities.ORBITAL_SHELTER_POD.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder(4.2F);
            return entity;
        });
        scene.idle(15);

        scene.overlay().showOutline(PonderPalette.BLUE, "shelter_dome",
                util.select().fromTo(2, 1, 2, 8, 4, 8), 100);
        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.SHELTER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 3.6, 5.5));
        scene.idle(110);

        scene.effects().emitParticles(new Vec3(5.5, 2.5, 5.5),
                scene.effects().simpleParticleEmitter(ParticleTypes.HEART, new Vec3(0, 0.08, 0)), 6, 5);
        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.SHELTER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.5, 5.5));
        scene.idle(115);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 6. 轨道补给空投舱

    public static void supplyScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_supply_pod", "Orbital Supply Pod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.80F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(ModEntities.ORBITAL_SUPPLY_POD.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder(0.0F);
            return entity;
        });
        scene.idle(15);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.SUPPLY_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.8, 5.5));
        scene.idle(110);

        // 抛出示例补给物品
        scene.world().createItemEntity(new Vec3(3.2, 2.0, 5.5), new Vec3(-0.04, 0.16, 0), new ItemStack(Items.IRON_INGOT, 4));
        scene.world().createItemEntity(new Vec3(7.8, 2.0, 5.5), new Vec3(0.04, 0.16, 0), new ItemStack(Items.BREAD, 4));
        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.SUPPLY_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.0, 5.5));
        scene.idle(110);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 7. 轨道气象干预弹

    public static void weatherScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_weather_rod", "Orbital Weather Rod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.72F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(ModEntities.ORBITAL_WEATHER_ROD.get(), level);
            entity.setPos(5.5, 1.8, 5.5);
            entity.configureForPonder(0.0F);
            return entity;
        });
        scene.effects().emitParticles(new Vec3(5.5, 4.5, 5.5),
                scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0.12, 0.04, 0.12)), 16, 4);
        scene.idle(15);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.WEATHER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 4.8, 5.5));
        scene.idle(110);

        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.WEATHER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 3.6, 5.5));
        scene.idle(115);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 8. 轨道声呐勘探柱

    public static void scannerScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_scanner_pod", "Orbital Scanner Pod");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.78F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalPayloadDropEntity entity = new OrbitalPayloadDropEntity(ModEntities.ORBITAL_SCANNER_POD.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder(0.0F);
            return entity;
        });
        scene.idle(15);

        scene.overlay().showText(95)
                .sharedText(OrbitalPonderText.SCANNER_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 4.2, 5.5));
        scene.idle(105);

        // 直接高亮地底埋藏的钻石/黄金/铁/绿宝石矿脉方块！
        Selection diamondVein = util.select().position(2, 0, 3)
                .add(util.select().position(3, 0, 3))
                .add(util.select().position(2, 0, 4));
        Selection goldVein = util.select().position(8, 0, 2)
                .add(util.select().position(8, 0, 3))
                .add(util.select().position(7, 0, 3));
        Selection emeraldVein = util.select().position(8, 0, 8);
        scene.overlay().showOutline(PonderPalette.BLUE, "diamond_ores", diamondVein, 110);
        scene.overlay().showOutline(PonderPalette.MEDIUM, "gold_ores", goldVein, 110);
        scene.overlay().showOutline(PonderPalette.GREEN, "emerald_ores", emeraldVein, 110);
        scene.overlay().showText(105)
                .sharedText(OrbitalPonderText.SCANNER_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(2.5, 0.8, 3.5));
        scene.idle(115);

        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ 9. 轨道哨戒机枪

    public static void sentryScene(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("orbital_sentry_gun", "Orbital Sentry Gun");
        scene.configureBasePlate(0, 0, 11);
        scene.showBasePlate();
        scene.scaleSceneView(0.85F);
        scene.idle(12);

        scene.world().createEntity(level -> {
            OrbitalSentryGunEntity entity = new OrbitalSentryGunEntity(ModEntities.ORBITAL_SENTRY_GUN.get(), level);
            entity.setPos(5.5, 1.0, 5.5);
            entity.configureForPonder(35.0F);
            return entity;
        });
        scene.idle(15);

        scene.overlay().showOutline(PonderPalette.RED, "sentry_range",
                util.select().fromTo(2, 1, 2, 8, 2, 8), 100);
        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.SENTRY_1)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.2, 5.5));
        scene.idle(110);

        scene.overlay().showText(100)
                .sharedText(OrbitalPonderText.SENTRY_2)
                .placeNearTarget()
                .attachKeyFrame()
                .pointAt(new Vec3(5.5, 2.2, 5.5));
        scene.idle(110);

        scene.markAsFinished();
    }

    private OrbitalPonderScenes() {
    }
}
