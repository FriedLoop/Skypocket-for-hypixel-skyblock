package dev.skypocket.gui.crosshair;

import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.BuiltinCrosshairs;
import dev.skypocket.crosshair.CrosshairEditor;
import dev.skypocket.crosshair.CrosshairPreset;
import dev.skypocket.crosshair.CrosshairStore;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.widget.WidgetPalette;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PresetTileTest {
    @TempDir Path dir;

    private static final class Pixels implements UiPainter {
        final int[][] colors = new int[100][100];
        int conflicts;
        public void fill(Rect r, int color) {
            if (color != 0xff000000 && color != 0xffffffff) return;
            for (int y = (int) r.y(); y < r.bottom(); y++)
                for (int x = (int) r.x(); x < r.right(); x++) {
                    if (colors[y][x] != 0 && colors[y][x] != color) conflicts++;
                    colors[y][x] = color;
                }
        }
        public void outline(Rect r, int color) {}
        public void text(String s, float x, float y, int color) {}
        public float textWidth(String s) { return 8 * s.length(); }
        public float lineHeight() { return 18; }
        public void pushClip(Rect r) {}
        public void popClip() {}
    }

    @Test void strokeNeverCompetesForPixelsInsideTBar() {
        var editor = new CrosshairEditor(new ModConfig(), new CrosshairStore(dir));
        var t = BuiltinCrosshairs.byName("T 形");
        var entry = new CrosshairStore.Entry("A", false, new CrosshairPreset("A", t.grid(), 1, 1, true, 1, -1));
        var tile = new PresetTile(entry, editor, () -> {}, () -> {}, e -> {},
                Style.builder().width(100).height(82).build(), WidgetPalette.DARK);
        LayoutEngine.layout(tile, 100, 82, (s, w) -> new Size(8, 18));
        var pixels = new Pixels();
        tile.paint(pixels);
        assertEquals(0xff000000, pixels.colors[29][50]);
        for (int x = 40; x < 60; x++) for (int y = 30; y < 34; y++)
            assertEquals(0xffffffff, pixels.colors[y][x]);
        assertEquals(0, pixels.conflicts, "black and white fills overlap inside the thumbnail");
    }

    @Test void solidInteriorAndOuterStrokeSurviveScaleAndScroll() {
        for (String shape : new String[]{"T 形", "经典十字"}) {
            var base = BuiltinCrosshairs.byName(shape);
            for (int unit : new int[]{1, 2}) {
                for (float step : new float[]{.5f, .625f, .75f, .85f, 1, 1.25f, 1.5f, 2}) {
                    var design = new CrosshairPreset("A", base.grid(), 1, 1, true, 1, 0x80ffffff);
                    var thumbnail = new PresetThumbnail(design, unit, step);
                    for (int offset = 0; offset < 32; offset++) {
                        float cy = 40 + offset * .375f;
                        int ox = Math.round(50 * step), oy = Math.round(cy * step);
                        int[][] pixels = new int[144][144];
                        thumbnail.draw(50, cy, (left, top, right, bottom, color) -> {
                            for (int y = top; y < bottom; y++)
                                for (int x = left; x < right; x++) {
                                    assertEquals(0, pixels[y][x]);
                                    pixels[y][x] = color;
                                }
                        });
                        int arm = Math.round((shape.equals("T 形") ? 5 : 3) * unit * step);
                        int half = Math.round(unit * step);
                        for (int y = oy - half; y < oy + half; y++)
                            for (int x = ox - arm; x < ox + arm; x++)
                                assertEquals(0x80ffffff, pixels[y][x]);
                        assertEquals(0x80000000, pixels[oy][ox - arm - 1]);
                        assertEquals(0x80000000, pixels[oy][ox + arm]);
                    }
                }
            }
        }
    }
}
