package dev.skypocket.config;

import com.google.gson.Gson;
import dev.skypocket.feature.modules.EndermanSlayerHelperFeature;
import dev.skypocket.feature.modules.WolfSlayerHelperFeature;
import dev.skypocket.hud.SlayerRadarHudElement;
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
