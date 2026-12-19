package dev.skypocket.hud;

import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.Test;

import static dev.skypocket.hud.SlayerRadarHudElement.markerColor;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SlayerRadarColorTest {
    @Test
    void demonlordAndBothClonesUseRadarDistanceEvenWhenImmune() {
        ModConfig all = new ModConfig();
        var radar = all.slayerRadarBlock;
        for (String key : new String[]{"blaze:blaze", "blaze:wither_skeleton",
                "blaze:zombified_piglin", "blaze:immune"}) {
            assertEquals(radar.farColor, markerColor(all, key, 16), key);
            assertEquals(radar.midColor, markerColor(all, key, 4), key);
            assertEquals(radar.nearColor, markerColor(all, key, 1), key);
        }
    }

    @Test
    void customRadarGradientIsIndependentOfWorldMarkerAndPillarColors() {
        ModConfig all = new ModConfig();
        all.slayerRadarBlock.midDistance = 6;
        all.slayerRadarBlock.midColor = 0xff345678;
        all.blazeSlayerHelperBlock.markerColor = 0xffabcdef;
        all.blazeSlayerHelperBlock.pillarColor = 0xff123456;
        assertEquals(0xff345678, markerColor(all, "blaze:blaze", 6));
        assertEquals(markerColor(all, "wolf", 5), markerColor(all, "blaze:wither_skeleton", 5));
        assertEquals(0xff123456, markerColor(all, "blaze:pillar", 12));
    }
}
