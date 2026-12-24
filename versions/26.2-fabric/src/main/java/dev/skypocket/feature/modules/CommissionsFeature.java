package dev.skypocket.feature.modules;

import dev.skypocket.skyblock.mining.CommissionTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.CommissionsConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.CommissionHudElement;
import dev.skypocket.hud.HudSpec;

import java.util.ArrayList;
import java.util.List;

/** Lists the player's mining commissions, with sorting and colours. SkyBlock-only. */
public final class CommissionsFeature implements FeatureModule {

    @Override
    public String id() {
        return "commissions";
    }

    @Override
    public String name() {
        return "挖矿委托";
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
        return ConfigManager.get().commissionsBlock.commissionsEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().commissionsBlock.commissionsEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        List<Setting> settings = new ArrayList<>();
        settings.add(new Header("显示", "调整委托列表的排序、缩放与颜色"));
        settings.add(new BooleanSetting("隐藏已完成的委托",
                () -> cfg.commissionsBlock.commissionsHideDone, v -> cfg.commissionsBlock.commissionsHideDone = v));
        settings.add(new BooleanSetting("未完成的置顶",
                () -> cfg.commissionsBlock.commissionsPendingFirst, v -> cfg.commissionsBlock.commissionsPendingFirst = v));
        settings.add(new SliderSetting("缩放", 0.25, 6.0,
                () -> cfg.commissionsBlock.commissionsScale, v -> cfg.commissionsBlock.commissionsScale = (float) v,
                "%.2f", ModConfig.SCALE_GRID));
        settings.add(new ColorSetting("标题颜色",
                () -> cfg.commissionsBlock.commissionsHeaderColor, v -> cfg.commissionsBlock.commissionsHeaderColor = v));
        settings.add(new ColorSetting("未完成颜色",
                () -> cfg.commissionsBlock.commissionsStartColor, v -> cfg.commissionsBlock.commissionsStartColor = v));
        settings.add(new ColorSetting("完成颜色",
                () -> cfg.commissionsBlock.commissionsDoneColor, v -> cfg.commissionsBlock.commissionsDoneColor = v));
        return settings;
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("挖矿委托")
                .moduleId(id())
                .target("COMMISSION")
                .lines(CommissionHudElement::previewLines)
                .preview((g, c) -> CommissionHudElement.preview(g, (ModConfig) c))
                .x(c -> cfg(c).commissionsX, (c, v) -> cfg(c).commissionsX = v)
                .y(c -> cfg(c).commissionsY, (c, v) -> cfg(c).commissionsY = v)
                .scale(c -> cfg(c).commissionsScale, (c, v) -> cfg(c).commissionsScale = (float) v)
                .defaults(10, 120)
                .lineHeight(c -> CommissionHudElement.lineHeight((ModConfig) c))
                .visibleWhen(c -> cfg(c).commissionsEnabled)
                .build());
    }

    /** The config object the spec accessors receive. */
    private static CommissionsConfig cfg(Object ignored) {
        return ConfigManager.get().commissionsBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(CommissionHudElement::register);
        runtime.onInit(CommissionTracker::init);
        runtime.onTick(CommissionTracker::tick);
    }
}
