package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.skyblock.ItemPickupTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.ItemPickupLogConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.ItemPickupLogHudElement;

import java.util.List;

/** Lists items picked up or lost recently, with counts. SkyBlock-only. */
public final class ItemPickupLogFeature implements FeatureModule {

    @Override
    public String id() {
        return "item_pickup_log";
    }

    @Override
    public String name() {
        return "物品拾取记录";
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
        return ConfigManager.get().itemPickupLogBlock.pickupLogEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().itemPickupLogBlock.pickupLogEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("显示", "显示最近拾取或失去的物品及数量"),
                new SliderSetting("显示时长", 1, 15,
                        () -> cfg.itemPickupLogBlock.pickupLogDurationMs / 1000.0,
                        v -> cfg.itemPickupLogBlock.pickupLogDurationMs = (int) Math.round(v * 1000),
                        "%.0fs", 1));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("物品拾取记录")
                .moduleId(id())
                .target("ITEM_PICKUP_LOG")
                .lines(ItemPickupLogHudElement::previewLines)
                .x(c -> cfg(c).pickupLogX, (c, v) -> cfg(c).pickupLogX = v)
                .y(c -> cfg(c).pickupLogY, (c, v) -> cfg(c).pickupLogY = v)
                .scale(c -> cfg(c).pickupLogScale, (c, v) -> cfg(c).pickupLogScale = (float) v)
                .defaults(10, 220)
                .visibleWhen(c -> cfg(c).pickupLogEnabled)
                // Neither dimension is derivable from the text: three columns per row (count, icon,
                // name) and a row pitch that has to fit a 16-unit icon.
                .bounds((c, ox, oy, lines, scale, out) ->
                        ItemPickupLogHudElement.measure(ConfigManager.get(), ox, oy, scale, out))
                .preview((graphics, c) -> ItemPickupLogHudElement.preview(graphics, ConfigManager.get()))
                .build());
    }

    /** The config object the spec accessors receive. */
    private static ItemPickupLogConfig cfg(Object ignored) {
        return ConfigManager.get().itemPickupLogBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(ItemPickupLogHudElement::register);
        runtime.onInit(ItemPickupTracker::init);
        runtime.onTick(ItemPickupTracker::tick);
    }
}
