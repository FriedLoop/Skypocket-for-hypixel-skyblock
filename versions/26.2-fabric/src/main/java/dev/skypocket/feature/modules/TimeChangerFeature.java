package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.TimeChangerConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SliderSetting;

import java.util.List;

public final class TimeChangerFeature implements FeatureModule {
    @Override public String id() { return "time_changer"; }
    @Override public String name() { return "时间调整"; }
    @Override public Category category() { return Category.RENDER; }
    @Override public boolean isEnabled() { return ConfigManager.get().timeChangerBlock.enabled; }
    @Override public void setEnabled(boolean value) { ConfigManager.get().timeChangerBlock.enabled = value; }

    @Override public List<Setting> buildSettings(ModConfig cfg) {
        var options = cfg.timeChangerBlock;
        return List.of(
                new Header("固定时间", "固定客户端时钟，关闭后跟随世界时间"),
                new ChoiceSetting("时段", List.of("日出", "白天", "正午", "日落", "夜晚", "午夜", "自定义"),
                        () -> options.preset, value -> options.preset = value, true),
                new SliderSetting("自定义时间（刻）", 0, 23999, () -> options.ticks,
                        value -> options.ticks = (int) value, "%.0f", 1)
                        .visibleWhen(() -> options.preset == TimeChangerConfig.CUSTOM));
    }
}
