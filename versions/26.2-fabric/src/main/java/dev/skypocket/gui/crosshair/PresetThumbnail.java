package dev.skypocket.gui.crosshair;

import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.CrosshairPreset;
import dev.skypocket.render.gui.GuiPixels;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.mc.McUiPainter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Flatten the stroke and ink before submitting GUI primitives. No shared HUD texture. */
final class PresetThumbnail {
    private record Run(int x, int y, int end, int color) {}
    private final List<Run> runs = new ArrayList<>();
    private final int unit;
    private final float step;

    PresetThumbnail(CrosshairPreset design, int unit, float step) {
        this.step = step;
        this.unit = unit;
        int n = ModConfig.GRID;
        // Snap the grid relative to its centre, independent of the card position and scroll phase.
        int[] edges = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            int delta = i - n / 2;
            edges[i] = Integer.signum(delta) * Math.round(Math.abs(delta) * unit * step);
        }
        int border = design.stroke() ? Math.max(1, Math.round(step)) : 0;
        int center = edges[n] + border;
        int size = center * 2;
        int[] pixels = new int[size * size];
        for (int pad = border; pad >= 0; pad -= Math.max(1, border)) {
            int color = pad == 0 ? design.color() : design.color() & 0xff000000;
            for (int i = 0; i < n * n; i++) {
                if (!design.grid()[i]) continue;
                int x = i % n, y = i / n;
                int left = center + edges[x] - pad;
                int right = center + edges[x + 1] + pad;
                for (int row = center + edges[y] - pad; row < center + edges[y + 1] + pad; row++)
                    Arrays.fill(pixels, row * size + left, row * size + right, color);
            }
        }
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size;) {
                int color = pixels[y * size + x];
                int end = x + 1;
                while (end < size && pixels[y * size + end] == color) end++;
                if ((color >>> 24) != 0) runs.add(new Run(x - center, y - center, end - center, color));
                x = end;
            }
        }
    }

    boolean matches(int unit, float step) { return this.unit == unit && this.step == step; }

    void paint(UiPainter painter, float cx, float cy) {
        if (painter instanceof McUiPainter mc) {
            var graphics = mc.graphics();
            GuiPixels.pushDeviceSpace(graphics);
            try {
                draw(cx, cy, graphics::fill);
            } finally {
                GuiPixels.popDeviceSpace(graphics);
            }
        } else {
            draw(cx, cy, (x, y, right, bottom, color) ->
                    painter.fill(new Rect(x, y, right - x, bottom - y), color));
        }
    }

    @FunctionalInterface
    interface Fill {
        void rect(int x, int y, int right, int bottom, int color);
    }

    void draw(float cx, float cy, Fill fill) {
        int ox = Math.round(cx * step), oy = Math.round(cy * step);
        for (var run : runs)
            fill.rect(ox + run.x, oy + run.y, ox + run.end, oy + run.y + 1, run.color);
    }
}
