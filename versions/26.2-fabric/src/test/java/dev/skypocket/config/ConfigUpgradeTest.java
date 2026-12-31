package dev.skypocket.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

    @Test void v27KeepsCrosshairAppearanceAndGlobalTintsUntilLibraryOpens() throws IOException {
        var cfg = load("""
                {"configVersion":27,"crosshairBlock":{"crosshairScale":2.25,"crosshairRed":20,
                 "crosshairEntityColorEnabled":true,"crosshairHostileColor":1234}}
                """);
        assertEquals(28, cfg.configVersion);
        assertEquals("legacy", cfg.crosshairBlock.crosshairPresetKey);
        assertEquals(2.25, cfg.crosshairBlock.crosshairScale);
        assertEquals(20, cfg.crosshairBlock.crosshairRed);
        assertTrue(cfg.crosshairBlock.crosshairEntityColorEnabled);
        assertEquals(1234, cfg.crosshairBlock.crosshairHostileColor);
        cfg.crosshairBlock.crosshairPresetKey = "user:my design";
        ConfigManager.save(file(), cfg);
        assertEquals("user:my design", ConfigManager.load(file()).crosshairBlock.crosshairPresetKey);
    }

    @Test void v26OptsOutOfVisualOverridesAndV27PreservesBoth() throws IOException {
        var cfg = load("""
                {"configVersion":26,"clickGuiTheme":"Custom","timeChangerBlock":{"enabled":true},
                 "weatherChangerBlock":{"enabled":true},"clickGuiSounds":{"enabled":true}}
                """);
        assertEquals(ConfigManager.CURRENT_VERSION, cfg.configVersion);
        assertEquals("Custom", cfg.clickGuiTheme);
        assertTrue(cfg.clickGuiSounds.enabled);
        assertFalse(cfg.timeChangerBlock.enabled);
        assertFalse(cfg.weatherChangerBlock.enabled);
        cfg.timeChangerBlock.enabled = true;
        cfg.timeChangerBlock.preset = 6;
        cfg.timeChangerBlock.ticks = 23999;
        cfg.weatherChangerBlock.enabled = true;
        cfg.weatherChangerBlock.weather = 2;
        var saved = load(gson.toJson(cfg));
        assertTrue(saved.timeChangerBlock.enabled);
        assertEquals(23999, saved.timeChangerBlock.visualTicks());
        assertEquals(1f, saved.weatherChangerBlock.thunder(0f));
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
        assertEquals(ConfigManager.CURRENT_VERSION, c.configVersion);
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
        assertEquals(ConfigManager.CURRENT_VERSION, c.configVersion);
        assertEquals("zh_cn", c.language);
        assertTrue(c.wolfSlayerHelperBlock.wolfHelperEnabled);
        assertArrayEquals(new ModConfig().crosshairBlock.crosshairGrid, c.crosshairBlock.crosshairGrid);
        assertEquals(new ModConfig().clockBlock.clockX, c.clockBlock.clockX);
        assertFalse(c.toggleSprintBlock.toggleSprintEnabled);
        assertEquals(gson.toJsonTree(c), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test
    void currentNullBlocksMatchMissingBlocksIncludingPlainModules() throws IOException {
        JsonObject input = new JsonObject();
        input.addProperty("configVersion", ConfigManager.CURRENT_VERSION);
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

    private static List<String> soundIds(ModConfig cfg) {
        var ui = cfg.clickGuiSounds;
        var blaze = cfg.blazeSlayerHelperBlock;
        return List.of(ui.open.sound, ui.click.sound, ui.slider.sound,
                cfg.mentionAlertBlock.mentionAlertSound, cfg.miningAbilityReminderBlock.miningAbilityReminderSound,
                cfg.miningBreakPredictBlock.miningBreakSound, cfg.legendarySeaCreatureWarningBlock.warningAudio.sound,
                blaze.switchAudio.sound, blaze.pillarAudio.sound, blaze.pitAudio.sound);
    }

    @Test void freshAndPartialConfigsUseTheMatchingBuiltins() throws IOException {
        var expected = List.of("skypocket:builtin.menu_open", "skypocket:builtin.button_click",
                "skypocket:builtin.slider_tick", "skypocket:builtin.chat_mention", "skypocket:builtin.mining_ready",
                "skypocket:builtin.block_break", "skypocket:builtin.sea_creature", "skypocket:builtin.dagger_switch",
                "skypocket:builtin.pillar_alert", "skypocket:builtin.fire_pit");
        assertEquals(expected, soundIds(new ModConfig()));
        var partial = load("""
                {"configVersion":26, "clickGuiSounds":{"open":{},"click":null,"slider":{"sound":""}},
                 "mentionAlertBlock":{"mentionAlertSound":null},
                 "miningAbilityReminderBlock":{"miningAbilityReminderSound":""},
                 "miningBreakPredictBlock":{"miningBreakSound":"../bad.mp3"},
                 "legendarySeaCreatureWarningBlock":{"warningAudio":{"volume":0}},
                 "blazeSlayerHelperBlock":{"switchAudio":null,"pillarAudio":{"sound":"skypocket:custom_stream"},
                 "pitAudio":{"pitch":1.2}}}
                """);
        assertEquals(expected, soundIds(partial));
        assertTrue(partial.clickGuiSounds.enabled);
        assertEquals(.5f, partial.clickGuiSounds.volume);
        assertEquals(0f, partial.legendarySeaCreatureWarningBlock.warningAudio.volume);
        assertEquals(1.2f, partial.blazeSlayerHelperBlock.pitAudio.pitch);
        ConfigManager.save(file(), partial);
        assertEquals(expected, soundIds(ConfigManager.load(file())));
    }

    @Test void explicitFormerDefaultsAreStillValidSelections() throws IOException {
        var cfg = load("""
                {"configVersion":26,"clickGuiSounds":{"open":{"sound":"minecraft:block.amethyst_block.chime"},
                "click":{"sound":"minecraft:ui.button.click"},"slider":{"sound":"minecraft:block.note_block.hat"}},
                "mentionAlertBlock":{"mentionAlertSound":"minecraft:entity.experience_orb.pickup"},
                "legendarySeaCreatureWarningBlock":{"warningAudio":{"sound":"minecraft:entity.experience_orb.pickup"}},
                "blazeSlayerHelperBlock":{"pitAudio":{"sound":"minecraft:entity.experience_orb.pickup"}}}
                """);
        var ids = soundIds(cfg);
        assertEquals(List.of("minecraft:block.amethyst_block.chime", "minecraft:ui.button.click",
                "minecraft:block.note_block.hat", "minecraft:entity.experience_orb.pickup"), ids.subList(0, 4));
        assertEquals("minecraft:entity.experience_orb.pickup", cfg.legendarySeaCreatureWarningBlock.warningAudio.sound);
        assertEquals("minecraft:entity.experience_orb.pickup", cfg.blazeSlayerHelperBlock.pitAudio.sound);
        ConfigManager.save(file(), cfg);
        assertEquals(ids, soundIds(ConfigManager.load(file())));
    }

    @Test void bundledSelectionsRoundTripWithoutChangingOtherDefaults() throws IOException {
        var cfg = load("""
                {"configVersion":26,"clickGuiSounds":{"click":{"sound":"skypocket:builtin.button_click"}},
                 "mentionAlertBlock":{"mentionAlertSound":"skypocket:builtin.chat_mention"},
                 "blazeSlayerHelperBlock":{"pitAudio":{"sound":"skypocket:builtin.fire_pit"}}}
                """);
        assertEquals("skypocket:builtin.button_click", cfg.clickGuiSounds.click.sound);
        assertEquals("skypocket:builtin.chat_mention", cfg.mentionAlertBlock.mentionAlertSound);
        assertEquals("skypocket:builtin.fire_pit", cfg.blazeSlayerHelperBlock.pitAudio.sound);
        assertEquals(ClickGuiSoundConfig.OPEN, cfg.clickGuiSounds.open.sound);
        assertTrue(cfg.clickGuiSounds.enabled);
        ConfigManager.save(file(), cfg);
        assertEquals(gson.toJsonTree(cfg), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test void allTenAudioSelectionsAndIndependentGainsRoundTripTogether() throws IOException {
        var cfg = load("""
                {"configVersion":26,
                 "mentionAlertBlock":{"mentionAlertSound":"1.mp3","mentionAlertVolume":0.1},
                 "miningAbilityReminderBlock":{"miningAbilityReminderSound":"2.mp3","miningAbilityReminderVolume":0.2},
                 "miningBreakPredictBlock":{"miningBreakSound":"3.mp3","miningBreakSoundVolume":0.3},
                 "legendarySeaCreatureWarningBlock":{"warningAudio":{"sound":"4.mp3","volume":0.4}},
                 "blazeSlayerHelperBlock":{"switchAudio":{"sound":"5.mp3","volume":0.5},
                     "pillarAudio":{"sound":"6.mp3","volume":0.6},"pitAudio":{"sound":"7.mp3","volume":0.7}},
                 "clickGuiSounds":{"enabled":true,"volume":0.8,"open":{"sound":"8.mp3","pitch":0.9},
                     "click":{"sound":"9.mp3","pitch":1.1},"slider":{"sound":"10.mp3","pitch":1.2}}}
                """);
        var b = cfg.blazeSlayerHelperBlock;
        var sea = cfg.legendarySeaCreatureWarningBlock.warningAudio;
        var ui = cfg.clickGuiSounds;
        assertEquals(List.of("1.mp3", "2.mp3", "3.mp3", "4.mp3", "5.mp3", "6.mp3", "7.mp3", "8.mp3", "9.mp3", "10.mp3"),
                List.of(cfg.mentionAlertBlock.mentionAlertSound, cfg.miningAbilityReminderBlock.miningAbilityReminderSound,
                        cfg.miningBreakPredictBlock.miningBreakSound, sea.sound, b.switchAudio.sound, b.pillarAudio.sound,
                        b.pitAudio.sound, ui.open.sound, ui.click.sound, ui.slider.sound));
        assertEquals(List.of(.1f, .2f, .3f, .4f, .5f, .6f, .7f, .8f),
                List.of(cfg.mentionAlertBlock.mentionAlertVolume, cfg.miningAbilityReminderBlock.miningAbilityReminderVolume,
                        cfg.miningBreakPredictBlock.miningBreakSoundVolume, sea.volume, b.switchAudio.volume,
                        b.pillarAudio.volume, b.pitAudio.volume, ui.volume));
        assertEquals(List.of(.9f, 1.1f, 1.2f), List.of(ui.open.pitch, ui.click.pitch, ui.slider.pitch));
        var expected = gson.toJsonTree(cfg);
        ConfigManager.save(file(), cfg);
        assertEquals(expected, gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test void legacyBlazeSwitchesSurviveWithBundledCueDefaults() throws IOException {
        for (int version : List.of(25, 26)) {
            var cfg = load("""
                    {"configVersion":%d,"blazeSlayerHelperBlock":{"enabled":true,"switchSound":true,
                    "pillarSound":false,"pitSound":true,"underfoot":false,"x":312}}
                    """.formatted(version));
            var b = cfg.blazeSlayerHelperBlock;
            assertEquals(ConfigManager.CURRENT_VERSION, cfg.configVersion);
            assertTrue(b.enabled && b.switchSound && b.pitSound);
            assertFalse(b.pillarSound || b.underfoot);
            assertEquals(312, b.x);
            assertEquals("skypocket:builtin.dagger_switch", b.switchAudio.sound);
            assertEquals("skypocket:builtin.pillar_alert", b.pillarAudio.sound);
            assertEquals("skypocket:builtin.fire_pit", b.pitAudio.sound);
            assertEquals(.65f, b.switchAudio.volume);
            assertEquals(.9f, b.switchAudio.pitch);
            assertEquals(1f, b.pillarAudio.volume);
            assertEquals(1.8f, b.pillarAudio.pitch);
            assertEquals(.8f, b.pitAudio.volume);
            assertEquals(.7f, b.pitAudio.pitch);
        }
    }

    @Test void daggerPitchDefaultsToPointNineAndPreservesSavedPitch() throws IOException {
        assertEquals(.9f, new ModConfig().blazeSlayerHelperBlock.switchAudio.pitch);
        var partial = load("""
                {"configVersion":26,"blazeSlayerHelperBlock":{"switchAudio":{"sound":"skypocket:builtin.dagger_switch"}}}
                """);
        assertEquals(.9f, partial.blazeSlayerHelperBlock.switchAudio.pitch);
        for (float pitch : List.of(1.25f, 2f)) {
            partial.blazeSlayerHelperBlock.switchAudio.pitch = pitch;
            ConfigManager.save(file(), partial);
            var saved = ConfigManager.load(file()).blazeSlayerHelperBlock.switchAudio;
            assertEquals("skypocket:builtin.dagger_switch", saved.sound);
            assertEquals(pitch, saved.pitch);
        }
    }

    @Test void brokenBlazeCueCannotResetSiblingsOrOtherModules() throws IOException {
        var cfg = load("""
                {"configVersion":26,"clickGuiTheme":"Keep","blazeSlayerHelperBlock":{
                "switchAudio":[],"pillarAudio":{"sound":"未安装.mp3","volume":0,"pitch":{}},
                "pitAudio":{"sound":"other:missing","volume":5,"pitch":0.85},"pitSound":true},
                "legendarySeaCreatureWarningBlock":{"warningAudio":{"sound":"sea.mp3"}}}
                """);
        var b = cfg.blazeSlayerHelperBlock;
        assertEquals("Keep", cfg.clickGuiTheme);
        assertTrue(b.pitSound);
        assertEquals(.65f, b.switchAudio.volume);
        assertEquals(.9f, b.switchAudio.pitch);
        assertEquals("未安装.mp3", b.pillarAudio.sound);
        assertEquals(0f, b.pillarAudio.volume);
        assertEquals(1.8f, b.pillarAudio.pitch);
        assertEquals("other:missing", b.pitAudio.sound);
        assertEquals(2f, b.pitAudio.volume);
        assertEquals(.85f, b.pitAudio.pitch);
        assertEquals("sea.mp3", cfg.legendarySeaCreatureWarningBlock.warningAudio.sound);
        ConfigManager.save(file(), cfg);
        assertEquals(gson.toJsonTree(cfg), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test void seaWarningRetainsOldValuesAndDefaultSoundAcrossVersions() throws IOException {
        for (int version : List.of(25, 26)) {
            var cfg = load("""
                    {"configVersion":%d,"legendarySeaCreatureWarningBlock":{"legendarySeaCreatureWarning":true,
                    "legendaryWarningDurationMs":6500,"legendaryWarningColor":-9}}
                    """.formatted(version));
            var warning = cfg.legendarySeaCreatureWarningBlock;
            assertEquals(ConfigManager.CURRENT_VERSION, cfg.configVersion);
            assertTrue(warning.legendarySeaCreatureWarning);
            assertEquals(6500, warning.legendaryWarningDurationMs);
            assertEquals(-9, warning.legendaryWarningColor);
            assertTrue(warning.warningSoundEnabled);
            assertEquals("skypocket:builtin.sea_creature", warning.warningAudio.sound);
            assertEquals(.5f, warning.warningAudio.volume);
            assertEquals(1f, warning.warningAudio.pitch);
        }
    }

    @Test void malformedSeaAudioIsIsolatedFromWarningAndOtherBlocks() throws IOException {
        for (String bad : List.of("null", "[]", "123", "{\"volume\":{}}", "{\"pitch\":\"bad\"}")) {
            var cfg = load("""
                    {"configVersion":26,"clickGuiTheme":"Keep","legendarySeaCreatureWarningBlock":{
                    "legendarySeaCreatureWarning":true,"legendaryWarningColor":-42,
                    "warningSoundEnabled":false,"warningAudio":%s}}
                    """.formatted(bad));
            assertEquals("Keep", cfg.clickGuiTheme);
            var warning = cfg.legendarySeaCreatureWarningBlock;
            assertTrue(warning.legendarySeaCreatureWarning);
            assertEquals(-42, warning.legendaryWarningColor);
            assertFalse(warning.warningSoundEnabled);
            assertEquals(.5f, warning.warningAudio.volume);
        }
    }

    @Test void partialSeaAudioRetainsUnresolvedSelectionAndRoundTrips() throws IOException {
        for (String id : List.of("未安装.mp3", "other:unavailable")) {
            var cfg = load("""
                    {"configVersion":26,"legendarySeaCreatureWarningBlock":{
                    "warningSoundEnabled":false,"warningAudio":{"sound":"%s","pitch":9}}}
                    """.formatted(id));
            var audio = cfg.legendarySeaCreatureWarningBlock.warningAudio;
            assertEquals(id, audio.sound);
            assertEquals(.5f, audio.volume);
            assertEquals(2f, audio.pitch);
            audio.volume = 0;
            ConfigManager.save(file(), cfg);
            assertEquals(gson.toJsonTree(cfg), gson.toJsonTree(ConfigManager.load(file())));
        }
    }

    @Test void unsafeAlertSettingsRecoverUsingTheirOwnDefaults() {
        for (String id : List.of("../invalid.mp3", "skypocket:custom_stream", "bad", "A:bad")) {
            var alert = new AlertSoundConfig(id, Float.POSITIVE_INFINITY, Float.NaN);
            alert.sanitize(SoundDefaults.DAGGER_SWITCH, .65f, .9f);
            assertEquals(SoundDefaults.DAGGER_SWITCH, alert.sound);
            assertEquals(.65f, alert.volume);
            assertEquals(.9f, alert.pitch);
            alert.volume = 3;
            alert.pitch = -1;
            alert.sanitize(SoundDefaults.DAGGER_SWITCH, .65f, .9f);
            assertEquals(2f, alert.volume);
            assertEquals(.5f, alert.pitch);
        }
    }

    @Test void v25EnablesFeedbackAtHalfVolumeAndPreservesModuleAudio() throws IOException {
        String source = """
                {"configVersion":25,"clickGuiTheme":"MyTheme",
                 "mentionAlertBlock":{"mentionAlertSound":"提示.mp3","mentionAlertPitch":1.5,"mentionAlertVolume":0.7},
                 "miningAbilityReminderBlock":{"miningAbilityReminderSound":"skill.mp3"},
                 "miningBreakPredictBlock":{"miningBreakSound":"mine.mp3"}}
                """;
        var cfg = load(source);
        assertEquals(ConfigManager.CURRENT_VERSION, cfg.configVersion);
        assertTrue(cfg.clickGuiSounds.enabled);
        assertEquals(.5f, cfg.clickGuiSounds.volume);
        assertTrue(cfg.clickGuiSounds.open.enabled);
        assertEquals(ClickGuiSoundConfig.OPEN, cfg.clickGuiSounds.open.sound);
        assertEquals("提示.mp3", cfg.mentionAlertBlock.mentionAlertSound);
        assertEquals(1.5f, cfg.mentionAlertBlock.mentionAlertPitch);
        assertEquals(.7f, cfg.mentionAlertBlock.mentionAlertVolume);
        assertEquals("skill.mp3", cfg.miningAbilityReminderBlock.miningAbilityReminderSound);
        assertEquals("mine.mp3", cfg.miningBreakPredictBlock.miningBreakSound);
        assertEquals(source, Files.readString(dir.resolve("skypocket.json.bak")));
        assertEquals(gson.toJsonTree(cfg), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test void savedInterfaceMuteAndVolumeSurviveUpgradeAndRestart() throws IOException {
        for (int version : List.of(26, ConfigManager.CURRENT_VERSION)) {
            var cfg = load("""
                    {"configVersion":%d,"clickGuiSounds":{"enabled":false,"volume":0.25}}
                    """.formatted(version));
            ConfigManager.save(file(), cfg);
            var saved = ConfigManager.load(file()).clickGuiSounds;
            assertFalse(saved.enabled);
            assertEquals(.25f, saved.volume);
        }
    }

    @Test void v26RepairsNestedFieldsButKeepsUnresolvedIds() throws IOException {
        var cfg = load("""
                {"configVersion":26,"clickGuiSounds":{"enabled":true,"volume":2,
                "open":{"sound":"missing.mp3","pitch":-1},"slider":null,"click":{"sound":"other:missing"}}}
                """);
        var sounds = cfg.clickGuiSounds;
        assertTrue(sounds.enabled);
        assertEquals(1f, sounds.volume);
        assertEquals(.5f, sounds.open.pitch);
        assertTrue(sounds.open.enabled);
        assertEquals("missing.mp3", sounds.open.sound);
        assertEquals("other:missing", sounds.click.sound);
        assertEquals(ClickGuiSoundConfig.SLIDER, sounds.slider.sound);
        ConfigManager.save(file(), cfg);
        assertEquals(gson.toJsonTree(cfg), gson.toJsonTree(ConfigManager.load(file())));
    }

    @Test void malformedFeedbackCannotDiscardExistingConfiguration() throws IOException {
        for (String block : List.of("null", "[]", "{\"open\":[]}", "{\"volume\":\"oops\"}")) {
            var cfg = load("{\"configVersion\":26,\"clickGuiTheme\":\"Keep\",\"clickGuiSounds\":" + block + "}");
            assertEquals("Keep", cfg.clickGuiTheme);
            assertTrue(cfg.clickGuiSounds.enabled);
        }
    }

    @Test void nonFiniteAndUnsafeFieldsAreRepaired() {
        var sounds = new ClickGuiSoundConfig();
        sounds.volume = Float.NaN;
        sounds.open.pitch = Float.POSITIVE_INFINITY;
        sounds.open.sound = "../escape.mp3";
        sounds.click.sound = "skypocket:custom_stream";
        sounds.slider = null;
        sounds.sanitize();
        assertEquals(.5f, sounds.volume);
        assertEquals(1f, sounds.open.pitch);
        assertEquals(ClickGuiSoundConfig.OPEN, sounds.open.sound);
        assertEquals(ClickGuiSoundConfig.CLICK, sounds.click.sound);
        assertNotNull(sounds.slider);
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
