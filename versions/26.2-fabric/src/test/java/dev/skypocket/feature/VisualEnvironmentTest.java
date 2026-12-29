package dev.skypocket.feature;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.modules.TimeChangerFeature;
import dev.skypocket.feature.modules.WeatherChangerFeature;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.SliderSetting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VisualEnvironmentTest {
    @Test void dayPresetsAndCustomTimeResetWithoutTogglingModules() {
        var cfg = new ModConfig();
        var time = cfg.timeChangerBlock;
        assertFalse(time.enabled);
        time.enabled = true;
        var module = new TimeChangerFeature();
        assertEquals(Category.RENDER, module.category());
        var rows = SettingDefaults.build(cfg, module::buildSettings);
        var periods = (ChoiceSetting) rows.get(1);
        var custom = (SliderSetting) rows.get(2);
        assertFalse(custom.isVisible());
        int[] ticks = {0, 1000, 6000, 12000, 13000, 18000};
        for (int i = 0; i < ticks.length; i++) {
            periods.select(i);
            assertEquals(ticks[i], time.visualTicks());
        }
        periods.select(6);
        assertTrue(custom.isVisible());
        custom.setValue(23456);
        assertEquals(23456, time.visualTicks());
        periods.select(3);
        new SettingDefaults(rows).restore();
        assertEquals(1000, time.visualTicks());
        assertEquals(1000, time.ticks);
        assertTrue(time.enabled);
        assertFalse(cfg.weatherChangerBlock.enabled);
    }

    @Test void clientClockResumesAtLatestServerValue() {
        var time = new ModConfig().timeChangerBlock;
        long start = 8_000_000_000L;
        assertEquals(start, time.clientTicks(start));
        time.enabled = true;
        time.preset = 6;
        time.ticks = 10000;
        assertEquals(10000, time.clientTicks(start));
        assertEquals(10000, time.clientTicks(start + 500));
        time.enabled = false;
        assertEquals(start + 500, time.clientTicks(start + 500));
    }

    @Test void weatherPassesThroughRealValuesWhenDisabled() {
        var cfg = new ModConfig();
        var weather = cfg.weatherChangerBlock;
        var module = new WeatherChangerFeature();
        assertEquals(Category.RENDER, module.category());
        var rows = SettingDefaults.build(cfg, module::buildSettings);
        var options = (ChoiceSetting) rows.get(1);
        assertFalse(weather.enabled);
        weather.enabled = true;
        for (int i = 0; i < 3; i++) {
            options.select(i);
            assertEquals(i == 0 ? 0f : 1f, weather.rain(0.42f));
            assertEquals(i == 2 ? 1f : 0f, weather.thunder(0.21f));
        }
        weather.enabled = false;
        assertEquals(0.42f, weather.rain(0.42f));
        assertEquals(0.21f, weather.thunder(0.21f));
        new SettingDefaults(rows).restore();
        assertEquals(0, weather.weather);
        assertFalse(cfg.timeChangerBlock.enabled);
    }

    @Test void sanitizeClampsTicksAndRejectsUnknownOptions() {
        var cfg = new ModConfig();
        cfg.timeChangerBlock.preset = 8;
        cfg.timeChangerBlock.ticks = 24000;
        cfg.weatherChangerBlock.weather = -1;
        cfg.sanitize();
        assertEquals(1, cfg.timeChangerBlock.preset);
        assertEquals(23999, cfg.timeChangerBlock.ticks);
        assertEquals(0, cfg.weatherChangerBlock.weather);
        cfg.timeChangerBlock.ticks = -300;
        cfg.sanitize();
        assertEquals(0, cfg.timeChangerBlock.ticks);
    }
}
