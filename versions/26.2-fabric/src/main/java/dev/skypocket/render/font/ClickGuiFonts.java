package dev.skypocket.render.font;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The Click GUI's dedicated font, drawn through the custom glyph atlas ({@link AtlasText}).
 *
 * <p>Each glyph is rasterised with FreeType at the exact on-screen pixel size and packed into a
 * padded atlas, so text stays sharp at any Click GUI scale. The fixed raster policy is the one the
 * old "best preset" selected: integer advances, device-pixel origin snapping, no hinting, identity
 * coverage and no global linear-sampling override. There is no fallback to the vanilla font.
 */
public final class ClickGuiFonts {
    /** Design text size in px; a text's raster size = DESIGN_SIZE × scale × pxPerUnit. */
    private static final int DESIGN_SIZE = 18;
    /** HUD text keeps its own design size; it is not part of the ClickGUI canvas. */
    private static final int HUD_DESIGN_SIZE = 9;
    /** Extra size factor for the panel heading (drawn at 1.3 × design size). */
    public static final float HEADING_SCALE = 1.3f;

    private static float renderScale = 1.0f;
    /** Non-zero while a screen-space overlay (HUD settings) is drawing. */
    private static float screenTextScale = 0f;

    private ClickGuiFonts() {
    }

    /** Called by the panel each frame with its design -> GUI pixel factor. */
    public static void setRenderScale(float scale) {
        renderScale = scale;
    }

    /**
     * Background glyph-atlas work, driven by the client tick: uploads queued glyph cells at a safe
     * point and rebuilds pages scheduled by a lost texture.
     */
    public static void tick() {
        AtlasText.tick();
    }

    /**
     * GUI scale factor of the window (device pixels per GUI pixel). Public so the panel's
     * device-pixel helpers can share it: a scissor can only sit on whole gui-scaled units
     * (see {@code OneClickScreen#scissorBound}).
     */
    public static float guiScale() {
        var window = Minecraft.getInstance().getWindow();
        return window == null ? 1.0f : Math.max(1.0e-4f, window.getGuiScale());
    }

    /**
     * Design unit -> device pixel factor (MC applies the GUI scale on top of the pose).
     * Shared with the panel's drawing helpers so that pixel-level work (corner
     * anti-aliasing, text snapping) happens on the real device pixel grid.
     */
    public static float deviceFactor() {
        return renderScale * guiScale();
    }

    /** Raster pixel size for the custom atlas path. */
    private static int atlasPixelSize(float scale) {
        int size = Math.round(DESIGN_SIZE * scale * deviceFactor());
        return Math.max(4, Math.min(256, size));
    }

    /** Enters screen-space overlay text (HUD editor), where one GUI unit is one screen unit. */
    public static void pushScreenTextScale(float scale) {
        screenTextScale = Math.max(0.05f, scale);
    }

    public static void popScreenTextScale() {
        screenTextScale = 0f;
    }

    /** Text width in design (panel) units, memoized per active pixel size. */
    public static int width(String text) {
        if (screenTextScale > 0f) {
            return widthScreen(text, screenTextScale, FontWeight.REGULAR);
        }
        return AtlasText.width(text, 1.0f, deviceFactor(), atlasPixelSize(1.0f));
    }

    public static int widthScaled(String text, float scale) {
        return AtlasText.width(text, scale, deviceFactor(), atlasPixelSize(scale));
    }

    public static AtlasText.Ink inkScaled(String text, float scale) {
        return inkScaled(text, scale, FontWeight.REGULAR);
    }

    public static AtlasText.Ink inkScaled(String text, float scale, FontWeight weight) {
        return AtlasText.ink(text, scale, deviceFactor(), atlasPixelSize(scale), weight);
    }

    /** Line height in design units. Vanilla Font.lineHeight is fixed at 9, which is wrong for
     * the enlarged ClickGUI design size; use the design font size directly. */
    public static int lineHeight() {
        return screenTextScale > 0f
                ? Math.max(1, Math.round(DESIGN_SIZE * screenTextScale))
                : DESIGN_SIZE;
    }

    /**
     * HUD text is measured in the HUD element's local GUI units. The element's pose applies
     * {@code scale} afterwards, so the glyphs are rasterized at the final device size and never
     * upscaled from a fixed 9px bitmap.
     */
    public static int hudWidth(String text, float scale) {
        float factor = Math.max(0.01f, scale) * guiScale();
        return AtlasText.width(text, 1.0f, factor, hudPixelSize(scale), hudWeight(scale));
    }

    /** HUD line height in local GUI units; the element's pose applies the scale. */
    public static int hudLineHeight() {
        return 9;
    }

    public static void hudDraw(GuiGraphicsExtractor graphics, String text, int x, int y, int color,
                               boolean shadow, float scale) {
        float factor = Math.max(0.01f, scale) * guiScale();
        AtlasText.drawHud(graphics, text, x, y, color, shadow, factor, hudPixelSize(scale),
                hudWeight(scale));
    }

    private static int hudPixelSize(float scale) {
        int size = Math.round(HUD_DESIGN_SIZE * Math.max(0.01f, scale) * guiScale());
        return Math.max(4, Math.min(256, size));
    }

    /**
     * A slightly heavier face carries thin horizontal strokes at large HUD scales. Keep the
     * default scale on Regular so the option does not silently embolden every HUD element.
     */
    private static FontWeight hudWeight(float scale) {
        if (scale >= 1.8f) {
            return FontWeight.SEMIBOLD;
        }
        if (scale >= 1.0f) {
            return FontWeight.MEDIUM;
        }
        return FontWeight.REGULAR;
    }

    /** Draws text at the panel design size. */
    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, int color, boolean shadow) {
        drawTextScaled(graphics, text, x, y, color, shadow, 1.0f);
    }

    /** Draws text with an explicit weight. The atlas path honours it; the vector fallback uses the
     * current global weight until per-weight vector caches are added. */
    public static void drawTextWeighted(GuiGraphicsExtractor graphics, String text, float x, float y,
                                        int color, float scale, FontWeight weight) {
        drawTextWeighted(graphics, text, x, y, color, false, scale, weight);
    }

    /** Weighted text with an explicit shadow flag. */
    public static void drawTextWeighted(GuiGraphicsExtractor graphics, String text, float x, float y,
                                        int color, boolean shadow, float scale,
                                        FontWeight weight) {
        if (screenTextScale > 0f) {
            drawScreenText(graphics, text, x, y, color, shadow, screenTextScale * scale, weight);
            return;
        }
        AtlasText.draw(graphics, text, x, y, color, shadow, scale, deviceFactor(),
                atlasPixelSize(scale), weight);
    }

    public static int widthWeighted(String text, FontWeight weight) {
        if (screenTextScale > 0f) {
            return widthScreen(text, screenTextScale, weight);
        }
        return AtlasText.width(text, 1.0f, deviceFactor(), atlasPixelSize(1.0f), weight);
    }

    /**
     * Text drawn in raw GUI/screen space rather than inside the panel pose. The raster size must
     * use the window GUI scale as its device factor; otherwise a 0.5 design scale is rasterized at
     * half the final device size and then stretched by the screen pose.
     */
    public static void drawScreenText(GuiGraphicsExtractor graphics, String text, float x, float y,
                                      int color, boolean shadow, float scale,
                                      FontWeight weight) {
        float factor = guiScale();
        int pixelSize = Math.round(DESIGN_SIZE * scale * factor);
        AtlasText.draw(graphics, text, x, y, color, shadow, 1.0f, factor,
                Math.max(4, Math.min(256, pixelSize)), weight);
    }

    /** Width in raw GUI/screen units for {@link #drawScreenText}. */
    public static int widthScreen(String text, float scale, FontWeight weight) {
        float factor = guiScale();
        int pixelSize = Math.round(DESIGN_SIZE * scale * factor);
        return AtlasText.width(text, 1.0f, factor, Math.max(4, Math.min(256, pixelSize)), weight);
    }

    /** Draws text at {@code scale} × the panel design size (e.g. headings). */
    public static void drawTextScaled(GuiGraphicsExtractor graphics, String text, float x, float y,
                                      int color, boolean shadow, float scale) {
        if (screenTextScale > 0f) {
            drawScreenText(graphics, text, x, y, color, shadow, screenTextScale * scale,
                    FontWeight.REGULAR);
            return;
        }
        AtlasText.draw(graphics, text, x, y, color, shadow, scale, deviceFactor(),
                atlasPixelSize(scale));
    }
}
