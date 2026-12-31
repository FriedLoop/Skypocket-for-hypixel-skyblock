package dev.skypocket.gui.crosshair;

import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.CrosshairStore;
import dev.skypocket.gui.setting.V2CustomSetting;
import dev.skypocket.ui.*;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class CrosshairPanelTest implements V2CustomSetting.Host {
    @TempDir Path dir;
    final ModConfig cfg = new ModConfig();
    final CrosshairPresetPanel panel = new CrosshairPresetPanel(() -> new CrosshairStore(dir));
    final TextMeasurer measure = (text, width) -> new Size(text.length() * 9, 18);
    float width = 952;
    Box root;
    InputRouter input;
    V2CustomSetting.Dialog dialog;
    public float contentWidth() { return width; }
    public void dialog(V2CustomSetting.Dialog d) { dialog = d; }
    public void focus(UiElement field) { input.focus(field); }
    public void rebuild() {
        root = new Box(Style.DEFAULT);
        panel.build(cfg, root, WidgetPalette.DARK, this);
        LayoutEngine.layout(root, width, 920, measure);
        input = new InputRouter(root);
        input.addLayer(dialog.popup());
    }

    private void click(UiElement target, int button) {
        var b = target.bounds();
        var e = new PointerEvent(b.x() + b.width()/2 + target.ancestorOffsetX(),
                b.y() + b.height()/2 + target.ancestorOffsetY(), button, 0);
        input.pointerDown(e);
        input.pointerUp(e);
    }

    private void check(UiElement node) {
        var b = node.bounds();
        assertTrue(b.width() > 0 && b.height() > 0 && b.x() >= -1 && b.right() <= width + 1,
                node.getClass() + " " + b + " at " + width);
        for (var child : node.children()) {
            assertTrue(child.bounds().bottom() <= b.bottom() + 1, child.bounds() + " exceeds " + b);
            check(child);
        }
    }

    @Test void threeColumnsAndNarrowStackStayWithinPage() {
        for (int w : new int[]{346, 540, 700, 730, 800, 952}) {
            width = w;
            rebuild();
            check(root);
            assertEquals(w >= 730 ? 3 : 2, root.children().getFirst().children().size());
        }
    }

    @Test void saveDialogAcceptsLiteralInputAndDeleteRequiresConfirmation() {
        rebuild();
        click(root.children().getLast().children().getLast(), 0);
        assertTrue(dialog.isOpen());
        dialog.layoutPopup(measure, width, 600);
        var name = assertInstanceOf(TextField.class, input.focused());
        name.text("设置");
        assertTrue(dialog.keyDown(new KeyEvent(Keys.ENTER, 0, 0, true)));
        assertTrue(Files.exists(dir.resolve("设置.json")));
        var library = root.children().getFirst().children().getLast();
        var tile = library.children().get(1).children().getFirst();
        click(tile, 1);
        assertTrue(dialog.isOpen());
        dialog.layoutPopup(measure, width, 600);
        click(dialog.popup().children().getLast(), 0);
        assertTrue(Files.exists(dir.resolve("设置.json")));
        dialog.layoutPopup(measure, width, 600);
        click(dialog.popup().children().getLast().children().getLast(), 0);
        assertFalse(Files.exists(dir.resolve("设置.json")));
    }

    @Test void hoverOnlyChangesPreviewAndNamesRemainLiteralInEnglish() {
        var config = dev.skypocket.config.ConfigManager.get();
        String old = config.language;
        try {
            config.language = "en_us";
            rebuild();
            var top = root.children().getFirst();
            var preview = (CrosshairPreview) top.children().get(1).children().getFirst();
            var tile = top.children().getLast().children().get(1).children().getFirst();
            var before = cfg.crosshairBlock.crosshairGrid.clone();
            tile.onHoverChanged(true);
            assertEquals("Classic cross", CrosshairPresetPanel.title(preview.preview()));
            var user = new CrosshairStore.Entry("设置", false, preview.preview().preset());
            assertEquals("设置", CrosshairPresetPanel.title(user));
            assertArrayEquals(before, cfg.crosshairBlock.crosshairGrid);
            assertEquals("", cfg.crosshairBlock.crosshairPresetKey);
            tile.onHoverChanged(false);
            assertNull(preview.preview());
        } finally {
            config.language = old;
        }
    }

    @Test void reopenFindsCurrentPageAndCopyDoesNotChangeActiveDesign() throws Exception {
        var store = new CrosshairStore(dir);
        for (int i = 0; i < 18; i++)
            store.save(dev.skypocket.crosshair.CrosshairPreset.fromConfig("slot" + i, cfg), null);
        cfg.crosshairBlock.crosshairPresetKey = "user:slot9";
        rebuild();
        var gallery = root.children().getFirst().children().getLast();
        // 8 built-ins + 18 files, 9 visible tiles per page. slot9 sorts last.
        var last = gallery.children().get(3).children().get(1);
        click(last, 1);
        assertTrue(dialog.isOpen());
        dialog.layoutPopup(measure, width, 600);
        click(dialog.popup().children().get(2), 0);
        var field = assertInstanceOf(TextField.class, input.focused());
        field.text("copy");
        dialog.keyDown(new KeyEvent(Keys.ENTER, 0, 0, true));
        assertTrue(Files.exists(dir.resolve("copy.json")));
        assertEquals("user:slot9", cfg.crosshairBlock.crosshairPresetKey);
    }

    @Test void brushStrokeIsOneUndoStep() {
        rebuild();
        var drawing = root.children().getFirst().children().getFirst();
        var grid = drawing.children().getFirst();
        var before = cfg.crosshairBlock.crosshairGrid.clone();
        float x = grid.bounds().x()+4, y = grid.bounds().y()+4;
        input.pointerDown(new PointerEvent(x,y,0,0));
        input.pointerMove(PointerEvent.move(x+19,y,0));
        input.pointerUp(new PointerEvent(x+19,y,0,0));
        assertFalse(Arrays.equals(before,cfg.crosshairBlock.crosshairGrid));
        click(drawing.children().getLast().children().getFirst(),0);
        assertArrayEquals(before,cfg.crosshairBlock.crosshairGrid);
    }
}
