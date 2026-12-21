package dev.skypocket.render.gui;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuiCardMasksTest {
    @Test void scrollingUsesExactSnappedSizesInBothLayouts() {
        for (int height : new int[]{92, 194}) {
            for (float step : new float[]{0.67f, 0.875f, 1f, 1.25f, 1.5f, 2f}) {
                var a = new GuiCardMasks.Geometry(308, height, 16, step);
                assertTrue(a.supported());
                for (int y = -height; y <= 750; y++) {
                    for (int i = 0; i <= 4; i++) {
                        int x = y + 300;
                        int v = a.variant(i, x, y);
                        assertTrue(v >= 0 && v < a.columns());
                        assertEquals(Math.round((x + 308 + i) * step) - Math.round((x - i) * step),
                                a.baseWidth(i) + (v & 1));
                        assertEquals(Math.round((y + height + 2 * i) * step) - Math.round((y + i) * step),
                                a.baseHeight(i) + (v >> 1));
                    }
                }
            }
        }
    }

    @Test void atlasMatchesOldCornerCoverageForEveryLayerAndVariant() {
        var a = new GuiCardMasks.Geometry(308, 92, 16, 0.875f);
        try (var image = new NativeImage(NativeImage.Format.RGBA, a.atlasWidth(), a.atlasHeight(), false)) {
            a.rasterize(image);
            for (int i = 0; i <= 4; i++) {
                int r = Math.round((16 + i) * a.step());
                for (int v = 0; v < 4; v++) {
                    int w = a.baseWidth(i) + (v & 1), h = a.baseHeight(i) + (v >> 1);
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            int dx = Math.min(x, w - 1 - x), dy = Math.min(y, h - 1 - y);
                            int alpha = GuiCornerTextures.coverage(r, dx, dy);
                            assertEquals((alpha << 24) | 0xFFFFFF,
                                    image.getPixel(v * a.cellWidth() + x, i * a.cellHeight() + y));
                        }
                    }
                }
            }
        }
    }

    @Test void oversizedMasksFallBackToNormalDrawing() {
        assertFalse(new GuiCardMasks.Geometry(308, 194, 16, 3.75f).supported());
    }
}
