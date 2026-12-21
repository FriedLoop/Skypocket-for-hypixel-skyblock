package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.ModuleAdapter;
import dev.skypocket.feature.modules.ClockFeature;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.ReflectionSupport;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ModuleTitleTest {
    @Test void englishModuleTitlesCapitalizeMajorWordsAndRemainSearchable() throws Exception {
        var types = ReflectionSupport.findAllClassesInPackage(ClockFeature.class.getPackageName(),
                FeatureModule.class::isAssignableFrom, name -> name.endsWith("Feature"));
        assertTrue(types.contains(ClockFeature.class));
        var minor = Set.of("a", "an", "the", "and", "but", "or", "nor", "as", "at", "by", "for",
                "in", "of", "on", "to", "up", "via");
        String previous = ConfigManager.get().language;
        try {
            ConfigManager.get().language = "en_us";
            for (Class<?> type : types) {
                var module = ModuleAdapter.adapt((FeatureModule) type.getDeclaredConstructor().newInstance());
                String title = module.name();
                assertFalse(title.isBlank(), module.id());
                assertFalse(title.matches(".*[一-龥].*"), module.id());
                String[] words = title.split("[ /-]+");
                for (int i = 0; i < words.length; i++) {
                    if (i > 0 && i < words.length - 1 && minor.contains(words[i])) continue;
                    assertFalse(Character.isLowerCase(words[i].codePointAt(0)), title);
                }
                assertEquals(List.of(module), SearchResult.matchingFeatures(List.of(module),
                        title.toLowerCase(Locale.ROOT)), title);
            }
        } finally {
            ConfigManager.get().language = previous;
        }
    }
}
