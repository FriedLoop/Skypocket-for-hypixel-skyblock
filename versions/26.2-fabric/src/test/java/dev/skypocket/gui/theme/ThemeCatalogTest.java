package dev.skypocket.gui.theme;

import com.google.gson.JsonObject;
import dev.skypocket.config.ModConfig;
import dev.skypocket.util.GuiMetrics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThemeCatalogTest {
    @TempDir Path folder;

    @Test void freshInstallUsesReadOnlyDarkWithoutSeedingFiles() {
        var absent = folder.resolve("themes");
        assertEquals(List.of(ModConfig.DARK_THEME, ModConfig.LIGHT_THEME), ThemeStore.names(absent));
        assertFalse(Files.exists(absent));
        assertEquals(ModConfig.DARK_THEME, new ModConfig().clickGuiTheme);
        assertEquals(ModConfig.LIGHT_THEME, ThemeStore.resolve("Light", ThemeStore.names(absent)));
        var original = GuiTheme.current();
        var metrics = GuiMetrics.current();
        try {
            for (String id : ThemeStore.names(absent)) {
                ThemeStore.apply(id);
                assertSame(id.equals(ModConfig.DARK_THEME) ? GuiTheme.DARK : GuiTheme.LIGHT, GuiTheme.current());
                assertEquals(GuiMetrics.DEFAULT, GuiMetrics.current());
                assertFalse(ThemeStore.save(id));
                assertFalse(ThemeStore.create(id));
                assertFalse(ThemeStore.delete(id));
            }
        } finally {
            ThemeStore.apply(original, metrics);
        }
    }

    @Test void legacyFilesRemainSeparateFromBuiltInsAndCopiesNeverReplaceThem() throws IOException {
        var root = new JsonObject();
        root.add("colors", ThemeStore.toJson(ThemeStore.withColor(GuiTheme.LIGHT, "window", 0xFF123456)));
        root.add("metrics", ThemeStore.toJson(new GuiMetrics(3, 4)));
        for (String id : List.of("Dark", "Light", "dark.blue", "Mine")) {
            assertTrue(ThemeStore.write(folder, id, root, true));
        }
        var names = ThemeStore.names(folder);
        assertEquals(List.of(ModConfig.DARK_THEME, ModConfig.LIGHT_THEME, "Dark", "Light", "Mine", "dark.blue"), names);
        assertEquals("Dark", ThemeStore.resolve("dark", names));
        for (String id : names.subList(2, names.size())) {
            assertEquals(id, ThemeStore.resolve(id, names));
            var data = ThemeStore.read(folder, id);
            assertEquals(0xFF123456, ThemeStore.palette(id, data).window());
            assertEquals(new GuiMetrics(3, 4), ThemeStore.metrics(data, GuiMetrics.DEFAULT));
            var file = folder.resolve(id + ".json");
            byte[] before = Files.readAllBytes(file);
            assertFalse(ThemeStore.write(folder, id, new JsonObject(), true));
            assertArrayEquals(before, Files.readAllBytes(file));
        }
        assertSame(GuiTheme.DARK, ThemeStore.palette(ModConfig.DARK_THEME, root));
        assertSame(GuiTheme.LIGHT, ThemeStore.palette(ModConfig.LIGHT_THEME, root));
        assertTrue(ThemeStore.write(folder, "Dark-copy", root, true));
        assertTrue(ThemeStore.write(folder, "Dark-copy", new JsonObject(), false));
        assertEquals(new JsonObject(), ThemeStore.read(folder, "Dark-copy"));
    }
}
