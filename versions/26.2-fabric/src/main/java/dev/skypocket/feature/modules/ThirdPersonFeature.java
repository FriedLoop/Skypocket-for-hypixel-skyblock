package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;

/** Third-person camera can see through blocks. */
public final class ThirdPersonFeature implements FeatureModule {

    @Override
    public String id() {
        return "third_person";
    }

    @Override
    public String name() {
        return "第三人称穿墙";
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().thirdPersonBlock.thirdPersonThroughWalls;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().thirdPersonBlock.thirdPersonThroughWalls = value;
    }
}
