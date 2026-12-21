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

/** Custom outline colour for the Ender Dragon. SkyBlock-only. */
public final class DragonGlowFeature implements FeatureModule {

    @Override
    public String id() {
        return "dragon_glow";
    }

    @Override
    public String name() {
        return "末影龙发光";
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
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().dragonGlowBlock.dragonGlowEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().dragonGlowBlock.dragonGlowEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("外观", "调整末影龙发光的颜色"),
                new ColorSetting("发光颜色",
                        () -> cfg.dragonGlowBlock.dragonGlowColor, v -> cfg.dragonGlowBlock.dragonGlowColor = v));
    }
}
