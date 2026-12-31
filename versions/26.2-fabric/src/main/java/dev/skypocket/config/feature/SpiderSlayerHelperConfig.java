package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

public final class SpiderSlayerHelperConfig implements ConfigSection {
    public boolean enabled;
    public boolean highlight = true;
    public int color = 0xffffd54f;
    public boolean fill, throughWalls;
    public boolean radar = true, bossRadar = true, eggRadar;

    public boolean needsEggs() {
        return enabled && (highlight || (radar && eggRadar));
    }

    public boolean active() {
        return needsEggs() || (enabled && radar && bossRadar);
    }

    @Override public void sanitize() {
        // All ARGB values are valid.
    }
}
