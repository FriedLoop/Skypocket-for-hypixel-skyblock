package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

/** Client clock override. The level game time keeps advancing. */
public final class TimeChangerConfig implements ConfigSection {
    public static final int CUSTOM = 6;
    public boolean enabled = false;
    public int preset = 1;
    public int ticks = 1000;

    public long clientTicks(long original) {
        return enabled ? visualTicks() : original;
    }

    public int visualTicks() {
        return switch (preset) {
            case 0 -> 0;
            case 2 -> 6000;
            case 3 -> 12000;
            case 4 -> 13000;
            case 5 -> 18000;
            case CUSTOM -> ticks;
            default -> 1000;
        };
    }

    @Override public void sanitize() {
        if (preset < 0 || preset > CUSTOM) preset = 1;
        ticks = Math.clamp(ticks, 0, 23999);
    }
}
