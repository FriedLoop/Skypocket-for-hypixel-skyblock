package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;

import java.util.Set;

/** Outlines dropped items by rarity. */
public final class ItemGlowFeature implements FeatureModule {

    @Override
    public String id() {
        return "item_glow";
    }

    @Override
    public String name() {
        return "掉落物发光";
    }

    @Override
    public Set<FeatureTag> functionalTags() {
        return Set.of(FeatureTag.ESP);
    }

    @Override
    public Category category() {
        return Category.VISIBILITY;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().itemGlowBlock.itemGlowEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().itemGlowBlock.itemGlowEnabled = value;
    }
}
