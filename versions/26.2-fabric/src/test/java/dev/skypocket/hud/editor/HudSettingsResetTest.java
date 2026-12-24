package dev.skypocket.hud.editor;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.modules.StatsDisplayFeature;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.HudSettingsFilter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudSettingsResetTest {
    @Test
    void healthPopupKeepsManaSettingsAndBothPositions() {
        var live = new ModConfig();
        var stats = live.statsDisplayBlock;
        stats.statsEnabled = true;
        stats.statsHealthBarX = 72;
        stats.statsHealthBarY = 105;
        stats.statsManaBarX = 53;
        stats.statsManaBarY = 241;
        stats.statsHealthBarScale = 3f;
        stats.statsHealthColor = 123;
        stats.statsManaBarScale = 2f;
        stats.statsManaColor = 456;
        var page = SettingDefaults.build(live, new StatsDisplayFeature()::buildSettings);
        var health = HudSettingsFilter.forTarget(page, "BAR_HEALTH");
        new SettingDefaults(health).restore();

        var defaults = new ModConfig().statsDisplayBlock;
        assertEquals(defaults.statsHealthBarScale, stats.statsHealthBarScale);
        assertEquals(defaults.statsHealthColor, stats.statsHealthColor);
        assertEquals(2f, stats.statsManaBarScale);
        assertEquals(456, stats.statsManaColor);
        assertEquals(72, stats.statsHealthBarX);
        assertEquals(105, stats.statsHealthBarY);
        assertEquals(53, stats.statsManaBarX);
        assertEquals(241, stats.statsManaBarY);
        assertTrue(stats.statsEnabled);
    }
}
