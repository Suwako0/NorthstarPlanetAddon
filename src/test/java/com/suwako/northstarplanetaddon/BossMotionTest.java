package com.suwako.northstarplanetaddon;

import com.google.gson.JsonObject;
import com.suwako.northstarplanetaddon.venus.entity.boss.AphroditeEclipse;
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
    void aphroditeAllPhasesSupportTheFullChoreography() throws IOException {
        var gson = KeyFramesAdapter.GEO_GSON;
        var clips = read("animations/entity/aphrodite.animation.json").getAsJsonObject("animations");
        var baked = gson.fromJson(clips, BakedAnimations.class);
        for (String name : List.of("aphrodite", "aphrodite_p2", "aphrodite_p3")) {
            var model = gson.fromJson(read("geo/entity/" + name + ".geo.json"), Model.class);
            var rig = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(model));
            assertEquals(name.endsWith("_p3"), rig.getBone("vesper_rapier").isPresent());
            for (String clip : clips.keySet()) {
                for (String bone : clips.getAsJsonObject(clip).getAsJsonObject("bones").keySet()) {
                    assertTrue(rig.getBone(bone).isPresent(), name + "/" + clip + "/" + bone);
                }
                assertTrue(baked.getAnimation(clip).boneAnimations().length >= 35, clip);
            }
        }
        var lengths = java.util.Map.of("awakening", 56, "ascension", 48, "phase_transition", 40,
                "eclipse", AphroditeEclipse.DURATION, "vesper_mirage", 62, "acid_needle", 40, "vesper_double", 30,
                "acid_pool", 30, "stagger", 20, "death", 18);
        lengths.forEach((key, ticks) -> assertEquals(ticks.doubleValue(), baked.getAnimation(key).length(), 0.001, key));
        var impacts = java.util.Map.of("acid_needle", List.of(10, 20, 30), "vesper_double", List.of(10, 21),
                "triple_vent", List.of(18, 42),
                "vesper_plumes", List.of(26, 38, 52), "vesper_mirage", List.of(16, 28, 40, 51),
                "eclipse", List.of(AphroditeEclipse.OUTER_TICK, AphroditeEclipse.INNER_TICK));
        impacts.forEach((key, ticks) -> {
            var keys = clips.getAsJsonObject(key).getAsJsonObject("bones").getAsJsonObject("chest")
                    .getAsJsonObject("rotation");
            ticks.forEach(t -> assertTrue(keys.keySet().stream()
                    .anyMatch(time -> Math.abs(20 * Double.parseDouble(time) - t) < 0.001), key + "/" + t));
        });
    }

    @Test
    void doubleEclipseHasOneStrikePerPointAndNoDamageBeyondTheField() {
        double edge = AphroditeEclipse.RADIUS;
        double split = AphroditeEclipse.SPLIT;
        assertTrue(AphroditeEclipse.hits(false, 0, 0, 0));
        assertTrue(AphroditeEclipse.hits(true, -split, 0, 0));
        assertTrue(AphroditeEclipse.hits(true, 0, 0, edge));
        for (double r = 0; r <= edge; r += 0.125) {
            assertNotEquals(AphroditeEclipse.hits(true, 0, 0, r), AphroditeEclipse.hits(false, 0, 0, r));
        }
        for (boolean outer : List.of(true, false)) {
            assertFalse(AphroditeEclipse.hits(outer, edge, 0, 1));
            assertFalse(AphroditeEclipse.hits(outer, 0, AphroditeEclipse.HEIGHT + 1, 0));
        }
    }

    @Test
    void janusAndNepheleBakedRigAndActionClocks() throws IOException {
        for (String name : List.of("janus", "nephele")) {
            var gson = KeyFramesAdapter.GEO_GSON;
            var model = gson.fromJson(read("geo/entity/" + name + ".geo.json"), Model.class);
            var rig = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(model));
            boolean janus = name.equals("janus");
            var anchors = janus
                    ? List.of("sun", "shield", "spear_tip", "head", "halo", "base_ring", "pauldron_left",
                            "pauldron_right", "foot_left", "foot_right", "waist", "chest")
                    : List.of("jaw", "halo", "halo_a", "halo_b", "halo_c", "fin_left_tip", "fin_right_tip",
                            "vent", "fan", "sac_left", "sac_right", "streamer_left", "streamer_right",
                            "plate_1", "plate_2", "plate_3", "plate_4", "spine_5");
            for (var anchor : anchors) assertTrue(rig.getBone(anchor).isPresent(), name + "/" + anchor);
            var clips = read("animations/entity/" + name + ".animation.json").getAsJsonObject("animations");
            var baked = gson.fromJson(clips, BakedAnimations.class);
            var lengths = janus
                    ? java.util.Map.of("awaken", 42, "corona", 32, "freeze_field", 32, "solar_storm", 52,
                            "ice_spike", 28, "meteor", 42, "blink", 10, "shadow_call", 28, "form_switch", 30)
                    : java.util.Map.of("awaken", 46, "dive", 44, "tail_sweep", 18, "cloud_burst", 26,
                            "plate_break", 12, "summon", 22, "phase_transition", 30, "nova", 60);
            lengths.forEach((key, ticks) -> {
                var animation = baked.getAnimation(key);
                assertNotNull(animation, key);
                assertEquals(ticks.doubleValue(), animation.length(), 0.001, key);
                assertFalse(clips.getAsJsonObject(key).get("loop").getAsBoolean());
                assertTrue(animation.boneAnimations().length >= 20, key);
            });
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
