package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.modules.ClockFeature;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.V2CustomSetting;
import dev.skypocket.i18n.Localization;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.ReflectionSupport;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClickGuiTooltipTest {
    private final String language = ConfigManager.get().language;

    @AfterEach void restoreLanguage() { ConfigManager.get().language = language; }

    @Test void delayResetsWhenLeavingOrChangingTargets() {
        var tip = new ClickGuiTooltip();
        var a = new Object();
        var b = new Object();
        assertFalse(tip.ready(a, "help", 0));
        assertFalse(tip.ready(a, "help", 399_999_999));
        assertTrue(tip.ready(a, "help", 400_000_000));
        assertFalse(tip.ready(b, "help", 400_000_001));
        assertFalse(tip.ready(null, null, 900_000_000));
        assertFalse(tip.ready(b, "help", 900_000_001));
        assertTrue(tip.ready(b, "help", 1_300_000_001));
        assertFalse(tip.ready(b, "changed", 1_300_000_002));
    }

    @Test void popupStaysInsideEveryCornerAndFlipsAboveFooter() {
        for (int x : new int[]{0, 300, 599}) {
            for (int y : new int[]{0, 150, 299}) {
                var box = ClickGuiTooltip.place(x, y, 350, 85, 600, 300);
                assertTrue(box.x() >= 6 && box.right() <= 594);
                assertTrue(box.y() >= 6 && box.bottom() <= 294);
                if (y == 299) assertTrue(box.bottom() < y);
            }
        }
    }

    @Test void highlightHoldsThenFadesWithoutChangingConfiguration() {
        long revision = ConfigManager.revision();
        assertEquals(26, SettingsPage.highlightAlpha(0));
        assertEquals(26, SettingsPage.highlightAlpha(900_000_000));
        assertEquals(13, SettingsPage.highlightAlpha(1_050_000_000));
        assertEquals(0, SettingsPage.highlightAlpha(1_200_000_000));
        assertEquals(revision, ConfigManager.revision());
    }

    @Test void paddingTracksActualInkAcrossBearingsAndWrappedLines() {
        var chinese = new dev.skypocket.render.font.AtlasText.Ink(2, -2, 268, 13);
        var single = ClickGuiTooltip.layout(List.of(chinese), 19);
        assertEquals(16f, single.x() + chinese.left());
        assertEquals(16f, single.width() - single.x() - chinese.right());
        assertEquals(10f, single.y() + chinese.top());
        assertEquals(10f, single.height() - single.y() - chinese.bottom());

        var first = new dev.skypocket.render.font.AtlasText.Ink(1, 1, 330, 15);
        var last = new dev.skypocket.render.font.AtlasText.Ink(-1, 2, 65, 16);
        var multi = ClickGuiTooltip.layout(List.of(first, last), 19);
        assertEquals(16f, multi.x() + last.left());
        assertEquals(16f, multi.width() - multi.x() - first.right());
        assertEquals(10f, multi.y() + first.top());
        assertEquals(10f, multi.height() - multi.y() - 19 - last.bottom());
    }

    @Test void hintsFollowScrollAndIgnoreHiddenRowsAndPointerCapture() {
        ConfigManager.get().language = "zh_cn";
        var hidden = new BooleanSetting("hidden", () -> false, v -> {}).hint("hidden").visibleWhen(() -> false);
        var target = new BooleanSetting("visible", () -> false, v -> {}).hint("visible");
        var feature = new Module("id", "test", Category.HUD, () -> true, v -> {}, List.of(
                new V2CustomSetting(250, (box, palette) -> {}), new GroupSetting("group", List.of(hidden, target)),
                new V2CustomSetting(250, (box, palette) -> {})));
        var page = new SettingsPage(feature, Ui2Theme.palette(), 700, 160);
        page.layout();
        assertNull(page.hintAt(100, 30));
        page.focusSetting(target);
        assertSame(target, page.hintAt(100, 30));
        assertNull(page.hintAt(100, -1));
        page.input().capture(page.input().root());
        assertTrue(page.blocksSearchShortcut());
        assertNull(page.hintAt(100, 30));
    }

    @Test void emptySearchTakesPriorityOverQuickAccessDefaults() {
        assertNull(ModulesPage.emptyState(Category.ALL, ""));
        assertEquals(ModulesPage.EmptyState.ENABLED, ModulesPage.emptyState(Category.ENABLED, " "));
        assertEquals(ModulesPage.EmptyState.RECENT, ModulesPage.emptyState(Category.RECENT, ""));
        assertEquals(ModulesPage.EmptyState.SEARCH, ModulesPage.emptyState(Category.RECENT, "test"));
        ConfigManager.get().language = "en_us";
        for (var state : ModulesPage.EmptyState.values()) {
            assertNotEquals(state.title, Localization.tr(state.title));
            assertNotEquals(state.detail, Localization.tr(state.detail));
        }
    }

    @Test void footerTooltipsFollowLanguageAndIgnoreGaps() {
        int y = PanelGeometry.footerBtnY() + 1;
        for (var link : FooterLink.LINKS) {
            var hit = PanelInput.hit(link.x + 1, y);
            ConfigManager.get().language = "en_us";
            assertTrue(hit.tooltip().startsWith("View SkyPocket"));
            ConfigManager.get().language = "zh_cn";
            assertTrue(hit.tooltip().contains("查看"));
            assertNull(PanelInput.hit(link.x - 1, y).tooltip());
        }
        assertEquals("面板设置", PanelInput.hit(PanelGeometry.FOOTER_GEAR_X, y).tooltip());
        assertEquals("HUD 位置调整", PanelInput.hit(PanelGeometry.FOOTER_BTN_X, y).tooltip());
    }

    @Test void allBuiltinHintsHaveEnglishTranslations() throws ReflectiveOperationException {
        ConfigManager.get().language = "en_us";
        var classes = ReflectionSupport.findAllClassesInPackage(ClockFeature.class.getPackageName(),
                FeatureModule.class::isAssignableFrom, name -> name.endsWith("Feature"));
        int count = 0;
        for (var type : classes) {
            var feature = (FeatureModule) type.getDeclaredConstructor().newInstance();
            count += checkHints(feature.settings());
        }
        assertTrue(count >= 25);
    }

    private int checkHints(List<Setting> rows) {
        int count = 0;
        for (var row : rows) {
            if (row.hint() != null) {
                assertNotEquals(row.hint(), Localization.tr(row.hint()), row.hint());
                count++;
            }
            if (row instanceof GroupSetting group) count += checkHints(group.children());
        }
        return count;
    }
}
