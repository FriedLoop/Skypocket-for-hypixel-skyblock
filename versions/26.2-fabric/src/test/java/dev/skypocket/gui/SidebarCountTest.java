package dev.skypocket.gui;

import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.widget.WidgetPalette;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sidebar module counts: search predicate agreement with the card grid, and badge painting. */
class SidebarCountTest {
    private static final TextMeasurer MONO = (text, maxWidth) ->
            new Size(text.length() * 6f, 16f);

    private static final class TestFeature implements Feature {
        private final String id;
        private final String name;
        private final Category category;
        private final boolean skyBlockOnly;
        private final boolean wip;

        TestFeature(String id, String name, Category category, boolean skyBlockOnly, boolean wip) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.skyBlockOnly = skyBlockOnly;
            this.wip = wip;
        }

        @Override public String id() { return id; }
        @Override public String name() { return name; }
        @Override public String rawName() { return name; }
        @Override public Category category() { return category; }
        @Override public boolean skyBlockOnly() { return skyBlockOnly; }
        @Override public boolean wip() { return wip; }
        @Override public boolean isEnabled() { return true; }
        @Override public void setEnabled(boolean value) { }
        @Override public List<Setting> settings() { return List.of(); }
    }

    private static final List<Feature> FEATURES = List.of(
            new TestFeature("a", "Alpha", Category.HUD, false, false),
            new TestFeature("b", "Beta", Category.HUD, false, true),
            new TestFeature("c", "Gamma", Category.MINING, false, false),
            new TestFeature("d", "Delta", Category.VISIBILITY, true, false));

    @Test
    void totalCountsFollowCategories() {
        assertEquals(4, PanelGeometry.countFeatures(Category.ALL, "", FEATURES));
        assertEquals(2, PanelGeometry.countFeatures(Category.HUD, "", FEATURES));
        assertEquals(1, PanelGeometry.countFeatures(Category.MINING, "", FEATURES));
        assertEquals(1, PanelGeometry.countFeatures(Category.VISIBILITY, "", FEATURES));
        assertEquals(0, PanelGeometry.countFeatures(Category.COMBAT, "", FEATURES));
    }

    @Test
    void searchCountsMatchFilteredFeatures() {
        assertEquals(1, PanelGeometry.countFeatures(Category.HUD, "alpha", FEATURES));
        assertEquals(1, PanelGeometry.countFeatures(Category.HUD, "  ALPHA ", FEATURES));
        // Card tag matches: WIP on Beta, SKB on Delta, category code MIN on Gamma.
        assertEquals(1, PanelGeometry.countFeatures(Category.HUD, "wip", FEATURES));
        assertEquals(0, PanelGeometry.countFeatures(Category.HUD, "skb", FEATURES));
        assertEquals(1, PanelGeometry.countFeatures(Category.VISIBILITY, "skb", FEATURES));
        assertEquals(1, PanelGeometry.countFeatures(Category.MINING, "min", FEATURES));
        assertEquals(0, PanelGeometry.countFeatures(Category.HUD, "zzz", FEATURES));

        List<Feature> visible = PanelGeometry.visibleFeatures(
                new PanelView(null, Category.HUD, "wip", FEATURES));
        assertEquals(visible.size(), PanelGeometry.countFeatures(Category.HUD, "wip", FEATURES),
                "the badge and the grid must agree about what a query matches");
    }

    private record Fill(Rect rect, float radius, int color) {
    }

    private record RawText(String text, float x, float y, int color) {
    }

    private static final class RecordingPainter implements UiPainter {
        final List<Fill> fills = new ArrayList<>();
        final List<RawText> rawTexts = new ArrayList<>();

        @Override public void fill(Rect rect, int color) { fills.add(new Fill(rect, 0f, color)); }

        @Override
        public void fillRounded(Rect rect, float radius, int color) {
            fills.add(new Fill(rect, radius, color));
        }

        @Override public void outline(Rect rect, int color) { }

        @Override public void text(String text, float x, float y, int color) { }

        @Override
        public void textWeighted(String text, float x, float y, int color, float scale,
                                 TextWeight weight) {
            rawTexts.add(new RawText(text, x, y, color));
        }

        @Override public float textWidth(String text) { return text.length() * 6f; }

        @Override public float lineHeight() { return 16f; }

        @Override public void pushClip(Rect rect) { }

        @Override public void popClip() { }
    }

    @Test void sectionHeadingUsesPrimaryWithoutInputOrBadge() {
        var heading = new SidebarRow.Heading("HUD", true);
        LayoutEngine.layout(heading, 290f, 34f, MONO);
        var painter = new RecordingPainter();
        heading.paint(painter);
        assertEquals(false, heading.acceptsPointer());
        assertEquals(0, painter.fills.size());
        assertEquals(1, painter.rawTexts.size());
        assertEquals(dev.skypocket.gui.theme.GuiTheme.current().primary(), painter.rawTexts.getFirst().color());
    }

    private static SidebarRow row() {
        SidebarRow row = new SidebarRow(Category.HUD, 0f, false, () -> { }, WidgetPalette.DARK);
        LayoutEngine.layout(row, 290f, 44f, MONO);
        return row;
    }

    @Test
    void badgeIsRightAlignedAndSizedForTwoDigits() {
        SidebarRow row = row();
        row.setCount(8, false);
        RecordingPainter painter = new RecordingPainter();
        row.paint(painter);

        float scale = 0.8f;
        float textW = painter.textWidth("00") * scale;
        Fill bg = painter.fills.get(0);
        assertEquals(290f - 25f, bg.rect().right(), 0.001f, "right-aligned in the row");
        assertEquals(textW + 8f, bg.rect().width(), 0.001f);
        assertEquals(painter.lineHeight() * scale + 4f, bg.rect().height(), 0.001f);
        assertEquals(ClickGuiStyle.controlRadius(), bg.radius(), 0.001f);
        assertEquals((ClickGuiStyle.text() & 0x00FFFFFF) | (0x14 << 24), bg.color(),
                "normal badge background is a low-opacity neutral chip, not a button surface");

        RawText text = painter.rawTexts.get(0);
        assertEquals("08", text.text());
        assertEquals(ClickGuiStyle.textDim(), text.color(), "normal content is textSecondary");
        assertEquals(bg.rect().x() + (bg.rect().width()
                        - painter.textWidth("08") * scale) / 2f,
                text.x(), 0.001f, "content is horizontally centred in the background");
        float scaledLine = painter.lineHeight() * scale;
        assertEquals((44f - scaledLine) / 2f + scaledLine / 12f, text.y(), 0.001f,
                "content is nudged down so the ink, not just the line box, is vertically centred");
    }

    @Test
    void searchingHighlightsOnlyMatchingCategories() {
        SidebarRow row = row();
        row.setCount(2, true);
        RecordingPainter hit = new RecordingPainter();
        row.paint(hit);
        assertEquals((ClickGuiStyle.text() & 0x00FFFFFF) | (0x14 << 24),
                hit.fills.get(0).color(), "searching does not change the badge background");
        assertEquals("02", hit.rawTexts.get(0).text());
        assertEquals(ClickGuiStyle.accent(), hit.rawTexts.get(0).color());

        row.setCount(0, true);
        RecordingPainter miss = new RecordingPainter();
        row.paint(miss);
        assertEquals(0, miss.fills.size(),
                "a zero-match badge in a search drops its background to stay quiet");
        assertEquals("00", miss.rawTexts.get(0).text());
        assertEquals((ClickGuiStyle.textDim() & 0x00FFFFFF) | (0x66 << 24),
                miss.rawTexts.get(0).color());
    }
}
