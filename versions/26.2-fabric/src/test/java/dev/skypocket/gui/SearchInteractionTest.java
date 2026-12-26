package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.V2CustomSetting;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static org.junit.jupiter.api.Assertions.*;

class SearchInteractionTest implements ModulesPage.Host {
    private Category selected = Category.RECENT;
    private String query = "";
    private String language;
    private SearchResult opened;
    private int versionClicks;
    private Runnable updateAction = () -> {};

    @Override public void openUpdateDetails() {
        versionClicks++;
        updateAction.run();
    }
    private List<Feature> features = IntStream.range(0, 10)
            .mapToObj(i -> feature("sample" + i, List.of(row("value")))).toList();

    private static Setting row(String label) {
        return new BooleanSetting(label, () -> false, ignored -> {});
    }

    private static Feature feature(String id, List<Setting> rows) {
        return new Module(id, id, Category.HUD, () -> true, ignored -> {}, rows);
    }

    @BeforeEach void setup() {
        language = ConfigManager.get().language;
        ConfigManager.get().language = "zh_cn";
    }

    @AfterEach void restore() {
        ConfigManager.get().language = language;
        RecentFeatures.clear();
    }

    private TopBarControls type(String text) {
        var bar = new TopBarControls(this, Ui2Theme.palette());
        bar.layout();
        float x = PanelGeometry.SEARCH_X + 40, y = PanelGeometry.SEARCH_Y + 10;
        assertTrue(bar.pointerDown(x, y, 0, 0));
        bar.pointerUp(x, y, 0, 0);
        assertTrue(bar.textInput(text));
        assertEquals(text, query);
        return bar;
    }

    @Test void versionTextAndDotDispatchThroughTopBarAndRevealUpdatesWithoutDuplicateHistory() {
        var bar = new TopBarControls(this, Ui2Theme.palette());
        bar.layout();
        var layer = bar.layer();
        bar.versionBounds(PanelInput.versionTarget(82, 42, 60, 16));
        var panel = new UpdatePanel(new dev.skypocket.config.ModConfig());
        var toggle = panel.automatic();
        List<Setting> rows = List.of(new V2CustomSetting(620, (row, palette) -> {}),
                new dev.skypocket.gui.setting.Header(UpdatePanel.HEADER, "Updates"), toggle,
                panel.channel(), panel.platform(), panel.check(() -> fail(), () -> fail()), new V2CustomSetting(450, (row, palette) -> {}));
        var page = new SettingsPage(feature("__settings", rows), Ui2Theme.palette(), 920, 350, 860,
                (text, width) -> new dev.skypocket.ui.Size(text.length() * 9, 18));
        var nav = new PanelNavigator();
        nav.remember(Category.ALL, "sample", 3.5f);
        var dialog = new UpdateDialog();
        updateAction = () -> dialog.open(UpdateDetails.build("v0.6.0", "26.3", "beta", "auto",
                null, null, null, java.time.Instant.EPOCH, false));
        for (float x : new float[]{96, 148.5f}) {
            page.focusSetting(null);
            assertEquals(0f, page.scrollOffset());
            assertTrue(layer.contains(x, 50));
            assertTrue(bar.overVersion(x, 50));
            assertTrue(layer.pointerDown(x, 50, 0, 0));
            assertTrue(layer.pointerUp(x, 50, 0, 0));
            assertTrue(dialog.isOpen());
            assertEquals(0f, page.scrollOffset());
            var gear = dialog.targets().getFirst().box();
            var click = new MouseButtonEvent(gear.x(), gear.y(), new MouseButtonInfo(MOUSE_BUTTON_LEFT, 0));
            dialog.down(gear.x(), gear.y(), click);
            assertEquals(UpdateDetails.Kind.SETTINGS, dialog.up(gear.x(), gear.y(), click).kind());
            dialog.close();
            nav.navigate("__settings", id -> true);
            PanelSettings.focusUpdates(page, rows);
            assertEquals("__settings", nav.current());
            assertTrue(page.scrollOffset() > 500);
            assertTrue(IntStream.range(0, 150).anyMatch(y -> page.hintAt(120, y) == toggle));
            assertFalse(layer.hasPointerCapture());
        }
        assertEquals(2, versionClicks);
        assertEquals("", nav.back());
        assertEquals(new PanelNavigator.Entry("", Category.ALL, "sample", 3.5f), nav.entry());
        assertFalse(nav.canGoBack());
    }

    @Test void versionRespectsSearchDismissalButtonAndUpdatedBounds() {
        var bar = type("sample");
        var layer = bar.layer();
        bar.versionBounds(PanelInput.versionTarget(82, 42, 60, 16));
        assertTrue(bar.overlayOpen());
        layer.pointerDown(95, 50, 0, 0);
        layer.pointerUp(95, 50, 0, 0);
        assertFalse(bar.overlayOpen());
        assertEquals("sample", query);
        assertEquals(0, versionClicks);
        layer.pointerDown(95, 50, 1, 0);
        layer.pointerUp(95, 50, 1, 0);
        bar.versionBounds(PanelInput.versionTarget(32, 42, 40, 16));
        layer.pointerDown(95, 50, 0, 0);
        layer.pointerUp(95, 50, 0, 0);
        assertEquals(0, versionClicks);
        layer.pointerDown(44, 50, 0, 0);
        layer.pointerUp(44, 50, 0, 0);
        assertEquals(1, versionClicks);
    }

    @Test void phaseFourGridHistoryClampsAfterFilteringAndResetsOnNewQuery() {
        selected = Category.ALL;
        var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 240);
        grid.restoreScroll(100);
        assertEquals(100, grid.scrollOffset());
        query = "sample1";
        grid.refreshSearch();
        assertEquals(0, grid.scrollOffset());
        grid.restoreScroll(1000);
        assertTrue(grid.scrollOffset() < 100);
        query = "";
        grid.refreshSearch();
        grid.restoreScroll(100);
        assertEquals(100, grid.scrollOffset());
    }

    @Test void compactCardsButtonIsSeparateFromCloseAndShowsNextLayout() {
        var bar = new TopBarControls(this, Ui2Theme.palette());
        bar.layout();
        float x = PanelGeometry.LAYOUT_X + 18, y = PanelGeometry.SEARCH_Y + 18;
        assertTrue(bar.overLayout(x, y));
        assertFalse(bar.overClose(x, y));
        assertFalse(bar.overSearch(x, y));
        bar.pointerDown(x, y, 1, 0);
        bar.pointerUp(x, y, 1, 0);
        bar.pointerDown(x, y, 0, 0);
        bar.pointerUp(x + 44, y, 0, 0);
        assertEquals(0, layoutClicks);
        bar.pointerDown(x, y, 0, 0);
        bar.pointerUp(x, y, 0, 0);
        assertEquals(1, layoutClicks);
        assertEquals(0, closes);
        var cfg = ConfigManager.get();
        boolean previous = cfg.clickGuiCompactCards;
        try {
            cfg.clickGuiCompactCards = false;
            assertEquals("切换至紧凑卡片布局", bar.layoutHint());
            cfg.clickGuiCompactCards = true;
            assertEquals("切换至标准卡片布局", bar.layoutHint());
            cfg.language = "en_us";
            assertEquals("Switch to standard cards", bar.layoutHint());
            cfg.clickGuiCompactCards = false;
            assertEquals("Switch to compact cards", bar.layoutHint());
        } finally {
            cfg.clickGuiCompactCards = previous;
        }
    }

    @Test void compactCardsKeepRowsSearchCountsAndHitTargetsAcrossSwitches() {
        var cfg = ConfigManager.get();
        boolean previous = cfg.clickGuiCompactCards;
        try {
            cfg.clickGuiCompactCards = false;
            selected = Category.HUD;
            query = "value";
            features = IntStream.range(0, 40).mapToObj(i -> feature("sample" + i, List.of(row("value")))).toList();
            var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 662);
            grid.restoreScroll(436);
            float saved = grid.scrollRows();
            assertEquals(2, saved);
            cfg.clickGuiCompactCards = true;
            grid.changeCardLayout();
            assertEquals(216, grid.scrollOffset());
            assertEquals(40, grid.sidebarCount(Category.HUD));
            assertEquals(features, grid.visibleCards());
            int left = PanelGeometry.cardRowLeft(3);
            grid.pointerDown(left + 269, 16 + 46, 0, 0);
            grid.pointerUp(left + 269, 16 + 46, 0, 0);
            assertSame(features.get(6), toggledCard);
            assertNull(openedCard);
            grid.pointerDown(left + 228, 16 + 108 + 46, 0, 0);
            grid.pointerUp(left + 228, 16 + 108 + 46, 0, 0);
            assertSame(features.get(9), openedCard);
            assertSame(features.get(6), toggledCard);
            grid.restoreScroll(0);
            grid.restoreRows(saved);
            assertEquals(216, grid.scrollOffset());
            cfg.clickGuiCompactCards = false;
            grid.changeCardLayout();
            assertEquals(436, grid.scrollOffset());
            grid.pointerDown(left + 45, 16 + 154, 0, 0);
            grid.pointerUp(left + 45, 16 + 154, 0, 0);
            assertSame(features.get(6), toggledCard);
            assertSame(features.get(9), openedCard);
        } finally {
            cfg.clickGuiCompactCards = previous;
        }
    }

    @Test void compactCardsWarningFollowsLayoutAndStaysAboveToggle() {
        var cfg = ConfigManager.get();
        boolean previous = cfg.clickGuiCompactCards;
        try {
            cfg.clickGuiCompactCards = true;
            selected = Category.ALL;
            boolean[] warning = {true};
            features = List.of(new Module("warn", "warn", Category.HUD, () -> true, v -> {}, List.of())
                    .warning(() -> warning[0], () -> "warning"));
            var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 662);
            grid.layout();
            int x = PanelGeometry.cardRowLeft(1) + 269;
            grid.pointerMove(x, 30, 0);
            assertNotNull(grid.warningAt(x, 30));
            assertNull(grid.warningAt(x, 62));
            warning[0] = false;
            assertNull(grid.warningAt(x, 30));
            warning[0] = true;
            cfg.clickGuiCompactCards = false;
            grid.changeCardLayout();
            grid.pointerMove(x, 30, 0);
            assertNull(grid.warningAt(x, 30));
            grid.pointerMove(x + 10, 41, 0);
            assertNotNull(grid.warningAt(x + 10, 41));
        } finally {
            cfg.clickGuiCompactCards = previous;
        }
    }

    @Test void compactCardsFitEighteenAndProtectToggleOnlyModules() {
        var cfg = ConfigManager.get();
        boolean previous = cfg.clickGuiCompactCards;
        try {
            cfg.clickGuiCompactCards = true;
            selected = Category.ALL;
            features = IntStream.range(0, 18).mapToObj(i -> feature("m" + i, List.of())).toList();
            var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 662);
            grid.restoreScroll(999);
            assertEquals(0, grid.scrollOffset());
            int left = PanelGeometry.cardRowLeft(3);
            grid.pointerDown(left + 100, 60, 0, 0);
            grid.pointerUp(left + 100, 60, 0, 0);
            assertNull(openedCard);
            assertNull(toggledCard);
            grid.pointerDown(left + 265, 60 + 5 * 108, 0, 0);
            assertSame(features.get(15), toggledCard);
        } finally {
            cfg.clickGuiCompactCards = previous;
        }
    }

    @Test void enterRevealsToggleOnlyCardInEnglishEvenWithChineseQuery() {
        ConfigManager.get().language = "en_us";
        features = List.of(feature("掉落物发光", List.of()));
        for (String input : List.of("dropped", "掉落物发光")) {
            query = "";
            var bar = type(input);
            assertTrue(bar.keyDown(new KeyEvent(Keys.ENTER, 0, 0, true)));
            assertEquals("Dropped Item Glow", query);
            assertFalse(bar.overlayOpen());
            assertNull(selected);
            assertNull(opened);
            assertNull(toggledCard);
        }
    }

    @Test void clickRevealsToggleOnlyCardInChineseEvenWithEnglishQuery() {
        features = List.of(feature("隐藏其他玩家礼物", List.of()));
        var bar = type("Hide Other Players");
        Rect box = bar.overlayBounds();
        bar.pointerDown(box.x() + 20, box.y() + 16, 0, 0);
        bar.pointerUp(box.x() + 20, box.y() + 16, 0, 0);
        assertEquals("隐藏其他玩家礼物", query);
        assertFalse(bar.overlayOpen());
        assertNull(opened);
        assertNull(toggledCard);
    }

    @Test void centeredSearchAndCloseButtonUseSeparateHitAreas() {
        var bar = type("sample");
        Rect box = bar.overlayBounds();
        assertEquals(453f, box.width());
        assertEquals(PanelGeometry.SIDEBAR_W + PanelGeometry.contentWidth() / 2f,
                box.x() + box.width() / 2, 0.5f);
        float x = PanelGeometry.CLOSE_X + 18, y = PanelGeometry.SEARCH_Y + 18;
        assertTrue(bar.overClose(x, y));
        assertFalse(bar.overSearch(x, y));
        bar.pointerDown(x, y, 1, 0);
        bar.pointerUp(x, y, 1, 0);
        bar.pointerDown(x, y, 0, 0);
        bar.pointerUp(x - 50, y, 0, 0);
        assertEquals(0, closes);
        bar.pointerDown(x, y, 0, 0);
        bar.pointerUp(x, y, 0, 0);
        assertEquals(1, closes);
    }

    @Test void narrowResultsKeepTheLeafAndFitLongLabels() {
        dev.skypocket.ui.UiPlatform.install((value, max) -> new dev.skypocket.ui.Size(value.length() * 10, 18),
                null, null);
        try {
            String leaf = "Skip With GUI Open";
            String path = "Post-Processing  ›  Motion Blur  ›  " + leaf;
            String shortened = TopBarControls.fitTitle(path, 425);
            assertEquals("…  ›  Motion Blur  ›  " + leaf, shortened);
            assertEquals(leaf, TopBarControls.fitTitle(leaf, 425));
            assertTrue(TopBarControls.fitTitle("word".repeat(30), 425).length() <= 42);
        } finally {
            dev.skypocket.ui.UiPlatform.install(null, null, null);
        }
    }

    @Test void postProcessingExpandsOnlyTheMatchedBranch() {
        var rows = new dev.skypocket.feature.modules.PostProcessFeature()
                .buildSettings(new dev.skypocket.config.ModConfig());
        features = List.of(feature("后处理", rows));
        var all = SearchResult.find(features, "post-processing");
        assertNull(all.getFirst().setting());
        int count = 1;
        for (Setting row : rows) {
            var group = (GroupSetting) row;
            count += 1 + group.children().stream().filter(Setting::isVisible).filter(Setting::searchable).count();
        }
        assertEquals(count, all.size());
        var blur = (GroupSetting) rows.stream().filter(row -> "动态模糊".equals(row.label())).findFirst().orElseThrow();
        for (String text : List.of("motion blur", "post-processing motion blur", "post processing motion blur", "后处理 动态模糊")) {
            var hits = SearchResult.find(features, text);
            assertSame(blur, hits.getFirst().setting());
            assertEquals(blur.children().stream().filter(Setting::isVisible).filter(Setting::searchable).toList(),
                    hits.stream().skip(1).map(SearchResult::setting).toList());
            assertEquals(1, PanelGeometry.countFeatures(Category.ALL, text, features));
        }
        var precise = SearchResult.find(features, "post processing motion blur skip with GUI open");
        assertEquals(1, precise.size());
        assertEquals("开界面时跳过", precise.getFirst().setting().label());
    }

    @Test void findShortcutFocusesSelectsAllAndRespectsComposition() {
        var bar = new TopBarControls(this, Ui2Theme.palette());
        bar.layout();
        bar.focusSearch();
        assertTrue(bar.hasFocus());
        bar.textInput("sample");
        bar.focusSearch();
        bar.textInput("value");
        assertEquals("value", query);
        bar.preedit(new dev.skypocket.ui.input.PreeditEvent("pin", 3));
        assertFalse(bar.canFocusSearch());
        bar.keyDown(new KeyEvent(Keys.ENTER, 0, 0, true));
        assertNull(opened);
        bar.focusSearch();
        bar.preedit(new dev.skypocket.ui.input.PreeditEvent("", 0));
        assertTrue(bar.canFocusSearch());
        bar.textInput("2");
        assertEquals("value2", query);
    }

    @Test void emptyOverlayMatchesFieldAndClearsOnClick() {
        var bar = type("nomatch");
        Rect box = bar.overlayBounds();
        assertEquals(PanelGeometry.SEARCH_X, box.x());
        assertEquals(PanelGeometry.SEARCH_W, box.width());
        assertFalse(bar.inBar(box.x() - 1, box.bottom() - 1));
        assertTrue(bar.pointerDown(box.right() - 1, box.bottom() - 10, 0, 0));
        assertEquals("", query);
        assertFalse(bar.overlayOpen());
        assertTrue(bar.hasPointerCapture());
        assertTrue(bar.pointerUp(box.x(), box.bottom(), 0, 0));
        assertFalse(bar.hasPointerCapture());
        assertNull(opened);
    }

    @Test void wheelAndClickReachBeyondFirstFiveWithoutClickThrough() {
        var bar = type("sample");
        Rect box = bar.overlayBounds();
        float x = box.x() + 20, y = box.bottom() - 16;
        assertFalse(bar.wheel(x - 30, y, -1, 0));
        assertTrue(bar.wheel(x, y, -1, 0));
        assertTrue(bar.pointerDown(x, y, 0, 0));
        assertEquals("sample5", opened.feature().id());
        assertFalse(bar.hasFocus());
        assertFalse(bar.overlayOpen());
        assertEquals("", query);
    }

    @Test void keyboardCanReachLastResultAndEscapeDefersToHost() {
        var bar = type("value");
        assertFalse(bar.keyDown(new KeyEvent(Keys.ESCAPE, 0, 0, true)));
        for (int i = 0; i < 12; i++) bar.keyDown(new KeyEvent(Keys.DOWN, 0, 0, true));
        bar.keyDown(new KeyEvent(Keys.UP, 0, 0, true));
        bar.keyDown(new KeyEvent(Keys.ENTER, 0, 0, true));
        assertSame(features.get(8).settings().getFirst(), opened.setting());
    }

    @Test void directGroupMatchesAndHiddenRowsAgreeWithCounts() {
        var first = row("准星颜色");
        var second = row("准星颜色");
        features = List.of(feature("test", List.of(
                new GroupSetting("one", List.of(first)),
                new GroupSetting("two", List.of(second)),
                row("hidden").visibleWhen(() -> false))));
        var hits = SearchResult.find(features, "Crosshair Color");
        assertEquals(2, hits.size());
        assertSame(second, hits.getLast().setting());
        assertEquals("test  ›  two  ›  准星颜色", hits.getLast().title());
        assertEquals(1, PanelGeometry.countFeatures(Category.ALL, "crosshair color", features));
        assertTrue(SearchResult.find(features, "hidden").isEmpty());
        assertEquals(0, PanelGeometry.countFeatures(Category.ALL, "hidden", features));
        var group = SearchResult.find(features, "two");
        assertEquals(2, group.size());
        assertSame(second, group.getLast().setting());
    }

    @Test void samePageUsesMeasuredRowsAcrossTallWidgetsAndRepeatedLabels() {
        var first = row("repeat");
        var second = row("repeat");
        var feature = feature("test", List.of(new GroupSetting("one", List.of(first)),
                new V2CustomSetting(300, (box, palette) -> {}),
                new GroupSetting("two", List.of(second)),
                new V2CustomSetting(300, (box, palette) -> {})));
        var page = new SettingsPage(feature, Ui2Theme.palette(), 700, 160);
        page.focusSetting(first);
        float top = page.scrollOffset();
        page.focusSetting(second);
        assertTrue(page.scrollOffset() > top + 300);
        page.focusSetting(first);
        assertEquals(top, page.scrollOffset());
        page.focusSetting(null);
        assertEquals(0, page.scrollOffset());
    }

    @Test void recentCountAndOrderChangeWithoutChangingCategoryOrQuery() {
        var view = new PanelView(null, Category.RECENT, "sample", features);
        for (int i = 0; i < 10; i++) {
            long before = RecentFeatures.revision();
            RecentFeatures.record("sample" + i);
            assertTrue(RecentFeatures.revision() > before);
            var visible = PanelGeometry.visibleFeatures(view);
            assertSame(features.get(i), visible.getFirst());
            assertEquals(Math.min(8, i + 1), visible.size());
            assertEquals(visible.size(), PanelGeometry.countFeatures(Category.RECENT, "sample", features));
        }
        RecentFeatures.record("sample6");
        assertSame(features.get(6), PanelGeometry.visibleFeatures(view).getFirst());
        assertEquals(8, PanelGeometry.countFeatures(Category.RECENT, "", features));
        assertEquals(1, PanelGeometry.countFeatures(Category.RECENT, "sample6", features));
    }

    @Test void sidebarHeadingsDoNotSelectRowsAndBothViewsUseTheSameHitTargets() {
        for (boolean cards : new boolean[]{true, false}) {
            selected = Category.HUD;
            var page = new ModulesPage(this, Ui2Theme.palette(), 1348, 662, cards);
            int y = 16;
            for (var section : Category.SECTIONS) {
                var before = selected;
                page.pointerDown(50, y + 20, 0, 0);
                page.pointerUp(50, y + 20, 0, 0);
                assertSame(before, selected);
                y += y == 16 ? 34 : 46;
                for (var category : section.categories()) {
                    page.pointerDown(50, y + 22, 0, 0);
                    page.pointerUp(50, y + 22, 0, 0);
                    assertSame(category == Category.ALL ? null : category, selected);
                    page.rebuild();
                    y += PanelGeometry.SIDEBAR_ITEM_H;
                }
            }
            assertTrue(y <= 662);
        }
    }

    @Test void sidebarLabelsAndFunctionalSearchCodes() {
        ConfigManager.get().language = "en_us";
        assertEquals(List.of("QUICK ACCESS", "ACTIVITIES", "GENERAL"), Category.SECTIONS.stream()
                .map(s -> dev.skypocket.i18n.Localization.tr(s.title())).toList());
        assertEquals("Visibility", dev.skypocket.i18n.Localization.tr(Category.VISIBILITY.label()));
        assertEquals("Utilities", dev.skypocket.i18n.Localization.tr(Category.UTILITIES.label()));
        var modules = List.of(new dev.skypocket.feature.modules.ToggleSprintFeature(),
                new dev.skypocket.feature.modules.ChatCompactFeature(),
                new dev.skypocket.feature.modules.MentionAlertFeature(),
                new dev.skypocket.feature.modules.ScrollableTooltipsFeature());
        features = modules.stream().<Feature>map(dev.skypocket.feature.ModuleAdapter::adapt).toList();
        assertEquals(4, PanelGeometry.countFeatures(Category.UTILITIES, "utl", features));
        assertEquals(1, PanelGeometry.countFeatures(Category.UTILITIES, "NTF", features));
        assertEquals(List.of("toggle_sprint"), SearchResult.matchingFeatures(features, "MOV").stream()
                .map(Feature::id).toList());
        var glow = new dev.skypocket.feature.modules.PlayerGlowFeature();
        features = List.of(dev.skypocket.feature.ModuleAdapter.adapt(glow));
        assertEquals(1, PanelGeometry.countFeatures(Category.VISIBILITY, "VIS", features));
        assertEquals(1, PanelGeometry.countFeatures(Category.VISIBILITY, "ESP", features));
    }

    @Test void bothSidebarInstancesAndTheCachedGridFollowTheSameHistory() {
        var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 680);
        var chrome = new ModulesPage(this, Ui2Theme.palette(), 1348, 680, false);
        RecentFeatures.record("sample1");
        grid.layout();
        assertEquals(1, grid.sidebarCount(Category.RECENT));
        RecentFeatures.record("sample2");
        chrome.layout();
        assertEquals(2, chrome.sidebarCount(Category.RECENT));
        grid.layout();
        assertEquals(2, grid.sidebarCount(Category.RECENT));
        assertEquals(List.of(features.get(2), features.get(1)), grid.visibleCards());
        RecentFeatures.record("sample1");
        grid.syncDynamicCategories();
        assertEquals(List.of(features.get(1), features.get(2)), grid.visibleCards());
        query = "sample2";
        grid.refreshSearch();
        assertEquals(1, grid.sidebarCount(Category.RECENT));
        assertEquals(List.of(features.get(2)), grid.visibleCards());
    }

    @Test void enabledCardsAndBothSidebarsRefreshWhenSwitchChanges() {
        selected = Category.ENABLED;
        boolean[] enabled = {true};
        var target = new Module("switch", "switch", Category.HUD, () -> enabled[0],
                value -> enabled[0] = value, List.of());
        features = List.of(target);
        var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 680);
        var chrome = new ModulesPage(this, Ui2Theme.palette(), 1348, 680, false);
        assertEquals(features, grid.visibleCards());
        target.setEnabled(false);
        grid.layout();
        chrome.layout();
        assertTrue(grid.visibleCards().isEmpty());
        assertEquals(0, grid.sidebarCount(Category.ENABLED));
        assertEquals(0, chrome.sidebarCount(Category.ENABLED));
        assertEquals(1, grid.sidebarCount(Category.ALL));
    }

    @Test void sameQueryTracksModeChangesInOverlayCardsAndBadges() {
        selected = Category.HUD;
        boolean[] show = {true};
        query = "needle";
        features = List.of(feature("sample", List.of(row(query).visibleWhen(() -> show[0]))));
        var grid = new ModulesPage(this, Ui2Theme.palette(), 1348, 680);
        assertEquals(features, grid.visibleCards());
        assertEquals(1, searchIndex().hits().size());
        show[0] = false;
        ConfigManager.touch();
        grid.layout();
        assertTrue(searchIndex().hits().isEmpty());
        assertTrue(grid.visibleCards().isEmpty());
        assertEquals(0, grid.sidebarCount(Category.HUD));
        assertEquals(0, grid.sidebarCount(Category.ALL));
    }

    private final SearchResult.Index index = new SearchResult.Index();
    public SearchResult.Index searchIndex() { return index.update(features, query, ConfigManager.revision()); }
    public String search() { return query; }
    public void setSearch(String value) { query = value; }
    public Category selected() { return selected; }
    public void setSelected(Category category) { selected = category; }
    public boolean canGoBack() { return false; }
    public boolean canGoForward() { return false; }
    public void goBack() {}
    public void goForward() {}
    private int closes;
    public void closePanel() { closes++; }
    private int layoutClicks;
    public void toggleCardLayout() { layoutClicks++; }
    private Feature openedCard, toggledCard;
    public void open(Feature feature) { openedCard = feature; }
    public void toggle(Feature feature) { toggledCard = feature; }
    public void openSearchResult(SearchResult result) { opened = result; query = ""; }
}
