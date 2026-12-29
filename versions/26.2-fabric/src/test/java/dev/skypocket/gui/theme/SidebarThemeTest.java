package dev.skypocket.gui.theme;

import com.google.gson.JsonObject;
import dev.skypocket.util.GuiMetrics;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SidebarThemeTest {
    @Test void popupDefaultsAndLegacySurfaceMigration() {
        assertEquals(0xFF333333, GuiTheme.DARK.popup());
        assertEquals(0xFFF5F5F5, GuiTheme.LIGHT.popup());
        assertTrue(ThemeStore.colorNames().contains("popup"));
        var root = new JsonObject();
        for (var base : new GuiTheme[]{GuiTheme.DARK, GuiTheme.LIGHT}) {
            var colors = ThemeStore.toJson(base);
            colors.remove("popup");
            root.add("colors", colors);
            assertEquals(base, ThemeStore.colors(root, base, true));
            assertEquals(base.surface(), ThemeStore.colors(root, base).popup());
            colors.addProperty("surface", "#80345678");
            assertEquals(0x80345678, ThemeStore.colors(root, base, true).popup());
            colors.remove("surface");
            colors.addProperty("card", "#80345678");
            var legacy = ThemeStore.colors(root, base);
            assertEquals(0x80345678, legacy.popup());
            var edited = ThemeStore.withColor(legacy, "popup", 0xAB112233);
            root.add("colors", ThemeStore.toJson(edited));
            assertEquals(edited, ThemeStore.colors(root, base));
            assertEquals(0x80345678, edited.surface());
        }
    }

    @Test void oldThemesKeepTheirSidebarAndNewThemesRoundTrip() {
        JsonObject root = new JsonObject();
        JsonObject colors = new JsonObject();
        root.add("colors", colors);
        colors.addProperty("chrome", "#FF123456");
        var old = ThemeStore.colors(root, GuiTheme.DARK);
        assertEquals(0xFF123456, old.sidebar());
        colors.addProperty("sidebarRgb", "#FF456789");
        assertEquals(0xFF456789, ThemeStore.colors(root, GuiTheme.LIGHT).sidebar());
        var custom = ThemeStore.withColor(old, "sidebar", 0xFF987654);
        root.add("colors", ThemeStore.toJson(custom));
        assertEquals(custom, ThemeStore.colors(root, GuiTheme.LIGHT));
        assertEquals(old.chrome(), custom.chrome());
        assertEquals(0xFF987654, custom.sidebar());
    }

    @Test void legacyTabBarAndSidebarKeepSeparateColors() {
        var root = new JsonObject();
        var colors = new JsonObject();
        root.add("colors", colors);
        colors.addProperty("tabBarRgb", "#FF112233");
        colors.addProperty("sidebarRgb", "#FF778899");
        var theme = ThemeStore.colors(root, GuiTheme.DARK);
        assertEquals(0xFF112233, theme.chrome());
        assertEquals(0xFF778899, theme.sidebar());
        assertTrue(ThemeStore.colorNames().contains("sidebar"));
    }

    @Test void legacyThemeInheritsFunctionalTintAndCustomColorRoundTrips() {
        var root = new JsonObject();
        for (var base : new GuiTheme[]{GuiTheme.DARK, GuiTheme.LIGHT}) {
            var colors = ThemeStore.toJson(base);
            colors.remove("functionalTag");
            root.add("colors", colors);
            assertEquals(base, ThemeStore.colors(root, base));
            var changed = ThemeStore.withColor(base, "functionalTag", 0xFF123456);
            root.add("colors", ThemeStore.toJson(changed));
            assertEquals(changed, ThemeStore.colors(root, base));
        }
    }

    @Test void builtInThemesUseDistinctChromeAndSidebarDefaults() {
        assertEquals(0xFF0B0B0B, GuiTheme.DARK.chrome());
        assertEquals(0xFF141414, GuiTheme.DARK.sidebar());
        assertEquals(0xFFD8D8D8, GuiTheme.LIGHT.chrome());
        assertEquals(0xFFF5F5F5, GuiTheme.LIGHT.sidebar());
    }

    @Test void sidebarAndChromeCanChangeIndependently() {
        var saved = GuiTheme.current();
        try {
            for (var base : new GuiTheme[]{GuiTheme.DARK, GuiTheme.LIGHT}) {
                GuiTheme.use(ThemeStore.withColor(base, "sidebar", 0xFF445566));
                int divider = ClickGuiStyle.sidebarDividerRgb();
                assertEquals(0x445566, ClickGuiStyle.sidebarRgb());
                assertEquals(base.chrome() & 0xFFFFFF, ClickGuiStyle.tabBarRgb());
                GuiTheme.use(ThemeStore.withColor(GuiTheme.current(), "chrome", 0xFF223344));
                assertEquals(0x445566, ClickGuiStyle.sidebarRgb());
                assertEquals(divider, ClickGuiStyle.sidebarDividerRgb());
                assertEquals(0x223344, ClickGuiStyle.tabBarRgb());
            }
        } finally {
            GuiTheme.use(saved);
        }
    }

    @Test void legacyHoverAndBothMetricsSurviveThemeEditing() {
        var root = new JsonObject();
        var colors = new JsonObject();
        colors.addProperty("accentHover", "#FF761A8B");
        root.add("colors", colors);
        var loaded = ThemeStore.colors(root, GuiTheme.LIGHT);
        assertEquals(0xFF761A8B, loaded.primaryHover());
        assertEquals(GuiTheme.LIGHT.fieldInner(), loaded.fieldInner());
        var edited = ThemeStore.withColor(loaded, "fieldInner", 0x80789123);
        var metrics = new GuiMetrics(13, 2);
        root.add("colors", ThemeStore.toJson(edited));
        root.add("metrics", ThemeStore.toJson(metrics));
        assertEquals(17, root.getAsJsonObject("colors").size());
        assertEquals(2, root.getAsJsonObject("metrics").size());
        assertEquals(edited, ThemeStore.colors(root, GuiTheme.DARK));
        assertEquals(metrics, ThemeStore.metrics(root, GuiMetrics.DEFAULT));
    }
}
