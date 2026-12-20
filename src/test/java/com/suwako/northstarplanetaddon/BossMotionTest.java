package com.suwako.northstarplanetaddon;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.suwako.northstarplanetaddon.moon.entity.MoonDeerEntity;
import com.suwako.northstarplanetaddon.moon.entity.NMACombatAnimation;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BossMotionTest {
    private JsonObject read(String path) throws IOException {
        var stream = getClass().getResourceAsStream("/assets/northstar_planet_addon/" + path);
        assertNotNull(stream, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void moonDeerRigAndSkillClocks() throws IOException {
        var model = KeyFramesAdapter.GEO_GSON.fromJson(read("geo/entity/moon_deer.geo.json"), Model.class);
        var rig = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(model));
        for (String anchor : List.of("head", "neck", "crown", "rune", "antler_tip_l", "antler_tip_r",
                "silk_l_7", "silk_r_7", "train_l_8", "train_r_8", "fore_l_hoof", "hind_r_hoof")) {
            assertTrue(rig.getBone(anchor).isPresent(), anchor);
        }
        var clips = read("animations/entity/moon_deer.animation.json").getAsJsonObject("animations");
        for (var action : NMACombatAnimation.values()) {
            String key = action.name().toLowerCase(java.util.Locale.ROOT);
            assertTrue(clips.has(key), key);
            int ticks = switch (action) {
                case IDLE -> 0;
                case ENTRANCE -> MoonDeerEntity.RUN_TICKS + MoonDeerEntity.LAND_TICKS;
                case DASH -> MoonDeerEntity.DASH_TOTAL_TICKS;
                case BARRAGE -> MoonDeerEntity.BARRAGE_TOTAL_TICKS;
                case RING -> MoonDeerEntity.RING_TOTAL_TICKS;
                case BEAM -> MoonDeerEntity.BEAM_TOTAL_TICKS;
                case MOON_RAIN -> MoonDeerEntity.MOON_RAIN_TOTAL_TICKS;
                case SHADOW -> MoonDeerEntity.SHADOW_TOTAL_TICKS;
                case MOON_DUST -> MoonDeerEntity.MOON_DUST_TOTAL_TICKS;
                case METEOR -> MoonDeerEntity.METEOR_TOTAL_TICKS;
            };
            if (ticks > 0) {
                assertEquals(ticks, clips.getAsJsonObject(key).get("animation_length").getAsDouble() * 20, 0.001, key);
            }
        }
        for (String key : List.of("walk", "gallop", "antler_cut", "stagger", "weakened", "phase", "death")) {
            assertTrue(clips.has(key), key);
        }
    }

    @Test
    void clipsBakeAndFitTheRig() throws IOException {
        for (String name : List.of("ares", "mercurius", "janus", "hephaestus", "nephele", "aphrodite", "moon_deer")) {
            Set<String> rig = new HashSet<>();
            var models = name.equals("aphrodite") ? List.of(name, name + "_p2", name + "_p3") : List.of(name);
            for (String model : models) {
                var geo = read("geo/entity/" + model + ".geo.json").getAsJsonArray("minecraft:geometry");
                geo.get(0).getAsJsonObject().getAsJsonArray("bones")
                        .forEach(b -> rig.add(b.getAsJsonObject().get("name").getAsString()));
            }
            var clips = read("animations/entity/" + name + ".animation.json").getAsJsonObject("animations");
            var baked = KeyFramesAdapter.GEO_GSON.fromJson(clips, BakedAnimations.class);
            assertEquals(clips.keySet(), baked.animations().keySet(), name);
            assertTrue(clips.getAsJsonObject("idle").get("loop").getAsBoolean());
            assertFalse(clips.getAsJsonObject("death").get("loop").getAsBoolean());
            for (String key : clips.keySet()) {
                var clip = clips.getAsJsonObject(key);
                var bones = clip.getAsJsonObject("bones");
                double duration = clip.get("animation_length").getAsDouble();
                for (String bone : bones.keySet()) {
                    String label = name + "/" + key + "/" + bone;
                    assertTrue(rig.contains(bone), label);
                    var tracks = bones.getAsJsonObject(bone);
                    for (String channel : tracks.keySet()) {
                        double last = -1;
                        var frames = tracks.getAsJsonObject(channel);
                        for (String time : frames.keySet()) {
                            double t = Double.parseDouble(time);
                            assertTrue(t > last && t >= 0 && t <= duration + 1e-5, label);
                            last = t;
                            var vector = frames.getAsJsonObject(time).getAsJsonArray("vector");
                            assertEquals(3, vector.size(), label);
                            vector.forEach(v -> assertTrue(Double.isFinite(v.getAsDouble()), label));
                        }
                    }
                }
            }
        }
    }
}
