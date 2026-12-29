package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.feature.SoundSettings;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.hud.LegendarySeaCreatureWarningHudElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Warns when a legendary or mythic sea creature spawns. SkyBlock-only. */
public final class LegendarySeaCreatureWarningFeature implements FeatureModule {

    @Override
    public String id() {
        return "legendary_sea_creature_warning";
    }

    @Override
    public String name() {
        return "传奇海怪警告";
    }

    @Override
    public Set<FeatureTag> functionalTags() {
        return Set.of(FeatureTag.NTF);
    }

    @Override
    public Category category() {
        return Category.FISHING;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().legendarySeaCreatureWarningBlock.legendarySeaCreatureWarning;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().legendarySeaCreatureWarningBlock.legendarySeaCreatureWarning = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        var warning = cfg.legendarySeaCreatureWarningBlock;
        var audio = new ArrayList<Setting>();
        SoundSettings.add(audio, warning.warningAudio);
        return List.of(
                new Header("警告", "检测传奇/神话海怪刷新并显示中央警告"),
                new ColorSetting("警告颜色",
                        () -> warning.legendaryWarningColor, v -> warning.legendaryWarningColor = v),
                // Stored in milliseconds, shown in whole seconds. The /1000 and *1000 round-trip is
                // kept exactly as it was: it is what produces the ".0s" readout.
                new SliderSetting("显示时长", 1, 10,
                        () -> warning.legendaryWarningDurationMs / 1000.0,
                        v -> warning.legendaryWarningDurationMs = (int) Math.round(v * 1000),
                        "%.0fs", 1),
                new GroupSetting("声音提醒", () -> warning.warningSoundEnabled, v -> warning.warningSoundEnabled = v, audio)
                        .subtitle("关闭声音后仍显示中央警告"));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(LegendarySeaCreatureWarningHudElement::register);
    }
}
