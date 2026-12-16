package dev.skypocket.render.font;

import dev.skypocket.render.font.AtlasText;
import dev.skypocket.render.font.FontLab;
import dev.skypocket.render.font.VectorFont;
import dev.skypocket.render.gui.ClickGuiMetrics;

import dev.skypocket.SkyPocketMod;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.mixin.FontManagerAccessor;
import dev.skypocket.mixin.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * The Click GUI's dedicated font. Text is rendered by a runtime {@link VectorFont}
 * (MC's FreeType TTF provider rasterized at the exact on-screen pixel size), so it
 * stays sharp at any Click GUI scale instead of resampling a pre-baked bitmap.
 *
 * <p>The old pre-baked bitmap bakes ({@code clickgui_1x.json} / {@code clickgui.json})
 * are kept as a fallback for the (unlikely) case the vector font can't be built.
 *
 * <p>Each needed pixel size costs a (slow) TTF parse, so every size reachable by the
 * scale slider — plus the larger title size — is <em>pre-built in the background</em>
 * from the client tick (see {@link #tick()}) rather than while the GUI is drawing.
 */
public final class ClickGuiFonts {
    /** Design text size in px; a text's raster size = DESIGN_SIZE × scale × pxPerUnit. */
    private static final int DESIGN_SIZE = 18;
    /** HUD text keeps its own design size; it is not part of the ClickGUI canvas. */
    private static final int HUD_DESIGN_SIZE = 9;
    /** Extra size factor for the panel heading (drawn at 1.3 × design size). */
    public static final float HEADING_SCALE = 1.3f;

    private static final int BAKE_1X = 18;
    private static final int BAKE_2X = 36;
    /** Click GUI scales above this use the 2x bake (fallback path only). */
    private static final float TWO_X_MIN_SCALE = 1.25f;

    private static final Identifier FONT_1X = Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "clickgui_1x");
    private static final Identifier FONT_2X = Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "clickgui");

    private static volatile Font font1x;
    private static volatile Font font2x;

    /** Built vector fonts by pixel size (never evicted; the set is small and fixed). */
    private static final Map<Integer, VectorFont> FONTS = new HashMap<>();
    /** Pixel sizes still waiting to be built in the background, a slice at a time. */
    private static final LinkedHashSet<Integer> PENDING = new LinkedHashSet<>();
    /**
     * Ticks to idle between build slices.
     *
     * <p>Was 0, which put every slice on consecutive ticks: three sizes at launch is nine slices
     * back to back, and two of the three per size parse a FreeType face under the global
     * {@code FreeTypeUtil.LIBRARY_LOCK} - the 10&nbsp;MB CJK one among them. Nine consecutive ticks
     * of that is a visible stutter with no frame in between to recover. One idle tick halves the
     * burst's density at the cost of finishing a little later, which is invisible: the text simply
     * arrives in the vector font a moment after it would have.
     */
    private static final int SLICE_GAP_TICKS = 1;
    private static boolean vectorDisabled;
    private static boolean rangeQueued;
    private static int buildCooldown;
    /** Font currently being built slice by slice (null when the queue is idle). */
    private static VectorFont.Builder building;
    /** Bumped whenever a lab option changes the raster, so an in-flight build is not published. */
    private static int experimentGeneration;
    private static float renderScale = 1.0f;
    /** Non-zero while a screen-space overlay (HUD settings) is drawing. */
    private static float screenTextScale = 0f;
    private static int currentPixelSize = -1;
    /** Cached font for the common scale = 1 case (avoids per-draw map lookups). */
    private static VectorFont currentVector;

    /** Memoized text widths (invalidated whenever the active pixel size changes). */
    private static final Map<String, Integer> WIDTH_CACHE = new HashMap<>();
    private static int widthCachePixel = -1;

    private ClickGuiFonts() {
    }

    /** Called by the panel each frame with its design -> GUI pixel factor. */
    public static void setRenderScale(float scale) {
        renderScale = scale;
        if (FontLab.atlasText()) {
            // The custom glyph atlas has its own raster policy and does not need a FontSet.
            currentVector = null;
            currentPixelSize = -1;
            return;
        }
        if (vectorDisabled) {
            return;
        }
        int size = pixelSize(scale);
        currentVector = ensureFont(size);
        currentPixelSize = currentVector != null ? size : -1;
    }

    /**
     * Background font builder, driven by the client tick: queues every reachable size
     * once, then advances <em>one slice</em> of one size per tick. A slice is a single
     * FreeType face (or the FontSet reload), so the per-tick cost stays small — a whole
     * font (two face parses, one of them a 10 MB CJK font) on one tick still stuttered.
     */
    public static void tick() {
        if (FontLab.atlasText()) {
            AtlasText.tick();
            return;
        }
        if (vectorDisabled) {
            return;
        }
        if (!rangeQueued) {
            rangeQueued = queueRange();
        }
        if (buildCooldown > 0) {
            buildCooldown--;
            return;
        }
        advanceBuild();
    }

    /** Builds one slice of the in-flight font, starting the next queued size when idle. */
    private static void advanceBuild() {
        if (building == null) {
            Integer next = pollPending();
            if (next == null) {
                return;
            }
            building = new VectorFont.Builder(next, experimentGeneration);
        }
        VectorFont finished;
        try {
            finished = building.step();
        } catch (Throwable t) {
            vectorDisabled = true;
            building = null;
            return;
        }
        if (finished != null) {
            int size = building.pixelSize();
            boolean current = building.generation() == experimentGeneration;
            boolean drained;
            synchronized (FONTS) {
                if (current) {
                    FONTS.put(size, finished);
                } else {
                    finished.close();
                }
                PENDING.remove(size);
                drained = PENDING.isEmpty();
            }
            building = null;
            // One invalidation for the whole batch, not one per size. Each touch() forces the panel
            // cache to re-bake, and a three-size queue would otherwise bake the page three times in
            // as many seconds for no visible benefit - the intermediate frames would show one more
            // font and the text shifting again.
            if (current && drained) {
                ConfigManager.touch();
            }
        }
        buildCooldown = SLICE_GAP_TICKS;
    }

    /**
     * Drops every raster font after a font-lab option changed. The next frames use the bitmap fallback
     * until the tick-driven builder has completed the new sizes.
     */
    public static void reloadExperimentFonts() {
        AtlasText.reset();
        synchronized (FONTS) {
            experimentGeneration++;
            for (VectorFont font : FONTS.values()) {
                font.close();
            }
            FONTS.clear();
            if (building != null) {
                building.close();
            }
            PENDING.clear();
            WIDTH_CACHE.clear();
            widthCachePixel = -1;
            currentVector = null;
            currentPixelSize = -1;
            building = null;
            buildCooldown = 0;
            rangeQueued = false;
            vectorDisabled = false;
        }
    }

    /**
     * Queues the sizes the panel reaches <em>at the current settings</em>: the body size
     * and the heading size for the configured panel scale. Sizes for other slider
     * positions are built on demand if the slider is actually moved — pre-building all 22
     * of them made every launch stall for a few seconds of FreeType parsing that is almost
     * never used (the CJK face is 10 MB, one parse per size).
     */
    private static boolean queueRange() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        float guiScale = mc.getWindow().getGuiScale();
        if (guiScale <= 0f) {
            return false;
        }
        float panelScale = ClickGuiMetrics.projectedScale(guiScale);
        synchronized (FONTS) {
            for (float factor : new float[]{1.0f, HEADING_SCALE}) {
                int size = pixelSize(panelScale * factor);
                if (!FONTS.containsKey(size)) {
                    PENDING.add(size);
                }
            }
            // Screens that draw at 1:1 (the HUD position editor) need the size for renderScale = 1,
            // which the panel's own scale does not necessarily produce. Queueing it at launch means it
            // is built in the background instead of on the frame that first opens such a screen.
            int screenSize = pixelSize(1.0f);
            if (!FONTS.containsKey(screenSize)) {
                PENDING.add(screenSize);
            }

        }
        return true;
    }

    private static Integer pollPending() {
        synchronized (FONTS) {
            return PENDING.isEmpty() ? null : PENDING.iterator().next();
        }
    }

    /**
     * The raster pixel size for a scale. This is also the text's on-screen size in
     * device pixels: the glyphs are drawn 1:1 (see {@link #vectorGlyphScale()}), which
     * is what keeps them on the pixel grid. It must therefore be a whole number, so
     * the text size snaps to whole device pixels instead of being resampled.
     */
    private static int pixelSize(float renderScaleEquivalent) {
        int size = Math.round(DESIGN_SIZE * renderScaleEquivalent * guiScale()
                * FontLab.oversample());
        return Math.max(4, Math.min(256, size));
    }

    /** Raster pixel size for the custom atlas path. */
    private static int atlasPixelSize(float scale) {
        int size = Math.round(DESIGN_SIZE * scale * deviceFactor() * FontLab.oversample());
        return Math.max(4, Math.min(256, size));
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

    private static VectorFont ensureFont(int pixelSize) {
        synchronized (FONTS) {
            VectorFont existing = FONTS.get(pixelSize);
            if (existing != null) {
                return existing;
            }
            // Never build inside a frame.
            //
            // Constructing one font parses the TTF (the CJK face is 10 MB) and stitches a whole glyph
            // atlas - a few hundred milliseconds. Doing that on the frame that first needs a size is
            // exactly the stutter seen the first time the HUD position editor was opened after my
            // change made it ask for a raster the panel never used. Queue it for the tick-driven
            // builder and return null: every caller already falls back to the bundled bitmap font, so
            // the line simply appears in the vector font a moment later instead of freezing.
            PENDING.add(pixelSize);
            return null;
        }
    }

    /** The vector font serving {@code scale}, or null while its size is still being built. */
    private static VectorFont vectorFor(float scale) {
        if (vectorDisabled) {
            return null;
        }
        if (scale == 1.0f && currentPixelSize > 0) {
            return currentVector;
        }
        return ensureFont(pixelSize(renderScale * scale));
    }

    /** The font whose glyphs are rasterized for {@code scale} × the design size. */
    private static Font fontFor(float scale) {
        VectorFont vector = vectorFor(scale);
        if (vector != null) {
            return vector.font;
        }
        return ClickGuiMetrics.configuredScale() > TWO_X_MIN_SCALE ? font2x() : font1x();
    }

    /**
     * Draw scale that maps the vector glyphs 1 raster px -> 1 device px. The raster
     * size already carries the requested text size (see {@link #pixelSize}), so this
     * must not depend on {@code scale}: any other factor would resample the atlas and
     * put glyphs on fractional pixels (soft text, uneven 1px shadows).
     */
    private static float vectorGlyphScale() {
        float factor = deviceFactor() * FontLab.oversample();
        return factor > 0f ? 1.0f / factor : 1.0f;
    }

    /** Draw scale that maps the {@link #fontFor} glyphs to {@code scale} × design size. */
    private static float glyphScaleFor(float scale) {
        if (vectorFor(scale) != null) {
            return vectorGlyphScale();
        }
        float base = ClickGuiMetrics.configuredScale() > TWO_X_MIN_SCALE
                ? (float) DESIGN_SIZE / BAKE_2X
                : (float) DESIGN_SIZE / BAKE_1X;
        return base * scale;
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
            return widthScreen(text, screenTextScale, FontLab.weight());
        }
        if (FontLab.atlasText()) {
            return AtlasText.width(text, 1.0f, deviceFactor(),
                    atlasPixelSize(1.0f), FontLab.oversample());
        }
        if (currentPixelSize != widthCachePixel) {
            WIDTH_CACHE.clear();
            widthCachePixel = currentPixelSize;
        }
        Integer cached = WIDTH_CACHE.get(text);
        if (cached != null) {
            return cached;
        }
        int width = Math.round(fontFor(1.0f).width(text) * glyphScaleFor(1.0f));
        WIDTH_CACHE.put(text, width);
        return width;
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
        return AtlasText.width(text, 1.0f, factor, hudPixelSize(scale), 1,
                hudWeight(scale));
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
    private static FontLab.Weight hudWeight(float scale) {
        if (scale >= 1.8f) {
            return FontLab.Weight.SEMIBOLD;
        }
        if (scale >= 1.0f) {
            return FontLab.Weight.MEDIUM;
        }
        return FontLab.Weight.REGULAR;
    }

    /**
     * Vanilla anchors every TTF glyph to a hardcoded 7px ascent below the draw
     * position, independent of the raster size. Compensate so the baseline lands at
     * the design position for any pixel size.
     */
    private static final float GLYPH_BASELINE = 7.0f;

    /** Draws text at the panel design size. */
    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, int color, boolean shadow) {
        drawTextScaled(graphics, text, x, y, color, shadow, 1.0f);
    }

    /** Draws text with an explicit weight. The atlas path honours it; the vector fallback uses the
     * current global weight until per-weight vector caches are added. */
    public static void drawTextWeighted(GuiGraphicsExtractor graphics, String text, float x, float y,
                                        int color, float scale, FontLab.Weight weight) {
        drawTextWeighted(graphics, text, x, y, color, false, scale, weight);
    }

    /** Weighted text with an explicit shadow flag. */
    public static void drawTextWeighted(GuiGraphicsExtractor graphics, String text, float x, float y,
                                        int color, boolean shadow, float scale,
                                        FontLab.Weight weight) {
        if (screenTextScale > 0f) {
            drawScreenText(graphics, text, x, y, color, shadow, screenTextScale * scale, weight);
            return;
        }
        if (FontLab.atlasText()) {
            AtlasText.draw(graphics, text, x, y, color, shadow, scale, deviceFactor(),
                    atlasPixelSize(scale), FontLab.oversample(), weight);
            return;
        }
        drawTextScaled(graphics, text, x, y, color, shadow, scale);
    }

    public static int widthWeighted(String text, FontLab.Weight weight) {
        if (screenTextScale > 0f) {
            return widthScreen(text, screenTextScale, weight);
        }
        if (FontLab.atlasText()) {
            return AtlasText.width(text, 1.0f, deviceFactor(), atlasPixelSize(1.0f),
                    FontLab.oversample(), weight);
        }
        return width(text);
    }

    /**
     * Text drawn in raw GUI/screen space rather than inside the panel pose. The raster size must
     * use the window GUI scale as its device factor; otherwise a 0.5 design scale is rasterized at
     * half the final device size and then stretched by the screen pose.
     */
    public static void drawScreenText(GuiGraphicsExtractor graphics, String text, float x, float y,
                                      int color, boolean shadow, float scale,
                                      FontLab.Weight weight) {
        if (FontLab.atlasText()) {
            float factor = guiScale();
            int pixelSize = Math.round(DESIGN_SIZE * scale * factor * FontLab.oversample());
            AtlasText.draw(graphics, text, x, y, color, shadow, 1.0f, factor,
                    Math.max(4, Math.min(256, pixelSize)), FontLab.oversample(), weight);
            return;
        }
        float saved = screenTextScale;
        screenTextScale = 0f;
        try {
            drawTextWeighted(graphics, text, x, y, color, shadow, scale, weight);
        } finally {
            screenTextScale = saved;
        }
    }

    /** Width in raw GUI/screen units for {@link #drawScreenText}. */
    public static int widthScreen(String text, float scale, FontLab.Weight weight) {
        if (FontLab.atlasText()) {
            float factor = guiScale();
            int pixelSize = Math.round(DESIGN_SIZE * scale * factor * FontLab.oversample());
            return AtlasText.width(text, 1.0f, factor, Math.max(4, Math.min(256, pixelSize)),
                    FontLab.oversample(), weight);
        }
        float saved = screenTextScale;
        screenTextScale = 0f;
        try {
            return Math.round(widthWeighted(text, weight) * scale);
        } finally {
            screenTextScale = saved;
        }
    }

    /** Draws text at {@code scale} × the panel design size (e.g. headings). */
    public static void drawTextScaled(GuiGraphicsExtractor graphics, String text, float x, float y,
                                      int color, boolean shadow, float scale) {
        if (screenTextScale > 0f) {
            drawScreenText(graphics, text, x, y, color, shadow, screenTextScale * scale,
                    FontLab.weight());
            return;
        }
        if (FontLab.atlasText()) {
            AtlasText.draw(graphics, text, x, y, color, shadow, scale, deviceFactor(),
                    atlasPixelSize(scale), FontLab.oversample());
            return;
        }
        // Panel text is drawn with the vector font: each size is rasterised by FreeType at exactly the
        // pixel size it is drawn at, so no resampling happens anywhere on this path.
        VectorFont vector = vectorFor(scale);
        float s = vector != null ? vectorGlyphScale() : glyphScaleFor(scale);
        // The vector path can snap to a device pixel, half/quarter pixel or not at all. The bitmap
        // fallback keeps its old GUI-pixel snap because its raster is not tied to device pixels.
        float snappedX = x;
        float snappedY = y + GLYPH_BASELINE * (1.0f - s);
        float originStep = FontLab.origin().step;
        if (vector != null && originStep > 0f) {
            float grid = 1.0f / (deviceFactor() * originStep);
            snappedX = Math.round(snappedX / grid) * grid;
            snappedY = Math.round(snappedY / grid) * grid;
        } else if (vector == null) {
            float grid = 1.0f / Math.max(1.0e-4f, renderScale);
            snappedX = Math.round(snappedX / grid) * grid;
            snappedY = Math.round(snappedY / grid) * grid;
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(snappedX, snappedY);
        pose.scale(s, s);
        // Shadows double the glyph geometry; the panel renders without them by default. Drawn inside the
        // pose pushed above, which already carries the panel scale and the device-pixel snap.
        graphics.text(vector != null ? vector.font : fontFor(scale), text, 0, 0, color, false);
        pose.popMatrix();
    }




    private static Font font1x() {
        Font f = font1x;
        if (f == null) {
            synchronized (ClickGuiFonts.class) {
                if (font1x == null) {
                    font1x = createFont(FONT_1X);
                }
                f = font1x;
            }
        }
        return f;
    }

    private static Font font2x() {
        Font f = font2x;
        if (f == null) {
            synchronized (ClickGuiFonts.class) {
                if (font2x == null) {
                    font2x = createFont(FONT_2X);
                }
                f = font2x;
            }
        }
        return f;
    }

    private static Font createFont(Identifier bakeId) {
        return new Font(new Font.Provider() {
            @Override
            public GlyphSource glyphs(FontDescription description) {
                return fontSet(bakeId).source(false);
            }

            @Override
            public EffectGlyph effect() {
                return fontSet(bakeId).whiteGlyph();
            }
        });
    }

    private static FontSet fontSet(Identifier bakeId) {
        FontManager manager = ((MinecraftAccessor) Minecraft.getInstance()).sky$getFontManager();
        return ((FontManagerAccessor) manager).sky$invokeGetFontSetRaw(bakeId);
    }
}
