package dev.skypocket.ui.widget;

import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.TextInputEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ColorEditorTest {
    private static final TextMeasurer FONT = (s, w) -> new Size(s.length() * 13f, 18f);
    private final AtomicInteger color = new AtomicInteger(0x80FF0000);
    private int writes;
    private final ColorEditor editor = new ColorEditor(color::get, this::write, WidgetPalette.DARK, false);
    private final InputRouter input = new InputRouter(editor);

    private void write(int next) {
        color.set(next);
        writes++;
    }

    private static List<TextField> fields(ColorEditor editor) {
        return editor.children().stream().filter(TextField.class::isInstance).map(TextField.class::cast).toList();
    }

    private static List<String> values(ColorEditor editor) {
        return fields(editor).stream().map(TextField::text).toList();
    }

    private void replace(int index, String text) {
        var field = fields(editor).get(index);
        input.focus(field);
        field.selectAll();
        input.textInput(new TextInputEvent(text));
    }

    @Test void drawerFieldsFitAndPanelDragUpdatesBeforeRelease() {
        LayoutEngine.layout(editor, 385, 148, FONT);
        assertEquals(385, ColorEditor.CONTENT_W);
        assertEquals(148, ColorEditor.CONTENT_H);
        assertEquals(5, fields(editor).size());
        for (var field : fields(editor)) {
            assertEquals(128f, field.bounds().width());
            assertTrue(field.bounds().right() < ColorPickerPanel.PRESET_X);
            assertTrue(field.bounds().bottom() <= 148);
        }
        assertTrue(ColorPickerPanel.PRESET_X + 2 * ColorPickerPanel.PRESET_W
                + ColorPickerPanel.PRESET_GAP <= ColorEditor.CONTENT_W);
        input.pointerDown(new PointerEvent(74, 74, 0, 0));
        assertEquals(List.of("804040", "128", "64", "64", "128"), values(editor));
        input.pointerMove(PointerEvent.move(140, 8, 0));
        assertEquals(List.of("FF0000", "255", "0", "0", "128"), values(editor));
        input.pointerUp(new PointerEvent(140, 8, 0, 0));
        click(150, 52); // hue 120
        assertEquals("00FF00", values(editor).getFirst());
        click(180, 8);
        assertEquals(0x0000FF00, color.get());
        assertEquals("0", values(editor).getLast());
        click(362, 49); // orange, second preset column
        assertEquals(List.of("FF8000", "255", "128", "0", "0"), values(editor));
    }

    private void click(float x, float y) {
        var event = new PointerEvent(x, y, 0, 0);
        input.pointerDown(event);
        input.pointerUp(event);
    }

    @Test void textUpdatesSiblingsAndPickerWithoutLosingAlphaOrFocus() {
        LayoutEngine.layout(editor, 385, 148, FONT);
        replace(0, "#00ff00");
        assertEquals(0x8000FF00, color.get());
        assertEquals(List.of("#00ff00", "0", "255", "0", "128"), values(editor));
        click(74, 74); // new green hue retained by the square
        assertEquals(0x80408040, color.get());
        replace(1, "999");
        assertEquals("FF8040", values(editor).getFirst());
        assertEquals("999", values(editor).get(1));
        replace(2, "-1");
        replace(3, "255");
        replace(4, "42");
        assertEquals(0x2AFF00FF, color.get());
        assertEquals(List.of("FF00FF", "255", "0", "255", "42"), values(editor));
    }

    @Test void incompleteAndInvalidInputResetsOnBlurAndSyncNeverWrites() {
        for (String draft : List.of("#E7", "GGGGGG", "-12345", "FFFFFFF")) {
            replace(0, draft);
            editor.syncFields();
            assertEquals(draft, values(editor).getFirst());
            input.focus(null);
            editor.syncFields();
            assertEquals("FF0000", values(editor).getFirst());
        }
        replace(1, "abc");
        color.set(0xFFFFFFFF);
        editor.syncFields();
        assertEquals(List.of("FFFFFF", "abc", "255", "255", "255"), values(editor));
        input.focus(null);
        editor.syncFields();
        assertEquals("255", values(editor).get(1));
        replace(0, "ffffff");
        input.focus(null);
        editor.syncFields();
        assertEquals("FFFFFF", values(editor).getFirst());
        assertEquals(0, writes);
    }

    @Test void popupUsesSameEditorAndHitsShiftedFieldsAndPresets() {
        var row = new ColorField("Color", color::get, this::write, "", Style.DEFAULT, WidgetPalette.DARK);
        LayoutEngine.layout(row, 456, 40, FONT);
        row.open();
        row.layoutPopup(FONT, 456, 240);
        var popup = row.popup();
        var shared = assertInstanceOf(ColorEditor.class, popup.children().getFirst());
        assertEquals(385f, popup.bounds().width());
        assertTrue(popup.offsetY() + popup.bounds().height() <= 240);
        var router = new InputRouter(row);
        router.addLayer(popup);
        router.pointerDown(new PointerEvent(popup.offsetX() + 320, popup.offsetY() + 15, 0, 0));
        assertSame(fields(shared).getFirst(), router.focused());
        router.pointerUp(new PointerEvent(popup.offsetX() + 320, popup.offsetY() + 15, 0, 0));
        router.pointerDown(new PointerEvent(popup.offsetX() + 364, popup.offsetY() + 49, 0, 0));
        assertEquals(0x80FF8000, color.get());
        router.pointerUp(new PointerEvent(popup.offsetX() + 364, popup.offsetY() + 49, 0, 0));
        color.set(0xFEABCDEF);
        row.syncBeforePaint();
        assertEquals(List.of("ABCDEF", "171", "205", "239", "254"), values(shared));
        assertEquals(1, writes);
    }
}
