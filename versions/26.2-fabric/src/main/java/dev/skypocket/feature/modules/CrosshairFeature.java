package dev.skypocket.feature.modules;

import dev.skypocket.hud.CrosshairHudElement;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.gui.setting.V2CustomSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.crosshair.CrosshairPresetPanel;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.util.ColorUtil;
import java.util.List;

public final class CrosshairFeature implements FeatureModule {
    private final CrosshairPresetPanel presets = new CrosshairPresetPanel();

    @Override
    public String id() {
        return "crosshair";
    }

    @Override
    public String name() {
        return "自定义准星";
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean wip() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().crosshairBlock.crosshairEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().crosshairBlock.crosshairEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        boolean[] defaultGrid = new dev.skypocket.config.feature.CrosshairConfig().crosshairGrid;
        return List.of(
                new Header("预览", "实时预览准星形状与像素网格"),
                new V2CustomSetting(380, (row, palette, host) -> presets.build(cfg, row, palette, host))
                        .onReset(() -> !java.util.Arrays.equals(cfg.crosshairBlock.crosshairGrid, defaultGrid)
                                        || !cfg.crosshairBlock.crosshairPresetKey.isEmpty(),
                                () -> {
                                    presets.beforeEdit(cfg, null);
                                    cfg.crosshairBlock.crosshairGrid = defaultGrid.clone();
                                    cfg.crosshairBlock.crosshairPresetKey = "";
                                }),

                new GroupSetting("外观", List.of(
                        new BooleanSetting("描边",
                                () -> cfg.crosshairBlock.crosshairStroke, v -> {
                                    presets.beforeEdit(cfg, null);
                                    cfg.crosshairBlock.crosshairStroke = v;
                                }),
                        new SliderSetting("描边宽度", 0.5, 4.0,
                                () -> cfg.crosshairBlock.crosshairStrokeWidth,
                                v -> {
                                    presets.beforeEdit(cfg, "StrokeWidth");
                                    cfg.crosshairBlock.crosshairStrokeWidth = (float) v;
                                }, "%.1f", 0.1),
                        new ColorSetting("准星颜色", cfg::getCrosshairColorARGB, v -> {
                            presets.beforeEdit(cfg, "color");
                            cfg.crosshairBlock.crosshairRed = ColorUtil.red(v);
                            cfg.crosshairBlock.crosshairGreen = ColorUtil.green(v);
                            cfg.crosshairBlock.crosshairBlue = ColorUtil.blue(v);
                            cfg.crosshairBlock.crosshairAlpha = ColorUtil.alpha(v);
                        }),
                        // Upper bound 3, matching ModConfig.sanitize's clamp: a larger cell would be
                        // clamped on the next load and the slider would snap back.
                        new SliderSetting("像素大小", 1, 3,
                                () -> cfg.crosshairBlock.crosshairPixelSize,
                                v -> {
                                    presets.beforeEdit(cfg, "PixelSize");
                                    cfg.crosshairBlock.crosshairPixelSize = (float) v;
                                }, "%.0f", 1),
                        new SliderSetting("缩放", 0.25, 4.0,
                                () -> cfg.crosshairBlock.crosshairScale,
                                v -> {
                                    presets.beforeEdit(cfg, "Scale");
                                    cfg.crosshairBlock.crosshairScale = (float) v;
                                }, "%.2f", ModConfig.SCALE_GRID)))
                        .subtitle("调整准星线条、颜色、像素大小与缩放"),

                // The switch is the feature's own flag: the renderer reads this field, so turning it
                // off really does stop the tint.
                new GroupSetting("目标变色", () -> cfg.crosshairBlock.crosshairEntityColorEnabled,
                        v -> cfg.crosshairBlock.crosshairEntityColorEnabled = v, List.of(
                        new ColorSetting("友好颜色",
                                () -> cfg.crosshairBlock.crosshairFriendlyColor, v -> cfg.crosshairBlock.crosshairFriendlyColor = v),
                        new ColorSetting("中立颜色",
                                () -> cfg.crosshairBlock.crosshairNeutralColor, v -> cfg.crosshairBlock.crosshairNeutralColor = v),
                        new ColorSetting("敌对颜色",
                                () -> cfg.crosshairBlock.crosshairHostileColor, v -> cfg.crosshairBlock.crosshairHostileColor = v),
                        new ColorSetting("箱子颜色",
                                () -> cfg.crosshairBlock.crosshairContainerColor,
                                v -> cfg.crosshairBlock.crosshairContainerColor = v)))
                        .subtitle("按目标类型切换准星颜色"));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(CrosshairHudElement::register);
    }
}
