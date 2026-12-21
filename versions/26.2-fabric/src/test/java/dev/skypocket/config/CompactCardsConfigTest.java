package dev.skypocket.config;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class CompactCardsConfigTest {
    @Test void legacyConfigurationAndBothLayoutPreferencesRoundTrip() {
        Gson gson = new Gson();
        ModConfig config = ConfigJson.read(gson, new StringReader("{}"));
        assertFalse(config.clickGuiCompactCards);
        for (boolean compact : new boolean[]{true, false}) {
            config.clickGuiCompactCards = compact;
            config.sanitize();
            config = ConfigJson.read(gson, new StringReader(gson.toJson(config)));
            assertEquals(compact, config.clickGuiCompactCards);
        }
    }
}
