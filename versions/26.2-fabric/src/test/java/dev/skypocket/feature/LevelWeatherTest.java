package dev.skypocket.feature;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.feature.WeatherChangerConfig;
import dev.skypocket.mixin.LevelWeatherMixin;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Exercise the handlers without launching Minecraft or weaving a Level. */
class LevelWeatherTest {
    private static final class Weather extends LevelWeatherMixin {
        boolean client;

        Weather(boolean client) {
            this.client = client;
            oRainLevel = 0.5f;
            rainLevel = 1f;
            oThunderLevel = 0f;
            thunderLevel = 1f;
        }

        @Override public boolean isClientSide() { return client; }

        float intensity(String name, float value) throws ReflectiveOperationException {
            var method = LevelWeatherMixin.class.getDeclaredMethod(name, float.class);
            method.setAccessible(true);
            return (float) method.invoke(this, value);
        }

        float query(String name, float delta, float fallback) throws ReflectiveOperationException {
            var method = LevelWeatherMixin.class.getDeclaredMethod(name, Level.class, float.class, Operation.class);
            method.setAccessible(true);
            Operation<Float> original = args -> fallback;
            return (float) method.invoke(this, null, delta, original);
        }
    }

    @Test void clearOnlyOverridesClientIntensityAndLeavesRealStormChecksIntact() throws Exception {
        var config = ConfigManager.get();
        var saved = config.weatherChangerBlock;
        try {
            var weather = config.weatherChangerBlock = new WeatherChangerConfig();
            weather.enabled = true;
            var client = new Weather(true);
            assertEquals(0f, client.intensity("sky$clientRain", 1f));
            assertEquals(0f, client.intensity("sky$clientThunder", 1f));
            assertEquals(1f, client.query("sky$realRain", 1f, 0f));
            assertEquals(1f, client.query("sky$realThunder", 1f, 0f));
            assertEquals(0.375f, client.query("sky$realThunder", 0.5f, 0f));

            assertUnchanged(new Weather(false));
            weather.weather = WeatherChangerConfig.THUNDER;
            assertEquals(1f, client.intensity("sky$clientThunder", 0f));
            assertEquals(0f, client.query("sky$realThunder", 0f, 1f));
            assertUnchanged(new Weather(false));
            weather.enabled = false;
            assertUnchanged(client);
        } finally {
            config.weatherChangerBlock = saved;
        }
    }

    private static void assertUnchanged(Weather level) throws ReflectiveOperationException {
        assertEquals(0.4f, level.intensity("sky$clientRain", 0.4f));
        assertEquals(0.2f, level.intensity("sky$clientThunder", 0.2f));
        assertEquals(0.4f, level.query("sky$realRain", 1f, 0.4f));
        assertEquals(0.2f, level.query("sky$realThunder", 1f, 0.2f));
    }
}
