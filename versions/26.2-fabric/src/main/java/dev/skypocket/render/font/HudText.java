package dev.skypocket.render.font;

import dev.skypocket.render.font.ClickGuiFonts;

import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The one place a HUD element asks for text.
 *
 * <p>The SkyPocket font path deliberately uses the atlas renderer's measurement and drawing in the
 * same GUI units. Measuring with the vanilla font while drawing with a device-pixel atlas was what
 * made the old HUD font switch drift; both halves now come from {@link ClickGuiFonts}. With the
 * option off, this still forwards to vanilla so the two paths can be compared live.
 */
public final class HudText {

    /**
     * How far below the draw origin a full-height glyph's ink starts, in GUI units.
     *
     * <p>Both HUD font paths put the baseline 7 units below the origin: vanilla's bitmap glyphs carry
     * a hardcoded ascent of {@code 7} ({@code GlyphBitmap.getTop()}), and the atlas path derives its
     * baseline as {@code pixelSize * 7/9} - which is 7 GUI units at any scale, because the raster size
     * itself is {@code 9 * scale * guiScale}. So a capital or a digit paints exactly units
     * {@code y .. y + 7}.
     *
     * <p>This is the number to centre text against a fixed box; {@link #lineHeight} is the row pitch
     * and is 9, two units of which are descender space no HUD glyph occupies.
     */
    public static final int ASCENT = 7;

    private HudText() {
    }

    /** Width of {@code text} in the HUD element's local GUI units, before its pose scale. */
    public static int width(ModConfig cfg, String text, float scale) {
        if (cfg.hudSkyPocketFont) {
            return ClickGuiFonts.hudWidth(text, scale);
        }
        return Minecraft.getInstance().font.width(text);
    }

    /** Fixed-scale text (debug readouts drawn at 1:1). */
    public static int width(ModConfig cfg, String text) {
        return width(cfg, text, 1.0f);
    }

    /** Line height in local GUI units; the element's pose applies the scale. */
    public static int lineHeight(ModConfig cfg) {
        if (cfg.hudSkyPocketFont) {
            return ClickGuiFonts.hudLineHeight();
        }
        return Minecraft.getInstance().font.lineHeight;
    }

    /**
     * The {@code y} that centres a text line vertically on a square icon of {@code iconSize}.
     *
     * <p>Centring the <em>line box</em> - {@code (iconSize - lineHeight) / 2}, which is what the icon
     * rows used to do - puts the ink two units high, because the box includes descender space that no
     * capital or digit reaches. Centring the ink ({@link #ASCENT} tall) is what actually lines the two
     * halves up; at the stock 16 px icon that moves the text down by 1-2 units.
     */
    public static int iconTextY(int iconSize) {
        return Math.round((iconSize - ASCENT) / 2.0f);
    }

    /**
     * Draws text at {@code (x, y)} in the current pose's units. {@code scale} must be the same
     * scale already applied to the pose, so the atlas rasterizes at the final device size.
     */
    public static void draw(GuiGraphicsExtractor graphics, ModConfig cfg, String text, int x, int y,
                            int color, boolean shadow, float scale) {
        if (cfg.hudSkyPocketFont) {
            ClickGuiFonts.hudDraw(graphics, text, x, y, color, shadow, scale);
            return;
        }
        graphics.text(Minecraft.getInstance().font, text, x, y, color, shadow);
    }

    /** Fixed-scale text (debug readouts drawn at 1:1). */
    public static void draw(GuiGraphicsExtractor graphics, ModConfig cfg, String text, int x, int y,
                            int color, boolean shadow) {
        draw(graphics, cfg, text, x, y, color, shadow, 1.0f);
    }
}
