package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.*;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.PointerEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PhaseFourTest {
    private final String language = ConfigManager.get().language;
    private final int duration = ConfigManager.get().clickGuiAnimDuration;

    @AfterEach void restore() {
        ConfigManager.get().language = language;
        ConfigManager.get().clickGuiAnimDuration = duration;
        RecentFeatures.clear();
    }

    private static Feature module(String name, Setting... rows) {
        return new Module(name, name, Category.HUD, () -> true, ignored -> {}, List.of(rows));
    }

    private static Setting row(String name) {
        return new BooleanSetting(name, () -> false, ignored -> {});
    }

    @Test void ordinaryModulesAndNestedSettingsNeedNoSearchRegistration() {
        var target = row("准星颜色");
        var feature = module("Radar", new GroupSetting("Targets", List.of(
                new GroupSetting("Players", List.of(target, row("size"))),
                new GroupSetting("Mobs", List.of(row("distance"))))),
                new Header("ignored", "ignored"), new ActionSetting("ignored", "ignored", () -> {}),
                row("private").visibleWhen(() -> false));
        var features = List.of(feature);
        for (String lang : List.of("zh_cn", "en_us")) {
            ConfigManager.get().language = lang;
            for (String text : List.of("  RADAR  targets Players color  ", "颜色 players radar", "players 颜色 颜色")) {
                var hits = SearchResult.find(features, text);
                assertEquals(1, hits.size());
                assertSame(target, hits.getFirst().setting());
                assertEquals(List.of("Targets", "Players"), hits.getFirst().groups());
                assertEquals(1, PanelGeometry.countFeatures(Category.ALL, text, features));
                assertEquals(features, PanelGeometry.visibleFeatures(new PanelView(null, Category.HUD, text, features)));
            }
            for (String text : List.of("players distance", "size color", "radar private", "ignored")) {
                assertTrue(SearchResult.find(features, text).isEmpty());
                assertEquals(0, PanelGeometry.countFeatures(Category.HUD, text, features));
            }
            assertEquals(7, SearchResult.find(features, "radar").size());
            assertEquals(6, SearchResult.find(features, "targets").size());
        }
    }

    @Test void rankingIsStableDeduplicatedAndRecentKeepsItsOwnOrder() {
        Feature contains = module("my zoom");
        Feature prefix = module("zoom bar");
        Feature tie = module("zoom alt");
        Feature setting = module("tools", row("zoom"), row("zoom factor"));
        Feature exact = module("zoom");
        var features = List.of(contains, prefix, tie, setting, exact);
        var hits = new SearchResult.Index().update(features, "Zoom", 1);
        assertEquals(List.of(exact, setting, prefix, tie, contains), hits.matches());
        assertEquals(6, hits.hits().size());
        assertEquals(features, hits.update(features, "", 1).matches());
        RecentFeatures.record(exact.id());
        RecentFeatures.record(contains.id());
        assertEquals(List.of(contains, exact), PanelGeometry.visibleFeatures(
                new PanelView(null, Category.RECENT, "zoom", features)));
    }

    @Test void wholePhraseBeatsSplitTermsAndRenamingNeedsNoRegistryChange() {
        var old = module("alpha", row("beta"));
        var whole = module("beta alpha", row("alpha beta"));
        var hits = SearchResult.find(List.of(old, whole), "alpha beta");
        assertSame(whole.settings().getFirst(), hits.getFirst().setting());
        var renamed = module("alpha", row("gamma"));
        assertTrue(SearchResult.find(List.of(renamed), "alpha beta").isEmpty());
        assertSame(renamed.settings().getFirst(), SearchResult.find(List.of(renamed), "alpha gamma").getFirst().setting());
    }

    @Test void historyRestoresContextInBothDirectionsWithoutDuplicateEntries() {
        var nav = new PanelNavigator();
        nav.remember(Category.HUD, "display", 241);
        assertTrue(nav.navigate("module", id -> true));
        nav.remember(Category.HUD, "scale", 120);
        assertFalse(nav.navigate("module", id -> true));
        assertTrue(nav.navigate("panel", id -> true));
        nav.remember(Category.HUD, "", 312);
        assertEquals("module", nav.back());
        assertEquals(new PanelNavigator.Entry("module", Category.HUD, "scale", 120), nav.entry());
        assertEquals("", nav.back());
        assertEquals(new PanelNavigator.Entry("", Category.HUD, "display", 241), nav.entry());
        assertEquals("module", nav.forward());
        assertEquals("panel", nav.forward());
        assertEquals(312, nav.entry().offset());
        nav.back();
        nav.navigate("other", id -> true);
        assertFalse(nav.canGoForward());
        assertEquals(0, nav.entry().offset());
    }

    @Test void shiftRightClickRestoresOnlyTheHitRowAndRespectsCapture() {
        var live = new ModConfig();
        live.clickGuiAnimDuration = 410;
        live.clickGuiBlur = false;
        var rows = SettingDefaults.build(live, cfg -> List.of(
                new SliderSetting("time", 0, 600, () -> cfg.clickGuiAnimDuration,
                        v -> cfg.clickGuiAnimDuration = (int) v, "%.0fms"),
                new BooleanSetting("blur", () -> cfg.clickGuiBlur, v -> cfg.clickGuiBlur = v)));
        var page = new SettingsPage(module("panel", rows.toArray(Setting[]::new)), Ui2Theme.palette(), 720, 350, 660,
                (text, width) -> new dev.skypocket.ui.Size(text.length() * 9, 18));
        page.layout();
        var target = rows.getFirst();
        assertEquals("200ms", SettingDefaults.defaultText(target));
        int y = 0;
        while (y < 350 && page.hintAt(110, y) != target) y++;
        assertTrue(y < 350);
        page.input().capture(page.input().root());
        page.pointerDown(110, y, PointerEvent.RIGHT, Modifiers.SHIFT);
        assertEquals(410, live.clickGuiAnimDuration);
        page.input().capture(null);
        page.pointerDown(110, y, PointerEvent.RIGHT, Modifiers.SHIFT);
        assertEquals(200, live.clickGuiAnimDuration);
        assertFalse(live.clickGuiBlur);
        assertNull(SettingDefaults.defaultText(target));
        long revision = ConfigManager.revision();
        assertFalse(SettingDefaults.restoreOne(target));
        assertEquals(revision, ConfigManager.revision());
    }

    @Test void protectedSharedHiddenAndPresetRowsNeverWrite() {
        var live = new ModConfig();
        live.clickGuiBlur = false;
        var rows = SettingDefaults.build(live, cfg -> List.of(
                new BooleanSetting("protected", () -> cfg.clickGuiBlur, v -> fail()).preserveOnReset(),
                new BooleanSetting("shared", () -> cfg.clickGuiBlur, v -> fail()).sharedOnReset(),
                new BooleanSetting("hidden", () -> cfg.clickGuiBlur, v -> fail()).visibleWhen(() -> false),
                new DropdownSetting("preset", () -> List.of("on", "off"), () -> cfg.clickGuiBlur ? "on" : "off",
                        v -> fail()).restoreWith(v -> fail()),
                new ActionSetting("action", "act", () -> fail()),
                new GroupSetting("group", List.of(row("child")))));
        for (var row : rows) assertFalse(SettingDefaults.restoreOne(row), row.label());
    }

    @Test void defaultsUseRealFactoryValuesAndLocalizeWithoutRebinding() {
        var live = new ModConfig();
        live.clickGuiBlur = false;
        var rows = SettingDefaults.build(live, cfg -> List.of(
                new BooleanSetting("blur", () -> cfg.clickGuiBlur, v -> cfg.clickGuiBlur = v),
                new ColorSetting("color", () -> cfg.clickGuiBlur ? 0x80123456 : 0, v -> {}),
                new TextFieldSetting("name", () -> cfg.clickGuiBlur ? "" : "test", v -> {})));
        ConfigManager.get().language = "en_us";
        assertEquals("Enabled", SettingDefaults.defaultText(rows.getFirst()));
        assertEquals("#80123456", SettingDefaults.defaultText(rows.get(1)));
        assertEquals("Empty", SettingDefaults.defaultText(rows.get(2)));
        ConfigManager.get().language = "zh_cn";
        assertEquals("启用", SettingDefaults.defaultText(rows.getFirst()));
        assertTrue(SettingDefaults.restoreOne(rows.getFirst()));
        assertTrue(live.clickGuiBlur);
    }

    @Test void zeroDurationScrollIsImmediateAndHistoryClampsToContent() {
        ConfigManager.get().clickGuiAnimDuration = 0;
        var page = new SettingsPage(module("panel", new V2CustomSetting(700, (box, palette) -> {})),
                Ui2Theme.palette(), 720, 180);
        page.layout();
        page.wheel(100, 80, -1, 0);
        assertEquals(53, page.scrollOffset());
        page.restoreScroll(5000);
        assertTrue(page.scrollOffset() > 53 && page.scrollOffset() < 1000);
        page.restoreScroll(88);
        assertEquals(88, page.scrollOffset());
        ConfigManager.get().clickGuiAnimDuration = 200;
        page.wheel(100, 80, -1, 0);
        assertEquals(88, page.scrollOffset());
    }
}
