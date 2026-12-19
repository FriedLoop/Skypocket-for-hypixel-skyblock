package dev.skypocket.render.world;

import dev.skypocket.config.feature.SlayerNametagConfig;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper.Shield;
import dev.skypocket.skyblock.slayer.SlayerNametagTracker.Entry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlayerNametagRendererTest {
    @Test
    void redrawKeepsShieldAndTimerOnOneLine() {
        assertEquals("ASHEN ♨8 4:19", timer(new Shield("ASHEN", 8), 259));
        assertEquals("IMMUNE 4:11", timer(new Shield(null, 0), 251));
        assertEquals("4:10", timer(null, 250));
    }

    private static String timer(Shield shield, float seconds) {
        var entry = new Entry(null, "Inferno Demonlord", 3, null, false, 0, 0, 0, 1,
                seconds, Float.NaN, Float.NaN, Float.NaN, (char) 0, shield, null);
        return SlayerNametagRenderer.timerComponent(entry, new SlayerNametagConfig()).getString();
    }
}
