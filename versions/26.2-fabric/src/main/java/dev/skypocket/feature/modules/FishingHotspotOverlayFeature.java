package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.render.world.HotspotOverlayRenderer;

import dev.skypocket.skyblock.fishing.HotspotTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.DropdownSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.config.HotspotOverlayStyle;
import dev.skypocket.skyblock.fishing.HotspotType;

import java.util.ArrayList;
import java.util.List;

/** Draws a cylinder or box over fishing hotspots, colour-coded by the attribute they grant. SkyBlock-only. */
public final class FishingHotspotOverlayFeature implements FeatureModule {

    @Override
    public String id() {
        return "fishing_hotspot_overlay";
    }

    @Override
    public String name() {
        return "钓鱼热点覆盖层";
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
        return ConfigManager.get().fishingHotspotOverlayBlock.hotspotOverlayEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().fishingHotspotOverlayBlock.hotspotOverlayEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        List<Setting> settings = new ArrayList<>();
        settings.add(new Header("显示", "调整热点样式、颜色、高度、线宽与显示距离"));
        // The screen works in labels; the config holds ids. Translating at this boundary keeps the
        // stored value independent of the wording, which is the point of having ids at all.
        settings.add(new DropdownSetting("样式", HotspotOverlayStyle::labels,
                () -> HotspotOverlayStyle.labelOf(cfg.fishingHotspotOverlayBlock.hotspotOverlayStyle),
                v -> cfg.fishingHotspotOverlayBlock.hotspotOverlayStyle = HotspotOverlayStyle.byId(v).id()));
        // One colour per hotspot type, generated from the enum: adding a type adds its setting.
        // `label` is a public field on HotspotType, not a method.
        for (HotspotType t : HotspotType.values()) {
            settings.add(new ColorSetting(t.label,
                    () -> t.color(cfg), v -> t.setColor(cfg, v)));
        }
        settings.add(new ColorSetting("未知类型",
                () -> cfg.fishingHotspotOverlayBlock.hotspotOverlayColor, v -> cfg.fishingHotspotOverlayBlock.hotspotOverlayColor = v));
        // Height only applies to the cylinder style; the box style draws a flat outline.
        settings.add(new SliderSetting("高度", 0.25, 256.0,
                        () -> cfg.fishingHotspotOverlayBlock.hotspotOverlayHeight,
                        v -> cfg.fishingHotspotOverlayBlock.hotspotOverlayHeight = (float) v, "%.2f", 0.05)
                .visibleWhen(() -> HotspotOverlayStyle.byId(cfg.fishingHotspotOverlayBlock.hotspotOverlayStyle).isCylinder()));
        settings.add(new SliderSetting("线宽", 0.5, 4.0,
                () -> cfg.fishingHotspotOverlayBlock.hotspotOverlayLineWidth,
                v -> cfg.fishingHotspotOverlayBlock.hotspotOverlayLineWidth = (float) v, "%.1f", 0.5));
        settings.add(new SliderSetting("显示距离", 8.0, 256.0,
                () -> cfg.fishingHotspotOverlayBlock.hotspotOverlayRange,
                v -> cfg.fishingHotspotOverlayBlock.hotspotOverlayRange = (float) v, "%.0f", 1.0));
        return settings;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(HotspotTracker::init);
        runtime.onTick(HotspotTracker::tick);
        runtime.onInit(HotspotOverlayRenderer::init);
    }
}
