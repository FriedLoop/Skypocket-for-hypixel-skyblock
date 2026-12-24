package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;

/** Disables the camera shake applied when the player takes damage. */
public final class NoHurtCameraFeature implements FeatureModule {

    @Override
    public String id() {
        return "no_hurt_camera";
    }

    @Override
    public String name() {
        return "受伤镜头不抖动";
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().noHurtCameraBlock.noHurtCameraEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().noHurtCameraBlock.noHurtCameraEnabled = value;
    }
}
