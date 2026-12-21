package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.render.world.BlockOutlineRenderer;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.util.ColorUtil;

import java.util.List;

/** Draws an outline around the block being looked at, optionally tinting its faces. */
public final class BlockOutlineFeature implements FeatureModule {

    @Override
    public String id() {
        return "block_outline";
    }

    @Override
    public String name() {
        return "方块描边";
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().blockOutlineBlock.blockOutlineEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().blockOutlineBlock.blockOutlineEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("外观", "调整描边颜色、厚度与方块面填充"),
                // Colours are stored as four separate channels, so the setting reads them via the
                // getter and writes them back channel by channel. `true` marks it as supporting alpha.
                new ColorSetting("描边颜色", cfg::getBlockOutlineColorARGB, v -> {
                    cfg.blockOutlineBlock.blockOutlineRed = ColorUtil.red(v);
                    cfg.blockOutlineBlock.blockOutlineGreen = ColorUtil.green(v);
            cfg.blockOutlineBlock.blockOutlineBlue = ColorUtil.blue(v);
            cfg.blockOutlineBlock.blockOutlineAlpha = ColorUtil.alpha(v);
        }),
                new SliderSetting("描边厚度", 0.5, 6.0,
                        () -> cfg.blockOutlineBlock.blockOutlineThickness,
                        v -> cfg.blockOutlineBlock.blockOutlineThickness = (float) v, "%.2f", 0.1),
                new BooleanSetting("方块面调色",
                        () -> cfg.blockOutlineBlock.blockOutlineFaceTint, v -> cfg.blockOutlineBlock.blockOutlineFaceTint = v),
                new ColorSetting("面颜色", cfg::getBlockOutlineFaceColorARGB, v -> {
                    cfg.blockOutlineBlock.blockOutlineFaceRed = ColorUtil.red(v);
                    cfg.blockOutlineBlock.blockOutlineFaceGreen = ColorUtil.green(v);
            cfg.blockOutlineBlock.blockOutlineFaceBlue = ColorUtil.blue(v);
            cfg.blockOutlineBlock.blockOutlineFaceAlpha = ColorUtil.alpha(v);
        }));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(BlockOutlineRenderer::init);
    }
}
