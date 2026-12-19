package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WolfBossRadarTest {
    private static String wolfBossName(String text) {
        String name = SlayerBossTracker.nameOf(text);
        return SlayerBossTracker.isWolf(name) ? name : null;
    }

    @Test
    void onlyWolfBossHealthLinesStartTracking() {
        for (String tier : List.of("I", "II", "III", "IV")) {
            assertEquals("Sven Packmaster", wolfBossName(
                    "[Lv100] Sven Packmaster " + tier + " 10k❤"));
        }
        assertEquals("Packmaster Soul", wolfBossName("[Lv512] Packmaster Soul 19.8M/60M❤"));
        for (String name : List.of("Sven Alpha", "Sven Follower", "Primal Soul", "Warrior Wolf",
                "Ranger Wolf", "Howling Wolf", "Explosive Wolf", "Voidgloom Seraph")) {
            assertNull(wolfBossName("[Lv200] " + name + " 8M❤"));
        }
        assertNull(wolfBossName("Sven Packmaster"));
        assertNull(wolfBossName(null));
    }

    @Test
    void rejectsAreaWolvesPupsAndEveryT5Summon() {
        assertTrue(SlayerBossTracker.wolfBody("Sven Packmaster", false, true, "minecraft:pale"));
        assertTrue(SlayerBossTracker.wolfBody("Packmaster Soul", false, true, "minecraft:snowy"));
        assertFalse(SlayerBossTracker.wolfBody("Sven Packmaster", false, false, "minecraft:pale"));
        assertFalse(SlayerBossTracker.wolfBody("Sven Packmaster", true, true, "minecraft:pale"));
        assertFalse(SlayerBossTracker.wolfBody("Packmaster Soul", false, true, "minecraft:pale"));
        for (String name : List.of("Sven Packmaster", "Packmaster Soul")) {
            for (String variant : List.of("striped", "rusty", "spotted", "black")) {
                assertFalse(SlayerBossTracker.wolfBody(name, false, true, "minecraft:" + variant));
            }
            assertFalse(SlayerBossTracker.wolfBody(name, false, true, null));
        }
    }

    @Test
    void sharedRadarExcludesDisabledSourcesAndNeverMutatesTheirSnapshots() {
        var cfg = new ModConfig();
        var wolf = new SlayerRadarTarget(1, 1, 2, "minecraft:wolf", 0);
        var glyph = new SlayerRadarTarget(2, 3, 4, "minecraft:beacon", 2);
        var wolves = List.of(wolf);
        var endermen = List.of(glyph);
        cfg.wolfSlayerHelperBlock.wolfHelperRadarEnabled = true;
        cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled = true;
        assertTrue(SlayerRadar.combine(cfg, endermen, wolves).isEmpty());
        cfg.wolfSlayerHelperBlock.wolfHelperEnabled = true;
        assertEquals(wolves, SlayerRadar.combine(cfg, endermen, wolves));
        cfg.endermanSlayerHelperBlock.endermanHelperEnabled = true;
        assertEquals(List.of(glyph, wolf), SlayerRadar.combine(cfg, endermen, wolves));
        cfg.wolfSlayerHelperBlock.wolfHelperRadarEnabled = false;
        assertEquals(endermen, SlayerRadar.combine(cfg, endermen, wolves));
    }
}
