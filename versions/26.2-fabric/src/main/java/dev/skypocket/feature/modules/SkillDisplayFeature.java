package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.skyblock.SkillDisplayTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.SkillDisplayConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.IconRowBounds;
import dev.skypocket.hud.SkillDisplayHudElement;

import java.util.List;

/** Shows the skill that just gained XP, with current progress. SkyBlock-only. */
public final class SkillDisplayFeature implements FeatureModule {

    @Override
    public String id() {
        return "skill_display";
    }

    @Override
    public String name() {
        return "技能进度显示";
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
        return ConfigManager.get().skillDisplayBlock.skillDisplayEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().skillDisplayBlock.skillDisplayEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("显示",
                        "显示最近获得经验的技能、当前 XP 和下一级需求，图标使用原版物品"),
                new BooleanSetting("仅显示百分比",
                        () -> cfg.skillDisplayBlock.skillDisplayPercentageOnly,
                        v -> cfg.skillDisplayBlock.skillDisplayPercentageOnly = v),
                new ColorSetting("文字颜色",
                        () -> cfg.skillDisplayBlock.skillDisplayColor, v -> cfg.skillDisplayBlock.skillDisplayColor = v),
                new SliderSetting("显示时长", 1, 8,
                        () -> cfg.skillDisplayBlock.skillDisplayDurationMs / 1000.0,
                        v -> cfg.skillDisplayBlock.skillDisplayDurationMs = (int) Math.round(v * 1000),
                        "%.0fs", 1));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("技能进度显示")
                .moduleId(id())
                .target("SKILL_DISPLAY")
                .lines(SkillDisplayHudElement::previewLines)
                .x(c -> cfg(c).skillDisplayX, (c, v) -> cfg(c).skillDisplayX = v)
                .y(c -> cfg(c).skillDisplayY, (c, v) -> cfg(c).skillDisplayY = v)
                .scale(c -> cfg(c).skillDisplayScale, (c, v) -> cfg(c).skillDisplayScale = (float) v)
                .defaults(10, 130)
                .visibleWhen(c -> cfg(c).skillDisplayEnabled)
                // The box is wider than the text by the icon and its gap; only the element knows
                // that, so it measures itself instead of letting the editor guess from the line.
                .bounds((c, ox, oy, lines, scale, out) -> IconRowBounds.measure(
                        ConfigManager.get(), ox, oy, lines, scale, out,
                        SkillDisplayHudElement.ICON_SIZE, SkillDisplayHudElement.TEXT_GAP))
                .preview((graphics, c) -> SkillDisplayHudElement.preview(graphics, ConfigManager.get()))
                .build());
    }

    /** The config object the spec accessors receive. */
    private static SkillDisplayConfig cfg(Object ignored) {
        return ConfigManager.get().skillDisplayBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(SkillDisplayHudElement::register);
        runtime.onInit(SkillDisplayTracker::init);
    }
}
