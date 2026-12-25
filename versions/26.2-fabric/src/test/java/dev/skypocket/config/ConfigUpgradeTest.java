package dev.skypocket.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigUpgradeTest {
    private final Gson gson = new Gson();
    @TempDir Path dir;

    private Path file() {
        return dir.resolve("skypocket.json");
    }

    private ModConfig load(String json) throws IOException {
        Files.writeString(file(), json);
        return ConfigManager.load(file());
    }

    @Test
    void v14PreservesPreferencesBacksUpOnceAndReloads() throws IOException {
        String original = """
                {"configVersion":14,"language":"en_us","clickGuiTheme":"MyTheme","clickGuiBlur":false,
                 "clockBlock":{"clockEnabled":true,"clockX":231,"clockY":123,"clockScale":1.5},
                 "wolfSlayerHelperBlock":{"wolfHelperEnabled":true,"wolfHelperMarkerColor":-123456},
                 "toggleSprintBlock":{"autoSprintEnabled":true}}
                """;
        ModConfig c = load(original);
        assertEquals(25, c.configVersion);
        assertEquals("en_us", c.language);
        assertEquals("MyTheme", c.clickGuiTheme);
        assertFalse(c.clickGuiBlur);
        assertTrue(c.clockBlock.clockEnabled);
        assertEquals(231, c.clockBlock.clockX);
        assertEquals(123, c.clockBlock.clockY);
        assertEquals(1.5f, c.clockBlock.clockScale);
        assertTrue(c.wolfSlayerHelperBlock.wolfHelperEnabled);
        assertEquals(-123456, c.wolfSlayerHelperBlock.wolfHelperMarkerColor);
        assertTrue(c.toggleSprintBlock.toggleSprintEnabled);
        assertFalse(c.wolfSlayerHelperBlock.wolfHelperRadarEnabled);
        assertFalse(c.endermanSlayerHelperBlock.endermanHelperEnabled);
        assertFalse(c.blazeSlayerHelperBlock.enabled);
        assertFalse(c.clickGuiCompactCards);
        // Compare serialized numbers at the same precision (float fields vs. JSON decimals).
        assertEquals(gson.fromJson(gson.toJson(c), JsonObject.class),
                gson.fromJson(Files.readString(file()), JsonObject.class));
        assertEquals(gson.toJsonTree(c), gson.toJsonTree(ConfigManager.load(file())));
        assertEquals(original, Files.readString(dir.resolve("skypocket.json.bak")));
        assertFalse(Files.exists(dir.resolve("skypocket.json.tmp")));
    }

    @Test
    void v14RepairsNullSectionsBeforeMigrationSave() throws IOException {
        ModConfig c = load("""
                {"configVersion":14,"crosshairBlock":null,"clockBlock":null,"toggleSprintBlock":null,
                 "language":"zh_cn","wolfSlayerHelperBlock":{"wolfHelperEnabled":true}}
                """);
        assertEquals(25, c.configVersion);
        assertEquals("zh_cn", c.language);
        assertTrue(c.wolfSlayerHelperBlock.wolfHelperEnabled);
        assertArrayEquals(new ModConfig().crosshairBlock.crosshairGrid, c.crosshairBlock.crosshairGrid);
        assertEquals(new ModConfig().clockBlock.clockX, c.clockBlock.clockX);
        assertFalse(c.toggleSprintBlock.toggleSprintEnabled);
        assertEquals(gson.toJsonTree(c), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test
    void v25NullBlocksMatchMissingBlocksIncludingPlainModules() throws IOException {
        JsonObject input = new JsonObject();
        input.addProperty("configVersion", 25);
        input.addProperty("language", "zh_cn");
        ModConfig expected = load(input.toString());
        for (String key : gson.toJsonTree(expected).getAsJsonObject().keySet()) {
            if (key.endsWith("Block")) input.add(key, null);
        }
        ModConfig c = load(input.toString());
        assertEquals(gson.toJsonTree(expected), gson.toJsonTree(c));
        assertFalse(Files.exists(dir.resolve("skypocket.json.bak")));
        ConfigManager.save(file(), c);
        assertEquals(gson.toJsonTree(expected), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test
    void nullVersionRunsTheSameEarlyStepsAsMissingVersion() throws IOException {
        String missing = """
                {"language":"zh_cn","statsDisplayBlock":{"statsBarHeight":6},
                 "crosshairBlock":null,"miningAbilityReminderBlock":null}
                """;
        JsonObject input = gson.fromJson(missing, JsonObject.class);
        input.add("configVersion", null);
        ModConfig c = load(input.toString());
        assertEquals("zh_cn", c.language);
        assertEquals(20, c.statsDisplayBlock.statsBarHeight);
        assertEquals(gson.toJsonTree(c), gson.toJsonTree(load(missing)));
        assertFalse(Files.exists(dir.resolve("skypocket.json.unreadable")));
    }

    @Test
    void nullHelperPreservesExplicitSharedRadar() throws IOException {
        ModConfig c = load("""
                {"configVersion":14,"language":"zh_cn","endermanSlayerHelperBlock":null,
                 "slayerRadarBlock":{"radius":75}}
                """);
        assertEquals("zh_cn", c.language);
        assertEquals(75, c.slayerRadarBlock.radius);
        assertFalse(c.endermanSlayerHelperBlock.endermanHelperEnabled);
        assertFalse(Files.exists(dir.resolve("skypocket.json.unreadable")));
    }

    @Test
    void nullSharedRadarStillReceivesOldFields() throws IOException {
        ModConfig c = load("""
                {"configVersion":19,"slayerRadarBlock":null,"endermanSlayerHelperBlock":{
                 "endermanHelperRadarEnabled":true,"endermanHelperRadarAutoCenter":false,
                 "endermanHelperRadarX":79,"endermanHelperRadarRadius":111}}
                """);
        assertTrue(c.endermanSlayerHelperBlock.endermanHelperRadarEnabled);
        assertFalse(c.slayerRadarBlock.autoCenter);
        assertEquals(79, c.slayerRadarBlock.x);
        assertEquals(111, c.slayerRadarBlock.radius);
        assertEquals(gson.toJsonTree(c), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test
    void onlyMissingOrNullSharedValuesTakeLegacyRadarValues() throws IOException {
        ModConfig c = load("""
                {"configVersion":19,"slayerRadarBlock":{"x":null,"radius":65},
                 "endermanSlayerHelperBlock":{"endermanHelperRadarX":95,"endermanHelperRadarRadius":111}}
                """);
        assertEquals(95, c.slayerRadarBlock.x);
        assertEquals(65, c.slayerRadarBlock.radius);
    }

    @Test
    void unreadableInputIsPreservedWithoutWritingDefaults() throws IOException {
        for (String broken : new String[]{"{\"configVersion\":14,", "null", "",
                "{\"configVersion\":19,\"endermanSlayerHelperBlock\":[]}"}) {
            assertEquals(ConfigManager.CURRENT_VERSION, load(broken).configVersion);
            assertEquals(broken, Files.readString(file()));
            assertEquals(broken, Files.readString(dir.resolve("skypocket.json.unreadable")));
            assertFalse(Files.exists(dir.resolve("skypocket.json.bak")));
        }
    }
}
