package com.suwako.northstarplanetaddon.moon.client.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MoonDeerModelTest {
    private JsonObject read(String path) throws IOException {
        var stream = getClass().getResourceAsStream("/assets/northstar_planet_addon/" + path);
        assertNotNull(stream);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void bothBakedGaitsMoveEveryLegWithoutOverwritingTheCut() throws IOException {
        var gson = KeyFramesAdapter.GEO_GSON;
        var geo = gson.fromJson(read("geo/entity/moon_deer.geo.json"), Model.class);
        var rig = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(geo));
        var model = new MoonDeerModel();
        model.getAnimationProcessor().setActiveModel(rig);
        var clips = read("animations/entity/moon_deer.animation.json").getAsJsonObject("animations");
        var baked = gson.fromJson(clips, BakedAnimations.class);
        var chest = rig.getBone("chest").orElseThrow();
        chest.setRotY(0.2F);
        for (String gait : List.of("walk", "gallop")) {
            for (String leg : List.of("fore_l", "fore_r", "hind_l", "hind_r")) {
                var bone = rig.getBone(leg).orElseThrow();
                float min = 10, max = -10;
                for (int i = 0; i < 48; i++) {
                    model.blendStride(baked.getAnimation(gait), i / 48F, 1, true);
                    assertEquals(0.2F, chest.getRotY());
                    min = Math.min(min, bone.getRotX());
                    max = Math.max(max, bone.getRotX());
                }
                assertTrue(max - min > 0.6F && max - min < 2.5F, gait + "/" + leg);
            }
        }
    }

    @Test
    void attacksLimitCombinedHeadRotationAndEngageShouldersAndHips() throws IOException {
        var clips = read("animations/entity/moon_deer.animation.json").getAsJsonObject("animations");
        for (String name : List.of("antler_cut", "barrage", "ring", "moon_rain", "moon_dust",
                "beam", "shadow", "meteor", "dash", "phase")) {
            var bones = clips.getAsJsonObject(name).getAsJsonObject("bones");
            for (String bone : List.of("chest", "rump", "fore_l_shin", "hind_r_shin")) {
                var keys = bones.getAsJsonObject(bone).getAsJsonObject("rotation");
                assertTrue(keys.entrySet().stream().anyMatch(e ->
                        Math.abs(e.getValue().getAsJsonObject().getAsJsonArray("vector").get(0).getAsFloat()) > 1),
                        name + "/" + bone);
            }
            for (int axis = 0; axis < 3; axis++) {
                double last = 0, time = 0;
                for (var t : bones.getAsJsonObject("head").getAsJsonObject("rotation").keySet()) {
                    double angle = 0;
                    for (String bone : List.of("body", "chest", "neck", "throat", "head")) {
                        angle += bones.getAsJsonObject(bone).getAsJsonObject("rotation")
                                .getAsJsonObject(t).getAsJsonArray("vector").get(axis).getAsDouble();
                    }
                    double tick = Double.parseDouble(t) * 20;
                    assertTrue(Math.abs(angle) <= 25 && Math.abs(angle - last) <= 7 * (tick - time) + 0.05,
                            name + " at " + t + " axis " + axis);
                    last = angle;
                    time = tick;
                }
            }
        }
    }
}
