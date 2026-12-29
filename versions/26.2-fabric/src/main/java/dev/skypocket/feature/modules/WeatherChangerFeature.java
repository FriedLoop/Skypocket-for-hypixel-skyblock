package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

public final class WeatherChangerFeature implements FeatureModule {
    @Override public String id() { return "weather_changer"; }
    @Override public String name() { return "天气调整"; }
    @Override public Category category() { return Category.RENDER; }
    @Override public boolean isEnabled() { return ConfigManager.get().weatherChangerBlock.enabled; }
    @Override public void setEnabled(boolean value) { ConfigManager.get().weatherChangerBlock.enabled = value; }

    @Override public List<Setting> buildSettings(ModConfig cfg) {
        var options = cfg.weatherChangerBlock;
        return List.of(
                new Header("固定天气", "本地雨声和水花同步变化，雨雪由群系决定"),
                new ChoiceSetting("天气", List.of("晴天", "降雨", "雷暴"),
                        () -> options.weather, value -> options.weather = value));
    }
}
