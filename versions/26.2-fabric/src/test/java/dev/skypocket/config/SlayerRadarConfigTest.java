package dev.skypocket.config;

import com.google.gson.Gson;
import dev.skypocket.feature.modules.EndermanSlayerHelperFeature;
import dev.skypocket.feature.modules.WolfSlayerHelperFeature;
import dev.skypocket.hud.SlayerRadarHudElement;
import dev.skypocket.hud.BlazeCombatHud;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class SlayerRadarConfigTest {
    private final Gson gson = new Gson();

    private ModConfig read(String json) {
        ModConfig config = ConfigJson.read(gson, new StringReader(json));
        config.sanitize();
        return config;
    }

    @Test
    void spiderOptionsRoundTripWithoutChangingSharedPosition() {
        var cfg = read("{\"configVersion\":27}");
        var s = cfg.spiderSlayerHelperBlock;
        assertFalse(s.enabled);
        assertTrue(s.highlight && s.radar && s.bossRadar);
        assertFalse(s.eggRadar || s.fill || s.throughWalls);
        cfg.slayerRadarBlock.x = 217;
        s.enabled = s.eggRadar = s.fill = s.throughWalls = true;
        s.highlight = s.bossRadar = false;
        s.color = 0xff12abcd;
        var restored = read(gson.toJson(cfg));
        var saved = restored.spiderSlayerHelperBlock;
        assertTrue(saved.enabled && saved.eggRadar && saved.fill && saved.throughWalls);
        assertFalse(saved.highlight || saved.bossRadar);
        assertEquals(0xff12abcd, saved.color);
        assertEquals(217, restored.slayerRadarBlock.x);
    }

    @Test
    void screenshotDefaultsDoNotOverwriteSavedRadarSettings() {
        var radar = new ModConfig().slayerRadarBlock;
        assertTrue(radar.autoCenter);
        assertEquals(160, radar.radius);
        assertEquals(2, radar.arcWidth);
        assertEquals(5, radar.triangleGap);
        assertEquals(10, radar.triangleSize);
        assertEquals(16, radar.headSize);
        assertEquals(8, radar.headGap);
        assertEquals(2, radar.nearDistance);
        assertEquals(4, radar.midDistance);
        assertEquals(8, radar.farDistance);
        assertEquals(0xff4ade80, radar.nearColor);
        assertEquals(0xffffd23f, radar.midColor);
        assertEquals(0xffff5a5f, radar.farColor);
        var saved = read("""
                {"configVersion":25,"slayerRadarBlock":{"autoCenter":false,"radius":64,"triangleSize":14}}
                """);
        var restored = read(gson.toJson(saved)).slayerRadarBlock;
        assertFalse(restored.autoCenter);
        assertEquals(64, restored.radius);
        assertEquals(14, restored.triangleSize);
    }

    @Test
    void autoCenterLocksOnlyCoordinatesAndEachHudCanUnlockIndependently() {
        ModConfig c = new ModConfig();
        var radar = SlayerRadarHudElement.spec();
        var dagger = BlazeCombatHud.spec();
        c.slayerRadarBlock.autoCenter = false;
        c.blazeSlayerHelperBlock.center = false;
        for (var spec : java.util.List.of(radar, dagger)) {
            spec.setX(c, 83);
            spec.setY(c, 71);
        }
        c.slayerRadarBlock.autoCenter = true;
        c.blazeSlayerHelperBlock.center = true;
        for (var spec : java.util.List.of(radar, dagger)) {
            assertTrue(spec.positionLocked(c));
            spec.setX(c, 1);
            spec.setY(c, 2);
            spec.setScale(c, 1.5);
            assertEquals(83, spec.x(c));
            assertEquals(71, spec.y(c));
            assertEquals(1.5, spec.scale(c));
        }
        c.blazeSlayerHelperBlock.center = false;
        assertFalse(dagger.positionLocked(c));
        assertTrue(radar.positionLocked(c));
        dagger.setX(c, 42);
        assertEquals(42, dagger.x(c));
        c.slayerRadarBlock.autoCenter = false;
        assertEquals(83, radar.x(c));
        radar.setY(c, 93);
        assertEquals(93, radar.y(c));
    }

    @Test
    void v19AppearanceAndManualPlacementSurviveEditorAndReload() {
        ModConfig config = read("""
                {"configVersion":19, "endermanSlayerHelperBlock":{
                    "endermanHelperEnabled":true, "endermanHelperRadarEnabled":true,
                    "endermanHelperRadarAutoCenter":false,
                    "endermanHelperRadarX":123, "endermanHelperRadarY":45, "endermanHelperRadarScale":1.5,
                    "endermanHelperRadarRadius":80, "endermanHelperRadarArcWidth":3,
                    "endermanHelperRadarTriangleGap":6, "endermanHelperRadarTriangleSize":18,
                    "endermanHelperRadarHeadGap":9, "endermanHelperRadarHeadSize":20,
                    "endermanHelperRadarNearDistance":3, "endermanHelperRadarMidDistance":6,
                    "endermanHelperRadarFarDistance":12, "endermanHelperRadarNearColor":-1,
                    "endermanHelperRadarMidColor":-2, "endermanHelperRadarFarColor":-3
                }}
                """);
        var radar = config.slayerRadarBlock;
        assertFalse(radar.autoCenter);
        assertEquals(80, radar.radius);
        assertEquals(3, radar.arcWidth);
        assertEquals(6, radar.triangleGap);
        assertEquals(18, radar.triangleSize);
        assertEquals(9, radar.headGap);
        assertEquals(20, radar.headSize);
        assertEquals(3, radar.nearDistance);
        assertEquals(6, radar.midDistance);
        assertEquals(12, radar.farDistance);
        assertEquals(-1, radar.nearColor);
        assertEquals(-2, radar.midColor);
        assertEquals(-3, radar.farColor);

        var specs = new EndermanSlayerHelperFeature().hud();
        assertEquals(1, specs.size());
        var alert = specs.getFirst();
        assertFalse(alert.visible(config));
        assertFalse(config.endermanSlayerHelperBlock.radarTrackYangGlyph);
        var spec = SlayerRadarHudElement.spec();
        assertEquals("ENDERMAN_SLAYER_RADAR", spec.targetName());
        assertTrue(spec.synced());
        assertTrue(spec.visible(config));
        assertEquals(123, spec.x(config));
        assertEquals(45, spec.y(config));
        assertEquals(1.5, spec.scale(config));
        spec.setX(config, 77);
        spec.setY(config, 88);
        spec.setScale(config, 0.75);
        config.configVersion = 20;
        String saved = gson.toJson(config);
        assertFalse(saved.contains("endermanHelperRadarX"));
        ModConfig restored = read(saved);
        assertEquals(77, spec.x(restored));
        assertEquals(88, spec.y(restored));
        assertEquals(0.75, spec.scale(restored));
        assertFalse(restored.slayerRadarBlock.autoCenter);
        assertTrue(spec.visible(restored));
        restored.endermanSlayerHelperBlock.endermanHelperRadarEnabled = false;
        assertFalse(spec.visible(restored));
        restored.endermanSlayerHelperBlock.yangGlyphAlert = true;
        assertTrue(alert.visible(restored));
        restored.endermanSlayerHelperBlock.endermanHelperEnabled = false;
        assertFalse(alert.visible(restored));
    }

    @Test
    void wolfUsesOneSharedLayoutAndRequiresBothSwitches() {
        ModConfig config = read("""
                {"configVersion":22,"wolfSlayerHelperBlock":{"wolfHelperEnabled":true,
                "wolfHelperMarkerEnabled":false,"wolfHelperHideSummons":false},
                "slayerRadarBlock":{"x":99,"y":51,"scale":1.5,"autoCenter":false}}
                """);
        var radar = SlayerRadarHudElement.spec();
        assertFalse(radar.visible(config));
        assertTrue(new WolfSlayerHelperFeature().hud().isEmpty());
        config.wolfSlayerHelperBlock.wolfHelperRadarEnabled = true;
        assertTrue(radar.visible(config));
        assertEquals(99, radar.x(config));
        radar.setY(config, 63);
        var reload = read(gson.toJson(config));
        assertTrue(radar.visible(reload));
        reload.wolfSlayerHelperBlock.wolfHelperEnabled = false;
        assertFalse(radar.visible(reload));
        reload.endermanSlayerHelperBlock.endermanHelperEnabled = true;
        reload.endermanSlayerHelperBlock.endermanHelperRadarEnabled = true;
        assertTrue(radar.visible(reload));
        assertEquals(63, radar.y(reload));
        assertEquals(1.5, radar.scale(reload));
    }

    @Test
    void v21KeepsGlyphTrackingAndLeavesHeadsOptIn() {
        ModConfig config = read("""
                {"configVersion":21, "endermanSlayerHelperBlock":{"radarTrackYangGlyph":true}}
                """);
        assertTrue(config.endermanSlayerHelperBlock.radarTrackYangGlyph);
        assertFalse(config.endermanSlayerHelperBlock.radarTrackNukekubi);
        config.endermanSlayerHelperBlock.radarTrackYangGlyph = false;
        config.endermanSlayerHelperBlock.radarTrackNukekubi = true;
        var restored = read(gson.toJson(config)).endermanSlayerHelperBlock;
        assertTrue(restored.radarTrackNukekubi);
        assertFalse(restored.radarTrackYangGlyph);
    }

    @Test
    void v18DefaultsToCenteredWithoutLosingStoredPosition() {
        ModConfig config = read("""
                {"configVersion":18, "endermanSlayerHelperBlock":{
                    "endermanHelperRadarX":91, "endermanHelperRadarY":73, "endermanHelperRadarScale":2
                }}
                """);
        assertTrue(config.slayerRadarBlock.autoCenter);
        assertEquals(91, config.slayerRadarBlock.x);
        assertEquals(73, config.slayerRadarBlock.y);
        assertEquals(2, config.slayerRadarBlock.scale);
        assertFalse(config.endermanSlayerHelperBlock.endermanHelperRadarEnabled);
    }

    @Test
    void sharedValuesTakePrecedenceAndStillGetSanitized() {
        ModConfig config = read("""
                {"configVersion":19, "endermanSlayerHelperBlock":{"endermanHelperRadarX":99},
                 "slayerRadarBlock":{"x":42, "scale":0}}
                """);
        assertEquals(42, config.slayerRadarBlock.x);
        assertEquals(0.25, config.slayerRadarBlock.scale);
    }
}
