package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.skyblock.ThunderBottleTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.ThunderBottleConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.IconRowBounds;
import dev.skypocket.hud.ThunderBottleHudElement;

import java.util.List;

/** Shows how much charge the thunder, storm or hurricane bottle in the inventory holds. SkyBlock-only. */
public final class ThunderBottleFeature implements FeatureModule {

    @Override
    public String id() {
        return "thunder_bottle";
    }

    @Override
    public String name() {
        return "雷瓶显示";
    }

    @Override
    public Category category() {
        return Category.HUD;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().thunderBottleBlock.thunderBottleEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().thunderBottleBlock.thunderBottleEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("显示", "显示背包中的雷瓶、风暴瓶或飓风瓶充能"),
                new ColorSetting("文字颜色",
                        () -> cfg.thunderBottleBlock.thunderBottleColor, v -> cfg.thunderBottleBlock.thunderBottleColor = v));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("雷瓶显示")
                .moduleId(id())
                .target("THUNDER_BOTTLE")
                .lines(ThunderBottleHudElement::previewLines)
                .x(c -> cfg(c).thunderBottleX, (c, v) -> cfg(c).thunderBottleX = v)
                .y(c -> cfg(c).thunderBottleY, (c, v) -> cfg(c).thunderBottleY = v)
                .scale(c -> cfg(c).thunderBottleScale, (c, v) -> cfg(c).thunderBottleScale = (float) v)
                .defaults(10, 198)
                .visibleWhen(c -> cfg(c).thunderBottleEnabled)
                // Same icon-plus-text row as the skill display, so the same measurement.
                .bounds((c, ox, oy, lines, scale, out) -> IconRowBounds.measure(
                        ConfigManager.get(), ox, oy, lines, scale, out,
                        ThunderBottleHudElement.ICON_SIZE, ThunderBottleHudElement.TEXT_GAP))
                .preview((graphics, c) -> ThunderBottleHudElement.preview(graphics, ConfigManager.get()))
                .build());
    }

    /** The config object the spec accessors receive. */
    private static ThunderBottleConfig cfg(Object ignored) {
        return ConfigManager.get().thunderBottleBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(ThunderBottleHudElement::register);
        runtime.onInit(ThunderBottleTracker::init);
        runtime.onTick(ThunderBottleTracker::tick);
    }
}
