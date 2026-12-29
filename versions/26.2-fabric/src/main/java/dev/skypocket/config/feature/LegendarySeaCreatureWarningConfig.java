package dev.skypocket.config.feature;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.ConfigSection;
import dev.skypocket.config.SoundDefaults;
import dev.skypocket.util.ColorUtil;

public final class LegendarySeaCreatureWarningConfig implements ConfigSection {
    private static final float VOLUME = .5f, PITCH = 1f;

    public boolean legendarySeaCreatureWarning = false;
    public int legendaryWarningColor = -50116;
    public int legendaryWarningDurationMs = 4000;
    public boolean warningSoundEnabled = true;
    public AlertSoundConfig warningAudio = new AlertSoundConfig(SoundDefaults.SEA_CREATURE, VOLUME, PITCH);

    @Override public void sanitize() {
        legendaryWarningDurationMs = ColorUtil.clamp(legendaryWarningDurationMs, 500, 10_000);
        warningAudio = AlertSoundConfig.repair(warningAudio, SoundDefaults.SEA_CREATURE, VOLUME, PITCH);
    }
}
