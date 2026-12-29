package dev.skypocket.hud;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.feature.LegendarySeaCreatureWarningConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static dev.skypocket.hud.LegendarySeaCreatureWarningHudElement.*;
import static org.junit.jupiter.api.Assertions.*;

class LegendarySeaCreatureWarningTest {
    private final LegendarySeaCreatureWarningConfig cfg = new LegendarySeaCreatureWarningConfig();
    private final ArrayList<AlertSoundConfig> played = new ArrayList<>();
    private static final String LEGENDARY = "The Water Hydra has come to test your strength.";
    private static final String MYTHIC = "You hear a massive rumble as Thunder emerges.";

    @Test void onlyActiveSkyBlockNonOverlayMessagesReachMatcher() {
        assertFalse(accepts(cfg, false, () -> true));
        cfg.legendarySeaCreatureWarning = true;
        assertFalse(accepts(cfg, true, () -> true));
        assertFalse(accepts(cfg, false, () -> false));
        assertTrue(accepts(cfg, false, () -> true));
    }

    @Test void exactLegendaryAndMythicMessagesPlayOnceAndRefreshDeadline() {
        cfg.warningAudio.sound = "提醒.mp3";
        warn(cfg, LEGENDARY, 0, played::add);
        warn(cfg, MYTHIC, 1000, played::add);
        warn(cfg, MYTHIC + " ", 2000, played::add);
        assertEquals(2, played.size());
        assertSame(cfg.warningAudio, played.getFirst());
        assertTrue(visible(4999));
        assertFalse(visible(5000));
    }

    @Test void disabledOrMutedAudioDoesNotSuppressVisualWarning() {
        cfg.warningSoundEnabled = false;
        warn(cfg, LEGENDARY, 0, played::add);
        assertTrue(visible(3999));
        assertFalse(visible(4000));
        cfg.warningSoundEnabled = true;
        cfg.warningAudio.volume = 0;
        warn(cfg, MYTHIC, 5000, played::add);
        assertTrue(visible(8999));
        assertFalse(visible(9000));
        assertTrue(played.isEmpty());
    }
}
