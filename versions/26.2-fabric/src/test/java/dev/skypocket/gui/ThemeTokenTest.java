package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.gui.theme.GuiTheme;
import dev.skypocket.gui.theme.ThemeStore;
import dev.skypocket.ui.*;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.*;
import dev.skypocket.util.GuiMetrics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ThemeTokenTest {
    private final GuiTheme original = GuiTheme.current();
    private final GuiMetrics metrics = GuiMetrics.current();
    private static final Style ROW = Style.builder().width(380).height(40).build();

    @AfterEach void restore() {
        ThemeStore.apply(original, metrics);
    }

    private static Stream<UiElement> tree(UiElement node) {
        return Stream.concat(Stream.of(node), node.children().stream().flatMap(ThemeTokenTest::tree));
    }

    private static <T> T first(UiElement node, Class<T> type) {
        return tree(node).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static class Probe implements UiPainter {
        int color;
        float radius, shadow;
        final List<Integer> colors = new ArrayList<>();
        public void fill(Rect rect, int color) { colors.add(color); }
        public void surface(Rect rect, float radius, int fill, int border) {
            this.color = fill;
            this.radius = radius;
            colors.add(fill);
        }
        public void shadow(Rect rect, float radius) { shadow = radius; }
        public void outline(Rect rect, int color) {}
        public void text(String label, float x, float y, int color) { colors.add(color); }
        public float textWidth(String label) { return label.length() * 8f; }
        public float lineHeight() { return 18; }
        public void pushClip(Rect rect) {}
        public void popClip() {}
    }

    @Test void dropdownInheritsPopupInputSelectionAndScrollColors() {
        for (var theme : List.of(GuiTheme.DARK, GuiTheme.LIGHT,
                ThemeStore.withColor(GuiTheme.LIGHT, "field", 0xFFE1DEAB))) {
            ThemeStore.apply(theme, new GuiMetrics(13, 3));
            var palette = Ui2Theme.palette();
            var menu = new Dropdown("Menu", IntStream.range(0, 16).mapToObj(Integer::toString).toList(),
                    () -> 0, i -> {}, ROW, palette, "Search");
            LayoutEngine.layout(menu, 380, 40, (text, width) -> new Size(10, 18));
            menu.open();
            menu.layoutPopup((text, width) -> new Size(10, 18), 500, 600);
            var probe = new Probe();
            first(menu.popup(), Card.class).paint(probe);
            assertEquals(theme.popup(), probe.color);
            assertEquals(13, probe.radius);
            assertEquals(13, probe.shadow);
            var search = first(menu.popup(), TextField.class);
            search.onFocusChanged(true);
            search.text("A").selectAll();
            search.paint(probe);
            assertEquals(theme.field(), probe.color);
            assertEquals(3, probe.radius);
            assertTrue(probe.colors.contains(theme.textPrimary()));
            assertTrue(probe.colors.contains(palette.selection()));
            var list = (Control) menu.popup().children().getLast();
            list.paint(probe);
            assertTrue(probe.colors.contains(palette.scrollbarTrack()));
            assertTrue(probe.colors.contains(palette.scrollbarThumb()));
        }
    }

    @Test void popupAlphaAndSurfaceAreIndependent() {
        int popup = 0x81456789;
        GuiTheme.use(ThemeStore.withColor(GuiTheme.DARK, "popup", popup));
        var palette = Ui2Theme.palette();
        var probe = new Probe();
        var picker = new ColorField("Color", () -> -1, v -> {}, "Close", ROW, palette);
        first(picker.popup(), Card.class).paint(probe);
        assertEquals(popup, probe.color);
        assertEquals(popup, Ui2Theme.floatingPalette().surface());
        assertEquals(popup, palette.menuRows().surface());
        assertEquals(0, palette.menuRows().background());
        assertEquals(GuiTheme.DARK.surface(), palette.surface());
        assertEquals(0xF4292929, ClickGuiStyle.cardFloat());
        GuiTheme.use(ThemeStore.withColor(GuiTheme.current(), "surface", 0xFF112233));
        assertEquals(popup, ClickGuiStyle.popup());
        assertEquals(0xF4112233, ClickGuiStyle.cardFloat());
    }

    @Test void switchOffIsIsolatedFromSliderGridAndDropdown() {
        for (var theme : List.of(GuiTheme.DARK, GuiTheme.LIGHT)) {
            GuiTheme.use(theme);
            var before = Ui2Theme.palette();
            GuiTheme.use(ThemeStore.withColor(theme, "switchOff", 0xFFFF00FF));
            var after = Ui2Theme.palette();
            assertEquals(0xFFFF00FF, after.switchOff());
            assertEquals(before.outline(), after.outline());
            assertEquals(before.sliderTrack(), after.sliderTrack());
            assertEquals(before.scrollbarTrack(), after.scrollbarTrack());
            var probe = new Probe();
            var slider = new Slider("S", 0, 1, () -> 0.5, x -> {}, "%.1f", ROW, after);
            LayoutEngine.layout(slider, 380, 40, (text, width) -> new Size(10, 18));
            slider.paint(probe);
            assertTrue(probe.colors.contains(after.sliderTrack()));
            assertFalse(probe.colors.contains(after.switchOff()));
        }
    }

    @Test void onlyNumericSubfieldsUseFieldInner() {
        GuiTheme.use(ThemeStore.withColor(GuiTheme.LIGHT, "fieldInner", 0xFFA23DF9));
        var palette = Ui2Theme.palette();
        var probe = new Probe();
        new TextField("", ROW, palette).paint(probe);
        assertEquals(GuiTheme.LIGHT.field(), probe.color);
        new Slider("S", 0, 1, () -> 0.5, x -> {}, "%.1f", ROW, palette).paint(probe);
        assertEquals(0xFFA23DF9, probe.color);
        var editor = new ColorEditor(() -> 0xFF123456, x -> {}, palette, false);
        var fields = tree(editor).filter(TextField.class::isInstance).map(TextField.class::cast).toList();
        assertEquals(5, fields.size());
        for (var field : fields) {
            field.paint(probe);
            assertEquals(0xFFA23DF9, probe.color);
        }
    }

    @Test void controlAndContainerRadiiAreIndependentInBothDirections() {
        for (var m : List.of(new GuiMetrics(0, 16), new GuiMetrics(16, 0))) {
            GuiMetrics.use(m);
            var probe = new Probe();
            var palette = Ui2Theme.palette();
            for (var p : List.of(palette, Ui2Theme.floatingPalette(), palette.menuRows())) {
                new Card(ROW, p).paint(probe);
                assertEquals(m.cardRadius(), probe.radius);
                assertEquals(m.cardRadius(), probe.shadow);
                new Button("Go", () -> {}, ROW, p).paint(probe);
                assertEquals(m.controlRadius(), probe.radius);
            }
        }
    }

    @Test void drawerUpdatesInPlaceWithoutLosingScrollDraftOrDrag() {
        ThemeStore.apply(GuiTheme.DARK, GuiMetrics.DEFAULT);
        var drawer = new DevDrawer();
        var root = drawer.ensureLayout(490);
        var tokens = tree(root).filter(TokenRow.class::isInstance).map(TokenRow.class::cast).toList();
        assertEquals(ThemeStore.colorNames().size() - 1 + ThemeStore.metricNames().size(), tokens.size());
        var click = new PointerEvent(12, 12, 0, 0);
        tokens.getFirst().onPointerDown(click);
        tokens.getFirst().onPointerUp(click);
        root = drawer.ensureLayout(490);
        var scroll = first(root, ScrollView.class);
        scroll.scrollTo(40);
        float offset = scroll.scrollY();
        assertTrue(offset > 0);
        var field = first(root, TextField.class);
        field.onFocusChanged(true);
        field.text("AB");
        ThemeStore.apply(GuiTheme.LIGHT, new GuiMetrics(5, 12));
        assertSame(root, drawer.ensureLayout(490));
        assertSame(field, first(root, TextField.class));
        assertEquals(offset, scroll.scrollY());
        assertTrue(field.isFocused());
        assertEquals("AB", field.text());
        var probe = new Probe();
        first(root, Card.class).paint(probe);
        assertEquals(GuiTheme.LIGHT.popup(), probe.color);
        assertEquals(5, probe.radius);
        field.paint(probe);
        assertEquals(GuiTheme.LIGHT.fieldInner(), probe.color);
        assertEquals(12, probe.radius);
        field.onFocusChanged(false);
        var picker = first(root, ColorPickerPanel.class);
        float x = picker.visualX(), y = picker.visualY();
        assertTrue(picker.onPointerDown(new PointerEvent(x + 20, y + 20, 0, 0)));
        int before = GuiTheme.current().window();
        assertSame(root, drawer.ensureLayout(490));
        assertTrue(picker.onPointerMove(PointerEvent.move(x + 90, y + 90, 0)));
        assertNotEquals(before, GuiTheme.current().window());
        picker.onPointerUp(click);
    }
}
