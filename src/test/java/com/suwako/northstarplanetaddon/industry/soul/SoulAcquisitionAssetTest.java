package com.suwako.northstarplanetaddon.industry.soul;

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
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 校验全部 7 种「黯淡的魂灵 → 注液器注入月华萃取液 → 觉醒魂灵」的资产、配方、战利品表与语言键一致性。
 */
class SoulAcquisitionAssetTest {

    private static final List<String> SOULS = List.of(
            "sleeping_moon_soul",
            "messenger_soul",
            "duality_soul",
            "molten_core_soul",
            "cloud_whale_soul",
            "forge_heart_soul",
            "sulfur_flame_soul"
    );

    private static final Map<String, String> LOOT_TABLE_BOSSES = Map.of(
            "lunar_deer", "dim_sleeping_moon_soul",
            "mercurius", "dim_messenger_soul",
            "janus", "dim_duality_soul"
    );

    private static InputStream open(String resource) {
        InputStream stream = SoulAcquisitionAssetTest.class.getClassLoader().getResourceAsStream(resource);
        assertNotNull(stream, "missing resource: " + resource);
        return stream;
    }

    private static JsonObject readJson(String resource) throws Exception {
        try (Reader reader = new InputStreamReader(open(resource), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void allSevenDimSoulsHaveValidFillingRecipesWithLunarExtract() throws Exception {
        for (String soul : SOULS) {
            JsonObject recipe = readJson("data/northstar_planet_addon/recipe/filling/" + soul + ".json");
            assertEquals("create:filling", recipe.get("type").getAsString(), soul);

            JsonArray ingredients = recipe.getAsJsonArray("ingredients");
            assertEquals(2, ingredients.size(), soul);
            assertEquals("northstar_planet_addon:dim_" + soul,
                    ingredients.get(0).getAsJsonObject().get("item").getAsString(), soul);

            JsonObject fluidIng = ingredients.get(1).getAsJsonObject();
            assertEquals("neoforge:single", fluidIng.get("type").getAsString(), soul);
            assertEquals("northstar_planet_addon:lunar_extract", fluidIng.get("fluid").getAsString(), soul);
            int amount = fluidIng.get("amount").getAsInt();
            assertTrue(amount > 0 && amount <= 1000,
                    "Create spout tank holds 1000 mB, amount must be in (0, 1000]: " + soul);

            JsonArray results = recipe.getAsJsonArray("results");
            assertEquals(1, results.size(), soul);
            assertEquals("northstar_planet_addon:" + soul,
                    results.get(0).getAsJsonObject().get("id").getAsString(), soul);
        }
    }

    @Test
    void lootTableBossesDropTheirDimSoul() throws Exception {
        for (Map.Entry<String, String> entry : LOOT_TABLE_BOSSES.entrySet()) {
            JsonObject loot = readJson("data/northstar_planet_addon/loot_table/entities/" + entry.getKey() + ".json");
            Set<String> drops = new HashSet<>();
            for (JsonElement poolEl : loot.getAsJsonArray("pools")) {
                for (JsonElement itemEl : poolEl.getAsJsonObject().getAsJsonArray("entries")) {
                    JsonObject obj = itemEl.getAsJsonObject();
                    if ("minecraft:item".equals(obj.get("type").getAsString())) {
                        drops.add(obj.get("name").getAsString());
                    }
                }
            }
            assertTrue(drops.contains("northstar_planet_addon:" + entry.getValue()),
                    entry.getKey() + " loot table must drop " + entry.getValue());
        }
    }

    @Test
    void allSevenDimSoulsHaveModelsTexturesTagAndLang() throws Exception {
        JsonObject zh = readJson("assets/northstar_planet_addon/lang/zh_cn.json");
        JsonObject en = readJson("assets/northstar_planet_addon/lang/en_us.json");
        JsonObject bossDropsTag = readJson("data/northstar_planet_addon/tags/item/boss_drops.json");
        Set<String> tagValues = new HashSet<>();
        for (JsonElement el : bossDropsTag.getAsJsonArray("values")) {
            tagValues.add(el.getAsString());
        }

        assertTrue(zh.has("tooltip.northstar_planet_addon.dim_soul.dormant"));
        assertTrue(zh.has("tooltip.northstar_planet_addon.dim_soul.awaken"));
        assertTrue(en.has("tooltip.northstar_planet_addon.dim_soul.dormant"));
        assertTrue(en.has("tooltip.northstar_planet_addon.dim_soul.awaken"));

        for (String soul : SOULS) {
            String dim = "dim_" + soul;
            assertTrue(zh.has("item.northstar_planet_addon." + dim), "zh missing " + dim);
            assertTrue(en.has("item.northstar_planet_addon." + dim), "en missing " + dim);
            assertTrue(tagValues.contains("northstar_planet_addon:" + dim), "boss_drops missing " + dim);

            JsonObject model = readJson("assets/northstar_planet_addon/models/item/" + dim + ".json");
            assertEquals("northstar_planet_addon:item/" + dim,
                    model.getAsJsonObject("textures").get("layer0").getAsString());

            BufferedImage img;
            try (InputStream in = open("assets/northstar_planet_addon/textures/item/" + dim + ".png")) {
                img = ImageIO.read(in);
            }
            assertNotNull(img, dim);
            assertEquals(16, img.getWidth(), dim);
            assertEquals(16, img.getHeight(), dim);
            int opaque = 0;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = img.getRGB(x, y);
                    int a = (argb >>> 24) & 0xFF;
                    assertTrue(a == 0 || a == 255, "non-binary alpha in " + dim);
                    if (a == 255) {
                        opaque++;
                        assertTrue((argb & 0xFFFFFF) != 0, "pure black pixel in " + dim);
                    }
                }
            }
            assertEquals(134, opaque, "dim orb silhouette must match base orb in " + dim);
        }
    }
}
