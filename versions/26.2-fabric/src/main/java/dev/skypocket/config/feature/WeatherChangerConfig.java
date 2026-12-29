package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

public final class WeatherChangerConfig implements ConfigSection {
    public static final int CLEAR = 0, RAIN = 1, THUNDER = 2;
    public boolean enabled = false;
    public int weather = CLEAR;

    public float rain(float original) {
        return enabled ? (weather == CLEAR ? 0f : 1f) : original;
    }

    public float thunder(float original) {
        return enabled ? (weather == THUNDER ? 1f : 0f) : original;
    }

    @Override public void sanitize() {
        if (weather < CLEAR || weather > THUNDER) weather = CLEAR;
    }
}
