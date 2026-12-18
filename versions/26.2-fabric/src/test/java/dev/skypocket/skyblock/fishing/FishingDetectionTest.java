package dev.skypocket.skyblock.fishing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FishingDetectionTest {
    @Test
    void hotspotStatsIgnoreCaseAndKeepUnknownMarkersUnclassified() {
        assertEquals(HotspotType.FISHING_SPEED, HotspotType.fromText("+15 Fishing Speed"));
        assertEquals(HotspotType.SEA_CREATURE, HotspotType.fromText("+5 sea creature chance"));
        assertEquals(HotspotType.DOUBLE_HOOK, HotspotType.fromText("+10 DOUBLE HOOK CHANCE"));
        assertEquals(HotspotType.TROPHY, HotspotType.fromText("+3 Trophy Chance"));
        assertEquals(HotspotType.TREASURE, HotspotType.fromText("+2 Treasure Chance"));
        assertNull(HotspotType.fromText("HOTSPOT"));
        assertNull(HotspotType.fromText(null));
    }

    @Test
    void seaCreatureAlertsRequireAnExactSpawnMessage() {
        String thunder = "You hear a massive rumble as Thunder emerges.";
        assertTrue(SeaCreatureMessages.isLegendaryOrAbove(thunder));
        assertTrue(SeaCreatureMessages.isLegendaryOrAbove(
                "A Puddle Jumper is preparing for liftoff—cast your rod into it and hold on tight!"));
        assertFalse(SeaCreatureMessages.isLegendaryOrAbove("Player: " + thunder));
        assertFalse(SeaCreatureMessages.isLegendaryOrAbove(thunder + " "));
        assertFalse(SeaCreatureMessages.isLegendaryOrAbove(null));
    }
}
