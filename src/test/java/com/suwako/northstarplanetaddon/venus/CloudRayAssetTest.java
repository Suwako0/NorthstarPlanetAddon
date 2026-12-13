package com.suwako.northstarplanetaddon.venus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 云帆鳐美术资产的静态验收：几何、动画、贴图三者必须互相对得上。
 *
 * <p>模型/贴图/动画都是 Blockbench 导出的，最容易在“改了模型忘了重导动画”或
 * “动画骨骼名和 geo 对不上”这类地方静默坏掉；这里把它们都读回来做一次硬校验，
 * 比等进游戏看到一只不动的模型再查日志便宜得多。</p>
 */
class CloudRayAssetTest {

    private static final String GEO = "assets/northstar_planet_addon/geo/entity/cloud_ray.geo.json";
    private static final String ANIMATION = "assets/northstar_planet_addon/animations/entity/cloud_ray.animation.json";
    private static final String TEXTURE = "assets/northstar_planet_addon/textures/entity/cloud_ray.png";
    private static final String GLOWMASK = "assets/northstar_planet_addon/textures/entity/cloud_ray_glowmask.png";

    private static InputStream open(String resource) {
        InputStream stream = CloudRayAssetTest.class.getClassLoader().getResourceAsStream(resource);
        assertNotNull(stream, "missing resource: " + resource);
        return stream;
    }

    private static JsonObject readJson(String resource) throws Exception {
        try (Reader reader = new InputStreamReader(open(resource), java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void geometryHasTheExpectedRigAndCubes() throws Exception {
        JsonObject geo = readJson(GEO);
        assertEquals("1.12.0", geo.get("format_version").getAsString());

        JsonObject geometry = geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject description = geometry.getAsJsonObject("description");
        assertEquals("geometry.cloud_ray", description.get("identifier").getAsString());
        assertEquals(256, description.get("texture_width").getAsInt());
        assertEquals(512, description.get("texture_height").getAsInt());

        JsonArray bones = geometry.getAsJsonArray("bones");
        Set<String> names = new HashSet<>();
        for (JsonElement element : bones) {
            names.add(element.getAsJsonObject().get("name").getAsString());
        }
        assertEquals(Set.of("root", "body", "cockpit", "tail_1", "tail_2", "tail_3", "tail_needle",
                "wing_right_root", "wing_right_mid", "wing_right_tip",
                "wing_left_root", "wing_left_mid", "wing_left_tip"), names);

        int cubes = 0;
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            assertTrue(bone.has("pivot"), "bone without pivot: " + bone.get("name"));
            if (bone.has("parent")) {
                assertTrue(names.contains(bone.get("parent").getAsString()),
                        "unknown parent: " + bone.get("parent"));
            }
            JsonElement cubeArray = bone.get("cubes");
            if (cubeArray == null) {
                continue;
            }
            for (JsonElement cubeElement : cubeArray.getAsJsonArray()) {
                cubes++;
                JsonObject cube = cubeElement.getAsJsonObject();
                JsonArray size = cube.getAsJsonArray("size");
                assertEquals(3, size.size());
                for (JsonElement axis : size) {
                    assertTrue(axis.getAsFloat() > 0.0F, "non-positive cube size in " + bone.get("name"));
                }
                JsonObject uv = cube.getAsJsonObject("uv");
                for (String face : new String[]{"north", "east", "south", "west", "up", "down"}) {
                    JsonObject faceUv = uv.getAsJsonObject(face);
                    assertNotNull(faceUv, "missing " + face + " uv in " + bone.get("name"));
                    assertTrue(faceUv.getAsJsonArray("uv_size").get(0).getAsInt() >= 0);
                    assertTrue(faceUv.getAsJsonArray("uv_size").get(1).getAsInt() >= 0);
                }
            }
        }
        assertEquals(174, cubes, "cube count changed: re-check the Blockbench project and docs");
    }

    @Test
    void animationsMatchTheBonesAndController() throws Exception {
        JsonObject root = readJson(ANIMATION);
        assertEquals("1.8.0", root.get("format_version").getAsString());
        JsonObject animations = root.getAsJsonObject("animations");
        assertEquals(Set.of("idle", "glide", "startle", "hurt", "death"), animations.keySet());

        JsonObject idle = animations.getAsJsonObject("idle");
        JsonObject glide = animations.getAsJsonObject("glide");
        assertTrue(idle.get("loop").getAsBoolean(), "idle must loop");
        assertTrue(glide.get("loop").getAsBoolean(), "glide must loop");
        assertEquals(4.0F, idle.get("animation_length").getAsFloat(), 0.001F);
        assertEquals(2.0F, glide.get("animation_length").getAsFloat(), 0.001F);
        assertEquals(0.8F, animations.getAsJsonObject("startle").get("animation_length").getAsFloat(), 0.001F);
        assertEquals(1.4F, animations.getAsJsonObject("death").get("animation_length").getAsFloat(), 0.001F);

        // 动画里出现的骨骼必须是 geo 里存在的骨骼（否则 GeckoLib 会静默丢掉这条曲线）
        JsonObject geo = readJson(GEO);
        Set<String> bones = new HashSet<>();
        for (JsonElement element : geo.getAsJsonArray("minecraft:geometry").get(0)
                .getAsJsonObject().getAsJsonArray("bones")) {
            bones.add(element.getAsJsonObject().get("name").getAsString());
        }
        for (String animationName : animations.keySet()) {
            JsonObject bonesObject = animations.getAsJsonObject(animationName).getAsJsonObject("bones");
            for (String bone : bonesObject.keySet()) {
                assertTrue(bones.contains(bone), animationName + " animates unknown bone " + bone);
                JsonObject channels = bonesObject.getAsJsonObject(bone);
                for (String channel : channels.keySet()) {
                    JsonObject frames = channels.getAsJsonObject(channel);
                    assertFalse(frames.isEmpty(), channel + " has no keyframes on " + bone);
                    for (String time : frames.keySet()) {
                        JsonArray vector = frames.getAsJsonObject(time)
                                .getAsJsonObject("post").getAsJsonArray("vector");
                        assertEquals(3, vector.size(), "bad vector on " + bone + " @" + time);
                    }
                }
            }
        }
    }

    @Test
    void texturesAndGlowMaskAreTheSameSize() throws Exception {
        BufferedImage texture;
        BufferedImage glow;
        try (InputStream in = open(TEXTURE)) {
            texture = ImageIO.read(in);
        }
        try (InputStream in = open(GLOWMASK)) {
            glow = ImageIO.read(in);
        }
        assertNotNull(texture);
        assertNotNull(glow);
        assertEquals(256, texture.getWidth());
        assertEquals(512, texture.getHeight());
        assertEquals(texture.getWidth(), glow.getWidth());
        assertEquals(texture.getHeight(), glow.getHeight());

        int lit = 0;
        for (int y = 0; y < glow.getHeight(); y++) {
            for (int x = 0; x < glow.getWidth(); x++) {
                if ((glow.getRGB(x, y) >>> 24) != 0) {
                    lit++;
                }
            }
        }
        assertTrue(lit > 0, "glow mask is empty");
        // 只该有舷窗、驾驶舱信标和两翼尖航行灯发光；大面积发光说明遮罩被贴图噪声污染了
        assertTrue(lit < texture.getWidth() * texture.getHeight() / 20, "glow mask covers too much of the texture");
    }
}
