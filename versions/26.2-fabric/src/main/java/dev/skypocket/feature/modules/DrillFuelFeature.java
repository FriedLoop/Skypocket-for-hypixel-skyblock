package dev.skypocket.feature.modules;

import dev.skypocket.skyblock.mining.DrillFuelTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.DrillFuelBarConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.DrillFuelBarHudElement;
import dev.skypocket.hud.HudSpec;

import java.util.List;

/** Shows the drill's remaining fuel as a bar while a drill is held. SkyBlock-only. */
public final class DrillFuelFeature implements FeatureModule {

    @Override
    public String id() {
        return "drill_fuel_bar";
    }

    @Override
    public String name() {
        return "钻头燃料条";
    }

    @Override
    public Category category() {
        return Category.MINING;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().drillFuelBarBlock.drillFuelBarEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().drillFuelBarBlock.drillFuelBarEnabled = value;
    }

    @Override
    public List<Setting> settings() {
        var cfg = ConfigManager.get();
        return List.of(
                new Header("显示", "手持钻头时显示燃料条，使用现有条形纹理"),
                new BooleanSetting("显示数字",
                        () -> cfg.drillFuelBarBlock.drillFuelShowNumber, v -> cfg.drillFuelBarBlock.drillFuelShowNumber = v),
                new ColorSetting("燃料条颜色",
                        () -> cfg.drillFuelBarBlock.drillFuelBarColor, v -> cfg.drillFuelBarBlock.drillFuelBarColor = v),
                // Width and height are ints; the slider still reports a double and truncates.
                new SliderSetting("宽度", 40, 400,
                        () -> cfg.drillFuelBarBlock.drillFuelBarWidth, v -> cfg.drillFuelBarBlock.drillFuelBarWidth = (int) v,
                        "%.0f", 1),
                new SliderSetting("高度", 8, 20,
                        () -> cfg.drillFuelBarBlock.drillFuelBarHeight, v -> cfg.drillFuelBarBlock.drillFuelBarHeight = (int) v,
                        "%.0f", 1));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("钻头燃料条")
                .moduleId(id())
                .target("DRILL_FUEL_BAR")
                .lines(DrillFuelBarHudElement::previewLines)
                .x(c -> cfg(c).drillFuelBarX, (c, v) -> cfg(c).drillFuelBarX = v)
                .y(c -> cfg(c).drillFuelBarY, (c, v) -> cfg(c).drillFuelBarY = v)
                .scale(c -> cfg(c).drillFuelBarScale, (c, v) -> cfg(c).drillFuelBarScale = (float) v)
                .defaults(10, 150)
                .visibleWhen(c -> cfg(c).drillFuelBarEnabled)
                // A rectangle: width and height are stored, and the pose supplies the scale.
                .bounds((c, ox, oy, lines, scale, out) -> {
                    ModConfig cfg = ConfigManager.get();
                    out[0] = ox;
                    out[1] = oy;
                    out[2] = DrillFuelBarHudElement.width(cfg, scale);
                    out[3] = DrillFuelBarHudElement.height(cfg, scale);
                })
                .resizable(new HudSpec.Resizable() {
                    @Override public int width(Object c) { return cfg(c).drillFuelBarWidth; }
                    @Override public void setWidth(Object c, int value) { cfg(c).drillFuelBarWidth = value; }
                    @Override public int height(Object c) { return cfg(c).drillFuelBarHeight; }
                    @Override public void setHeight(Object c, int value) { cfg(c).drillFuelBarHeight = value; }
                    // Same bounds the element's own sanitize() clamps to, so a drag and a slider
                    // cannot disagree about what is reachable.
                    @Override public int minWidth() { return 40; }
                    @Override public int maxWidth() { return 400; }
                    @Override public int minHeight() { return 8; }
                    @Override public int maxHeight() { return 20; }
                })
                .preview((graphics, c) -> DrillFuelBarHudElement.preview(graphics, ConfigManager.get()))
                .build());
    }

    /** The config block the spec accessors receive. */
    private static DrillFuelBarConfig cfg(Object ignored) {
        return ConfigManager.get().drillFuelBarBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(DrillFuelBarHudElement::register);
        runtime.onInit(DrillFuelTracker::init);
    }
}
