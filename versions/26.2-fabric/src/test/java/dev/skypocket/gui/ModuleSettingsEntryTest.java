package dev.skypocket.gui;

import dev.skypocket.feature.FeatureCatalog;
import dev.skypocket.feature.ModuleAdapter;
import dev.skypocket.feature.modules.HideOtherPlayersPresentsFeature;
import dev.skypocket.feature.modules.ItemGlowFeature;
import dev.skypocket.gui.setting.*;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.input.PointerEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ModuleSettingsEntryTest {
    // Check declarations, including conditionally hidden controls, only in tests.
    private static boolean hasControl(Setting row) {
        if (row instanceof GroupSetting group) {
            return group.hasSwitch() || group.children().stream().anyMatch(ModuleSettingsEntryTest::hasControl);
        }
        return !(row instanceof Header);
    }

    @Test void everyRegisteredSettingsPageHasAnInteractiveControl() {
        FeatureCatalog.registerAll();
        var modules = FeatureCatalog.modules();
        assertFalse(modules.isEmpty());
        for (var module : modules) {
            Feature feature = ModuleRegistry.byId(module.id());
            assertNotNull(feature, module.id());
            assertEquals(feature.settings().stream().anyMatch(ModuleSettingsEntryTest::hasControl),
                    feature.hasSettings(), module.id());
        }
    }

    @Test void emptySectionsDoNotCountButSwitchesActionsAndConditionalRowsDo() {
        assertFalse(hasControl(new Header("Title", "Info")));
        assertFalse(hasControl(new GroupSetting("Empty", List.of(new GroupSetting("Nested", List.of())))));
        assertTrue(hasControl(new GroupSetting("Switch", () -> true, v -> {}, List.of())));
        assertTrue(hasControl(new ActionSetting("Action", "Go", () -> {})));
        assertTrue(hasControl(new V2CustomSetting(100, (box, palette) -> {})));
        assertTrue(hasControl(new GroupSetting("Conditional", List.of(
                new BooleanSetting("Option", () -> false, v -> {}).visibleWhen(() -> false)))));
    }

    @Test void toggleOnlyCardsIgnoreSettingsClicksAndStillToggleInBothLayouts() {
        for (var module : List.of(new ItemGlowFeature(), new HideOtherPlayersPresentsFeature())) {
            Feature feature = ModuleAdapter.adapt(module);
            assertFalse(feature.hasSettings(), module.id());
            assertTrue(SearchResult.find(List.of(feature), feature.rawName()).stream()
                    .anyMatch(hit -> hit.feature() == feature && hit.setting() == null));
            for (var layout : CardLayout.values()) {
                var clicks = new AtomicInteger();
                var card = new ModuleCard(feature, layout, () -> fail(module.id()), clicks::incrementAndGet,
                        Style.builder().width(308).height(layout.height).build(), Ui2Theme.palette());
                LayoutEngine.layout(card, 308, layout.height, (text, width) -> Size.ZERO);
                click(card, 65, 25);
                if (layout == CardLayout.COMPACT) click(card, 228, 46);
                else click(card, 150, PanelGeometry.CARD_BTN_Y + 10);
                assertEquals(0, clicks.get());
                click(card, layout.toggleX + 10, layout.toggleY + 10);
                assertEquals(1, clicks.get());
            }
        }
    }

    private static void click(ModuleCard card, int x, int y) {
        var event = new PointerEvent(x, y, PointerEvent.LEFT, 0);
        card.onPointerDown(event);
        card.onPointerUp(event);
    }
}
