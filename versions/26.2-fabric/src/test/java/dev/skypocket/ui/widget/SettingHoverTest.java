package dev.skypocket.ui.widget;

import dev.skypocket.ui.*;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.PointerEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SettingHoverTest {
    private static final WidgetPalette COLORS = WidgetPalette.DARK;
    private static final Style STYLE = Style.builder().width(400f).height(40f).build();

    private record Label(String value, float x, float y, int color, TextWeight weight) {}

    private static class Recorder implements UiPainter {
        final List<Integer> fills = new ArrayList<>();
        final List<Integer> fillLayers = new ArrayList<>();
        final List<Label> labels = new ArrayList<>();
        int layer;
        @Override public void nextLayer() { layer++; }
        public void fill(Rect rect, int color) {
            fills.add(color);
            fillLayers.add(layer);
        }
        public void outline(Rect rect, int color) {}
        public void text(String text, float x, float y, int color) {
            labels.add(new Label(text, x, y, color, TextWeight.MEDIUM));
        }
        public void textWeighted(String text, float x, float y, int color, float scale, TextWeight weight) {
            labels.add(new Label(text, x, y, color, weight));
        }
        public float textWidth(String text) { return text.length() * 8f; }
        public float lineHeight() { return 18f; }
        public void pushClip(Rect rect) {}
        public void popClip() {}
    }

    private List<Integer> fills(Control widget) {
        Recorder p = new Recorder();
        widget.paint(p);
        return p.fills;
    }

    @Test void actionHighlightPrecedesTheButtonInBothLivePassesButNeverSplitsTheBake() {
        Button button = new Button("Restore", () -> {}, Style.builder()
                .position(Style.Position.ABSOLUTE).right(0f).top(4f).width(90f).height(32f).build(), COLORS);
        var row = new ActionRow(() -> "Reset to Defaults", button, STYLE, COLORS);
        LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
        var input = new InputRouter(row);
        for (int x : new int[]{15, 380}) {
            input.pointerMove(PointerEvent.move(x, 15, 0));
            try {
                Control.neutralPaint(true);
                var bake = new Recorder();
                row.paint(bake);
                button.paint(bake);
                assertEquals(List.of(0), bake.fillLayers);
                Control.neutralPaint(false);
                for (boolean overlay : new boolean[]{false, true}) {
                    Control.overlayPaint(overlay);
                    var live = new Recorder();
                    row.paint(live);
                    button.paint(live);
                    assertEquals(List.of(COLORS.background(), x == 15 ? COLORS.field() : COLORS.hover()), live.fills);
                    assertEquals(List.of(0, 1), live.fillLayers);
                    assertEquals(bake.labels, live.labels);
                }
            } finally {
                Control.neutralPaint(false);
                Control.overlayPaint(false);
            }
        }
    }

    @Test void soundFieldHighlightsOnlyOnHoverAndOnlyPlayMovesOnePixel() {
        var model = new SoundPickerModel(List.of("minecraft:ui.test"), List.of(), false, false);
        var boxes = new ArrayList<Rect>();
        var preview = new SoundBrowser.Preview() {
            SoundBrowser.Indicator icon = SoundBrowser.Indicator.PLAY;
            public void toggle(String id) {}
            public void stop() {}
            public SoundBrowser.Indicator indicator(String id) { return icon; }
            public String message(String id) { return "error"; }
        };
        var labels = new SoundBrowser.Labels("Sound", "Search", "Custom", "SkyPocket", "Native", "Mods",
                "Empty", "Missing", "Loading", "Failed");
        var picker = new SoundPicker(labels, () -> "minecraft:ui.test", id -> {}, () -> model, () -> {},
                () -> null, COLORS, COLORS, preview, (p, icon, box, color) -> boxes.add(box));
        picker.syncCatalog();
        LayoutEngine.layout(picker, 400, 40, (text, width) -> new Size(10, 18));
        var button = (Control) picker.children().getFirst();
        var input = new InputRouter(picker);
        assertFalse(PaintPass.collectDynamic(picker).contains(picker));
        assertTrue(PaintPass.collectDynamic(picker).contains(button));
        try {
            Control.overlayPaint(true);
            input.focus(picker);
            assertEquals(List.of(COLORS.field()), fills(picker));
            input.pointerMove(PointerEvent.move(20, 15, 0));
            assertEquals(List.of(COLORS.background(), COLORS.hover()), fills(picker));
            input.pointerMove(PointerEvent.move(374, 15, 0));
            assertEquals(List.of(COLORS.field()), fills(picker));
            assertEquals(List.of(COLORS.hover()), fills(button));
            preview.icon = SoundBrowser.Indicator.STOP;
            fills(button);
            assertEquals(1f, boxes.getFirst().x() - boxes.getLast().x());
            assertEquals(boxes.getFirst().y(), boxes.getLast().y());
            assertEquals(32f, button.bounds().width());
            assertFalse(picker.syncCatalog());
            preview.icon = SoundBrowser.Indicator.ERROR;
            assertTrue(picker.syncCatalog());
            assertFalse(picker.syncCatalog());
            preview.icon = SoundBrowser.Indicator.PLAY;
            assertTrue(picker.syncCatalog());
        } finally {
            Control.overlayPaint(false);
        }
    }

    @Test void spaceActivatesSharedControlsButDigitThreeDoesNot() {
        var dropdown = new Dropdown("Choice", List.of("A"), () -> 0, i -> {}, STYLE, COLORS);
        var color = new ColorField("Color", () -> -1, v -> {}, "Close", STYLE, COLORS);
        var clicks = new ArrayList<String>();
        var button = new Button("Test", () -> clicks.add("clicked"), STYLE, COLORS);
        for (Control control : List.of(dropdown, color, button)) {
            var input = new InputRouter(control);
            input.focus(control);
            input.keyDown(dev.skypocket.ui.mc.InputBridge.toKernel(new net.minecraft.client.input.KeyEvent(
                    com.mojang.blaze3d.platform.InputConstants.KEY_3, 0, 0), true));
        }
        assertFalse(dropdown.isOpen());
        assertFalse(color.isOpen());
        assertTrue(clicks.isEmpty());
        for (Control control : List.of(dropdown, color, button)) {
            var input = new InputRouter(control);
            input.focus(control);
            input.keyDown(dev.skypocket.ui.mc.InputBridge.toKernel(new net.minecraft.client.input.KeyEvent(
                    com.mojang.blaze3d.platform.InputConstants.KEY_SPACE, 0, 0), true));
        }
        assertTrue(dropdown.isOpen());
        assertTrue(color.isOpen());
        assertEquals(1, clicks.size());
    }

    @Test void hoverPreservesLabelMetricsAndBrightensMutedText() {
        for (String name : List.of("Phase Marker Color", "标记颜色")) {
            var field = new ColorField(name, () -> -1, v -> {}, "Close", STYLE, COLORS).flat(true);
            var toggle = new Switch(name, () -> false, v -> {}, STYLE, COLORS).flat(true);
            for (Control control : List.of(field, toggle)) {
                LayoutEngine.layout(control, 400, 40, (text, width) -> new Size(10, 18));
                var idle = new Recorder();
                control.paint(idle);
                var label = idle.labels.getFirst();
                assertEquals(control == toggle ? COLORS.muted() : COLORS.text(), label.color());
                assertEquals(TextWeight.MEDIUM, label.weight());
                control.onHoverChanged(true);
                var live = new Recorder();
                control.paint(live);
                assertEquals(new Label(name, label.x(), label.y(), COLORS.text(), TextWeight.MEDIUM),
                        live.labels.getFirst());
                assertEquals(COLORS.background(), live.fills.getFirst());
            }
        }
    }

    @Test void settingsHighlightTheWholeRowOnlyInLivePaint() {
        for (Control row : List.of(new Dropdown("Mode", List.of("One"), () -> 0, i -> {}, STYLE, COLORS),
                new TextField("", "Name", STYLE, COLORS).labelOutside(true),
                new Switch("Enabled", () -> true, v -> {}, STYLE, COLORS).flat(true))) {
            LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
            row.onHoverChanged(true);
            assertEquals(COLORS.background(), fills(row).getFirst(), row.getClass().getName());
            try {
                Control.neutralPaint(true);
                assertFalse(fills(row).contains(COLORS.background()));
            } finally {
                Control.neutralPaint(false);
            }
        }
    }

    @Test void actionRowHighlightsOverLabelAndButtonButOnlyButtonRuns() {
        int[] calls = {0};
        Button button = new Button("Reset", () -> calls[0]++, Style.builder()
                .position(Style.Position.ABSOLUTE).right(0f).width(80f).height(40f).build(), COLORS);
        var row = new ActionRow(() -> "Defaults", button, STYLE, COLORS);
        LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
        var input = new InputRouter(row);
        for (int x : new int[]{15, 230, 380}) {
            var point = new PointerEvent(x, 15, 0, 0);
            input.pointerMove(point);
            assertTrue(PaintPass.collectDynamic(row).contains(row));
            input.pointerDown(point);
            input.pointerUp(point);
            assertEquals(x == 380 ? 1 : 0, calls[0]);
        }
        input.pointerMove(PointerEvent.move(-1, -1, 0));
        assertFalse(PaintPass.collectDynamic(row).contains(row));
    }

    @Test void hoveredSegmentedChoiceKeepsItsSelection() {
        var choice = new Segmented(List.of("A", "B"), () -> 0, i -> {}, STYLE, COLORS);
        choice.onHoverChanged(true);
        assertEquals(COLORS.background(), fills(choice).getFirst());
        assertTrue(fills(choice).contains(COLORS.accent()));
    }

    @Test void hoveredButtonsKeepFocusAndDoNotBakeHover() {
        Button button = new Button("Go", () -> {}, STYLE, COLORS);
        button.onHoverChanged(true);
        button.onFocusChanged(true);
        assertEquals(COLORS.hover(), fills(button).getLast());
        try {
            Control.neutralPaint(true);
            assertEquals(List.of(COLORS.background()), fills(button));
        } finally {
            Control.neutralPaint(false);
        }
        button.onPointerDown(new PointerEvent(5, 5, 0, 0));
        assertEquals(COLORS.pressed(), fills(button).getLast());
    }
}
