package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.Setting;

import java.util.List;
import java.util.Set;

/** Outlines the local player in third person with a configurable colour. */
public final class PlayerGlowFeature implements FeatureModule {

    @Override
    public String id() {
        return "player_glow";
    }

    @Override
    public String name() {
        return "人物发光";
    }

    @Override
    public Set<FeatureTag> functionalTags() {
        return Set.of(FeatureTag.ESP);
    }

    @Override
    public Category category() {
        return Category.VISIBILITY;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().playerGlowBlock.playerGlowEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().playerGlowBlock.playerGlowEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("外观", "调整玩家发光的颜色"),
                new ColorSetting("发光颜色",
                        () -> cfg.playerGlowBlock.playerGlowColor, v -> cfg.playerGlowBlock.playerGlowColor = v));
    }
}
