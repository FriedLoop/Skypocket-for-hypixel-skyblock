package dev.skypocket.config;

import com.google.gson.Gson;
import dev.skypocket.config.feature.PostProcessConfig;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigSectionsTest {

    @Test
    void everySanitizingBlockImplementsConfigSection() throws Exception {
        int sanitizing = 0;
        for (Field field : ModConfig.class.getFields()) {
            if (!field.getType().getName().startsWith("dev.skypocket.config.feature.")) {
                continue;
            }
            boolean hasSanitize = Arrays.stream(field.getType().getDeclaredMethods())
                    .anyMatch(ConfigSectionsTest::isSanitize);
            if (hasSanitize) {
                assertTrue(ConfigSection.class.isAssignableFrom(field.getType()),
                        field.getType().getSimpleName() + " declares sanitize() but is not a ConfigSection");
                sanitizing++;
            }
        }
        assertTrue(sanitizing >= 27, "expected all 27 sanitizing blocks, found " + sanitizing);
    }

    @Test
    void rootSanitizeWalksNestedSections() {
        ModConfig config = new ModConfig();
        config.drillFuelBarBlock.drillFuelBarWidth = 10;
        config.drillFuelBarBlock.drillFuelBarHeight = 99;
        config.sanitize();
        assertEquals(40, config.drillFuelBarBlock.drillFuelBarWidth);
        assertEquals(20, config.drillFuelBarBlock.drillFuelBarHeight);
    }

    @Test
    void postProcessPresetsAreOwnedByConfig() {
        ModConfig config = new ModConfig();
        config.postProcessBlock.antialiasingStrength = "bogus";
        config.postProcessBlock.colorGradePreset = "bogus";
        config.sanitize();
        assertEquals(PostProcessConfig.AA_STANDARD, config.postProcessBlock.antialiasingStrength);
        assertEquals(PostProcessConfig.GRADE_CUSTOM, config.postProcessBlock.colorGradePreset);
        assertTrue(PostProcessConfig.AA_PRESETS.contains(PostProcessConfig.AA_STANDARD));
        assertTrue(PostProcessConfig.GRADE_PRESETS.contains(PostProcessConfig.GRADE_CUSTOM));
    }

    @Test
    void nestedJsonShapeIsPreserved() {
        ModConfig before = new ModConfig();
        before.drillFuelBarBlock.drillFuelBarWidth = 222;
        Gson gson = new Gson();
        String json = gson.toJson(before);
        assertTrue(json.contains("\"drillFuelBarBlock\""), "nested field name must stay stable");
        ModConfig after = gson.fromJson(json, ModConfig.class);
        assertEquals(222, after.drillFuelBarBlock.drillFuelBarWidth);
    }

    private static boolean isSanitize(Method method) {
        return method.getName().equals("sanitize") && method.getParameterCount() == 0;
    }
}
