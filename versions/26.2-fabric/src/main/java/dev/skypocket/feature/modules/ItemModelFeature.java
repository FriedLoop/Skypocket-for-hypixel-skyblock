package dev.skypocket.feature.modules;

import dev.skypocket.render.world.SwingSpeedAnimator;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

/** Resizes and repositions the first-person hand item. */
public final class ItemModelFeature implements FeatureModule {

    @Override
    public String id() {
        return "item_model";
    }

    @Override
    public String name() {
        return "物品模型";
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().itemModelBlock.itemModelEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().itemModelBlock.itemModelEnabled = value;
    }

    @Override
    public List<Setting> settings() {
        ModConfig cfg = ConfigManager.get();
        return List.of(
                new Header("外观", "调整手持物品的大小"),
                new SliderSetting("物品大小", 0.1, 4.0,
                        () -> cfg.itemModelBlock.itemModelScale,
                        v -> cfg.itemModelBlock.itemModelScale = (float) v, "%.2f", ModConfig.SCALE_GRID),

                new Header("动作", "控制挥动、切换和挥砍速度"),
                new BooleanSetting("禁用挥动动画",
                        () -> cfg.itemModelBlock.itemModelDisableSwing, v -> cfg.itemModelBlock.itemModelDisableSwing = v),
                new BooleanSetting("禁用切换动画",
                        () -> cfg.itemModelBlock.itemModelDisableReequip, v -> cfg.itemModelBlock.itemModelDisableReequip = v),
                // Swing speed is an int percentage: 0 means the vanilla speed is used untouched.
                new SliderSetting("挥砍速度", 0.0, 200.0,
                        () -> cfg.itemModelBlock.swingSpeed,
                        v -> cfg.itemModelBlock.swingSpeed = (int) Math.round(v), "%.0f%%", 1),
                new BooleanSetting("忽略急迫等效果",
                        () -> cfg.itemModelBlock.swingIgnoreHaste, v -> cfg.itemModelBlock.swingIgnoreHaste = v),

                new Header("位置与旋转", "调整第一人称手部的偏移与旋转"),
                // Offsets are block units, hence the three-decimal readout and 0.01 step.
                new SliderSetting("位置 X", -1.0, 1.0,
                        () -> cfg.itemModelBlock.itemModelOffsetX,
                        v -> cfg.itemModelBlock.itemModelOffsetX = (float) v, "%.3f", 0.01),
                new SliderSetting("位置 Y", -1.0, 1.0,
                        () -> cfg.itemModelBlock.itemModelOffsetY,
                        v -> cfg.itemModelBlock.itemModelOffsetY = (float) v, "%.3f", 0.01),
                new SliderSetting("位置 Z", -1.0, 1.0,
                        () -> cfg.itemModelBlock.itemModelOffsetZ,
                        v -> cfg.itemModelBlock.itemModelOffsetZ = (float) v, "%.3f", 0.01),
                new SliderSetting("旋转 X", -180.0, 180.0,
                        () -> cfg.itemModelBlock.itemModelRotateX,
                        v -> cfg.itemModelBlock.itemModelRotateX = (float) v, "%.0f", 1),
                new SliderSetting("旋转 Y", -180.0, 180.0,
                        () -> cfg.itemModelBlock.itemModelRotateY,
                        v -> cfg.itemModelBlock.itemModelRotateY = (float) v, "%.0f", 1),
                new SliderSetting("旋转 Z", -180.0, 180.0,
                        () -> cfg.itemModelBlock.itemModelRotateZ,
                        v -> cfg.itemModelBlock.itemModelRotateZ = (float) v, "%.0f", 1));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onTick(SwingSpeedAnimator::tick);
    }
}
