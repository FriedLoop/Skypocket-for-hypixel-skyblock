package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.render.world.GrassHider;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.Header;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

/**
 * Hides grass and the plants that read as grass, with one switch per category.
 *
 * <p>The master switch is the module card's toggle and gates every category; the four settings rows
 * choose which categories it applies to. All of them default to off apart from {@code hideGrass}
 * itself, so enabling the feature on a fresh config hides grass and nothing else.
 *
 * <p>The rendering half lives in {@code BlockStateBaseMixin}, which reports the hidden blocks as
 * {@code RenderShape.INVISIBLE}; that is the one place both the vanilla and the Sodium chunk
 * compiler consult, which is why no renderer is hooked directly.
 *
 * <p>Deliberately not {@code skyBlockOnly}: it depends on nothing SkyBlock-specific, exactly like
 * {@code block_outline}.
 */
public final class HideGrassFeature implements FeatureModule {

    @Override
    public String id() {
        return "hide_grass";
    }

    @Override
    public String name() {
        return "隐藏草";
    }

    @Override
    public Category category() {
        return Category.VISIBILITY;
    }


    @Override
    public boolean isEnabled() {
        return ConfigManager.get().hideGrassBlock.enabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().hideGrassBlock.enabled = value;
    }

    /**
     * The categories to hide, as a flat list under one header.
     *
     * <p>Not {@code GroupSetting}s: a group exists to hold a switch plus its own parameters, and each
     * of these rows <i>is</i> the switch with nothing under it. Four groups with a single row each
     * would render as four nearly empty cards, which is exactly what the panel avoids.
     *
     * <p>Every row is unconditional: the master switch already gates all of them, so a
     * {@code visibleWhen} on the master would hide the category rows while they are being chosen.
     */
    @Override
    public List<Setting> buildSettings(ModConfig config) {
        var cfg = config.hideGrassBlock;
        return List.of(
                new Header("隐藏范围", "选择要跳过绘制的植物，只影响本地画面"),
                new BooleanSetting("草",
                        () -> cfg.hideGrass, v -> cfg.hideGrass = v),
                new BooleanSetting("蕨",
                        () -> cfg.hideFern, v -> cfg.hideFern = v),
                new BooleanSetting("干草",
                        () -> cfg.hideDryGrass, v -> cfg.hideDryGrass = v),
                new BooleanSetting("灌木",
                        () -> cfg.hideBushes, v -> cfg.hideBushes = v));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onTick(GrassHider::tick);
    }
}

