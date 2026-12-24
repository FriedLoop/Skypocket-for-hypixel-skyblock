package dev.skypocket.ui.widget;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.i18n.Localization;
import dev.skypocket.ui.*;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.PreeditEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextFieldRawWidthTest {
    private static final String INPUT = "掉落物发光";
    private static final WidgetPalette COLORS = WidgetPalette.DARK;
    private static final TextMeasurer FONT = (s, max) -> new Size(s.length() * 10, 18);
    private String language;

    @BeforeEach void install() {
        language = ConfigManager.get().language;
        ConfigManager.get().language = "en_us";
        UiPlatform.install(FONT, Localization::auto, null, null);
    }

    @AfterEach void restore() {
        UiPlatform.install(null, null, null);
        ConfigManager.get().language = language;
    }

    private static class Recorder implements UiPainter {
        final List<String> labels = new ArrayList<>();
        final List<String> raw = new ArrayList<>();
        final List<Float> positions = new ArrayList<>();
        Rect selection, underline;
        public void fill(Rect rect, int color) {
            if (color == COLORS.selection()) selection = rect;
            if (color == COLORS.accent() && rect.height() == 1) underline = rect;
        }
        public void outline(Rect rect, int color) {}
        public void text(String value, float x, float y, int color) { labels.add(Localization.auto(value)); }
        public void textRaw(String value, float x, float y, int color) {
            raw.add(value);
            positions.add(x);
        }
        public float textWidth(String text) { return UiPlatform.textWidth(text); }
        public float textWidthRaw(String text) { return UiPlatform.textWidthRaw(text); }
        public float lineHeight() { return 18; }
        public void pushClip(Rect rect) {}
        public void popClip() {}
    }

    private TextField field(int width, String label) {
        var field = new TextField("设置", label, Style.builder().width(width).height(40).build(), COLORS);
        LayoutEngine.layout(field, width, 40, FONT);
        field.onFocusChanged(true);
        return field;
    }

    @Test void selectionScrollAndPointerUseLiteralGlyphs() {
        var field = field(80, null).leadingInset(10).text(INPUT);
        field.selectAll();
        var painter = new Recorder();
        field.paint(painter);
        assertEquals(List.of(INPUT), painter.raw);
        assertEquals(50f, painter.selection.width());
        // 48 units available after padding and icon. Only two units should scroll away.
        assertEquals(19f, painter.positions.getFirst());
        field.onPointerDown(new PointerEvent(69, 15, 0, 0));
        assertEquals(INPUT.length(), field.cursor());
        field.onPointerMove(PointerEvent.move(39, 15, 0));
        assertEquals(2, field.cursor());
        field.paint(painter);
        assertEquals(30f, painter.selection.width());
    }

    @Test void compositionUsesRawWidthWhileLabelsAndPlaceholderTranslate() {
        var field = field(400, "设置");
        var painter = new Recorder();
        field.paint(painter);
        assertEquals(List.of("Settings", "Settings"), painter.labels);
        field.text(INPUT);
        field.onPreedit(new PreeditEvent("设置", 2));
        field.paint(painter);
        assertEquals(List.of(INPUT, "设置"), painter.raw);
        assertEquals(11f + 80f + 3f, painter.positions.getFirst());
        assertEquals(painter.positions.getFirst() + 50f, painter.positions.getLast());
        assertEquals(painter.positions.getLast(), painter.underline.x());
        assertEquals(20f, painter.underline.width());
    }
}
