package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.render.font.AtlasText.Ink;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.V2CustomSetting;
import dev.skypocket.ui.Text;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.Switch;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.TextMeasurer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ClickGuiPerformanceTest {
    @AfterEach void cleanup() {
        ClickGuiPerfMetrics.reset();
    }

    @Test void compactCardAndSettingsSwitchCommitImmediatelyAndAnimateWithoutHover() {
        int previous = ConfigManager.get().clickGuiAnimDuration;
        try {
            for (int duration : new int[]{200, 0}) {
                ConfigManager.get().clickGuiAnimDuration = duration;
                boolean[] value = {false};
                var feature = new Module("test", "test", Category.HUD, () -> value[0], v -> value[0] = v, List.of());
                var card = new ModuleCard(feature, CardLayout.COMPACT, () -> fail("opened"),
                        () -> feature.setEnabled(!feature.isEnabled()),
                        Style.builder().width(308).height(92).build(), Ui2Theme.palette());
                LayoutEngine.layout(card, 308, 92, (text, width) -> Size.ZERO);
                var event = new PointerEvent(265, 46, PointerEvent.LEFT, 0);
                card.onPointerDown(event);
                card.onPointerUp(event);
                assertTrue(value[0]);
                assertFalse(card.isHovered());
                assertEquals(duration > 0, card.dynamicOverlay());

                var setting = new Switch("test", () -> value[0], v -> value[0] = v,
                        Style.builder().width(308).height(40).build(), Ui2Theme.palette())
                        .animateWhen(() -> ConfigManager.get().clickGuiAnimDuration > 0);
                var press = new PointerEvent(265, 20, PointerEvent.LEFT, 0);
                setting.onPointerDown(press);
                setting.onPointerUp(press);
                assertFalse(value[0]);
                assertEquals(duration > 0, setting.dynamicOverlay());
                ConfigManager.get().clickGuiAnimDuration = 0;
                assertFalse(card.dynamicOverlay());
                assertFalse(setting.dynamicOverlay());
            }
        } finally {
            ConfigManager.get().clickGuiAnimDuration = previous;
        }
    }

    @Test void compactCardCaptionsReuseMeasurementsUntilTextScaleOrTagsChange() {
        String language = ConfigManager.get().language;
        try {
            ConfigManager.get().language = "zh_cn";
            for (CardLayout layout : CardLayout.values()) {
                var feature = new Module("test", "后处理", Category.RENDER, () -> false, v -> {}, List.of());
                var card = new ModuleCard(feature, layout, () -> {}, () -> {},
                        Style.builder().width(308).height(layout.height).build(), Ui2Theme.palette());
                AtomicInteger calls = new AtomicInteger();
                ModuleCard.Measure measure = (text, scale) -> {
                    calls.incrementAndGet();
                    return text.length() * 10 * scale;
                };
                ModuleCard.BadgeInk ink = (text, scale) -> {
                    calls.incrementAndGet();
                    return new Ink(0, 1, 24, 10);
                };
                var caption = card.caption(1, 18, measure, ink);
                int initial = calls.get();
                assertTrue(initial > 0);
                for (int i = 0; i < 120; i++) {
                    card.offset(0, -i);
                    assertSame(caption, card.caption(1, 18, measure, ink));
                }
                assertEquals(initial, calls.get());
                var scaled = card.caption(2, 18, measure, ink);
                assertNotSame(caption, scaled);
                assertTrue(calls.get() > initial);
                feature.markSkyBlockOnly().markWip();
                var tagged = card.caption(2, 18, measure, ink);
                assertEquals(3, tagged.badges().size());
                assertNotSame(scaled, tagged);
                ConfigManager.get().language = "en_us";
                var translated = card.caption(2, 18, measure, ink);
                assertEquals("Post-Processing", translated.name());
                assertNotSame(tagged, translated);
                ConfigManager.get().language = "zh_cn";
            }
        } finally {
            ConfigManager.get().language = language;
        }
    }

    @Test void differentCapitalShapesShareOneBaselineButKeepIndividualWidths() {
        for (CardLayout layout : CardLayout.values()) {
            var feature = new Module("mention_alert", "Chat Mention Alert", Category.UTILITIES,
                    () -> true, v -> {}, List.of(), java.util.Set.of(FeatureTag.NTF));
            var card = new ModuleCard(feature, layout, () -> {}, () -> {},
                    Style.builder().width(308).height(layout.height).build(), Ui2Theme.palette());
            for (float factor : new float[]{0.75f, 1f, 1.25f, 1.5f, 2f}) {
                var c = card.caption(factor, 18, (s, scale) -> s.length() * 10 * scale,
                        (text, scale) -> switch (text) {
                            case "H" -> new Ink(1, 0, 8, 10);
                            case "UTL" -> new Ink(1, 0, 24, 11);
                            case "NTF" -> new Ink(0, 0, 27, 10);
                            default -> throw new AssertionError(text);
                        });
                var left = c.badges().getFirst();
                var right = c.badges().getLast();
                assertEquals(4f, right.width() - left.width());
                for (int top = 49; top <= 59; top++) {
                    assertEquals(right.textY(top, factor), left.textY(top, factor));
                    if (factor == 1f) assertEquals(top + 3f, left.textY(top, factor));
                }
            }
        }
    }

    @Test void wrappedAndSingleLineTitlesCenterBadgeInkWithinSnappedEdges() {
        String language = ConfigManager.get().language;
        try {
            ConfigManager.get().language = "en_us";
            for (CardLayout layout : CardLayout.values()) {
                for (String name : List.of("Item Model", "Third-Person No-Clip")) {
                    var feature = new Module("test", name, Category.RENDER, () -> false, v -> {}, List.of());
                    var card = new ModuleCard(feature, layout, () -> {}, () -> {},
                            Style.builder().width(308).height(layout.height).build(), Ui2Theme.palette());
                    for (float factor : new float[]{0.75f, 1f, 1.25f, 1.5f, 2f}) {
                        var caption = card.caption(factor, 18, (s, scale) -> s.length() * 10 * scale,
                                (text, scale) -> new Ink(0, 1, 24, 10));
                        if (layout == CardLayout.COMPACT) {
                            assertEquals(name.equals("Item Model") ? 1 : 2, caption.lines().size());
                        }
                        var badge = caption.badges().getFirst();
                        for (int row = 0; row < 6; row++) {
                            int top = Math.round(16 + row * layout.step + caption.tagY());
                            int ink = Math.round(badge.textY(top, factor) * factor) + Math.round(factor);
                            int above = ink - Math.round(top * factor);
                            int below = Math.round((top + PanelGeometry.CARD_TAG_H) * factor)
                                    - ink - (Math.round(10 * factor) - Math.round(factor));
                            assertTrue(above >= 0 && below >= above && below - above <= 1);
                            if (factor == 1f) assertEquals(3, above);
                        }
                    }
                }
            }
        } finally {
            ConfigManager.get().language = language;
        }
    }

    @Test void emptyCacheAndExpiredSamplesNeverReportFakeHits() {
        ClickGuiPerfMetrics.reset();
        ClickGuiPerfMetrics.sample(5_000_000, 1, 1);
        ClickGuiPerfMetrics.sample(1_000_000, 0, 3);
        assertEquals("GUI 3.00 ms · cache 25.0%", ClickGuiPerfMetrics.format());
        for (int i = 0; i < 120; i++) ClickGuiPerfMetrics.sample(2_000_000, 0, 0);
        assertEquals("GUI 2.00 ms · cache —", ClickGuiPerfMetrics.format());
        ClickGuiPerfMetrics.reset();
        assertEquals("GUI 0.00 ms · cache —", ClickGuiPerfMetrics.summary());
    }

    @Test void sidebarAndOverlayShareOneSearchUntilQueryOrVisibilityChanges() {
        var visits = new AtomicInteger();
        boolean[] visible = {true};
        var row = new BooleanSetting("needle", () -> true, value -> {}).visibleWhen(() -> {
            visits.incrementAndGet();
            return visible[0];
        });
        List<Feature> features = List.of(module(List.of(row)));
        var index = new SearchResult.Index();
        for (int i = 0; i < 120; i++) {
            assertEquals(1, index.update(features, "needle", 1).hits().size());
            assertEquals(features, index.update(features, "needle", 1).matches());
        }
        assertEquals(1, visits.get());
        visible[0] = false;
        assertTrue(index.update(features, "needle", 2).matches().isEmpty());
        assertTrue(index.hits().isEmpty());
        assertEquals(2, visits.get());
        assertEquals(features, index.update(features, "module", 2).matches());
        assertEquals(3, visits.get());
        assertSame(features, index.update(features, "   ", 2).matches());
        assertEquals(3, visits.get());
    }

    @Test void idleSettingsSkipMeasurementUntilEditRebuildOrResize() {
        var calls = new AtomicInteger();
        TextMeasurer measurer = (text, width) -> {
            calls.incrementAndGet();
            return new Size(60, 16);
        };
        // The regular header has fixed absolute dimensions and never calls the text measurer.
        var row = new V2CustomSetting(80, (box, palette) -> box.add(new Text("measured")));
        var page = new SettingsPage(module(List.of(row)), Ui2Theme.palette(), 700, 200);
        page.layout(measurer);
        int initial = calls.get();
        assertTrue(initial > 0);
        for (int i = 0; i < 120; i++) page.layout(measurer);
        assertEquals(initial, calls.get());
        ConfigManager.touch();
        page.layout(measurer);
        assertTrue(calls.get() > initial);
        int edited = calls.get();
        page.rebuild();
        page.layout(measurer);
        assertTrue(calls.get() > edited);
        int rebuilt = calls.get();
        page.bounds(750, 300);
        page.layout(measurer);
        assertTrue(calls.get() > rebuilt);
    }

    private static Feature module(List<Setting> rows) {
        return new Module("module", "module", Category.HUD, () -> true, ignored -> {}, rows);
    }
}
