package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PointerEvent;

/** Shared focus, hover and press state for interactive widgets. */
public abstract class Control extends Box implements Painted {
    private static final long KEY_FLASH_NANOS = 120_000_000L;
    private static boolean neutralPaint;
    private static boolean overlayPaint;

    protected WidgetPalette palette;
    private boolean flat;
    protected boolean hovered;
    protected boolean focused;
    protected boolean pressed;
    private long keyFlashUntil;

    protected Control(Style style, WidgetPalette palette) {
        super(style);
        this.palette = palette;
    }

    /** Update the visual snapshot without replacing this control or its input state. */
    public final void palette(WidgetPalette next) {
        palette = next;
    }

    @Override
    public boolean acceptsPointer() {
        return true;
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        if (!event.isLeft()) {
            return true;
        }
        pressed = true;
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        if (!event.isLeft()) {
            return true;
        }
        if (pressed) {
            activate();
        }
        pressed = false;
        return true;
    }

    @Override
    public boolean onKeyDown(KeyEvent event) {
        if (event.key() == Keys.ENTER || event.key() == Keys.SPACE) {
            flashActivation();
            activate();
            return true;
        }
        return false;
    }

    /** Makes a keyboard activation visible for a few frames, just like a mouse press. */
    protected void flashActivation() {
        keyFlashUntil = System.nanoTime() + KEY_FLASH_NANOS;
    }

    /** True while a keyboard activation tint is still visible. */
    public boolean flashActive() {
        return System.nanoTime() < keyFlashUntil;
    }

    @Override
    public void onHoverChanged(boolean hovered) {
        this.hovered = hovered;
    }

    @Override
    public void onFocusChanged(boolean focused) {
        this.focused = focused;
    }

    public boolean isFocused() {
        return focused;
    }

    public boolean isPressed() {
        return pressed;
    }

    public boolean isHovered() {
        return hovered;
    }

    /** Controls whose live content is not represented by the neutral page base. */
    public boolean dynamicOverlay() {
        return false;
    }

    /** Flat rows sit directly on the card surface; pressed/focused states still paint. */
    public Control flat(boolean value) {
        flat = value;
        return this;
    }

    protected final boolean liveHover() {
        return isHovered() && !neutralPaint;
    }

    /** Fields draw press and focus on the inset control, never across the label. */
    protected final void paintFieldRow(UiPainter painter) {
        if (liveHover() || overlayPaint) {
            painter.surface(bounds(), palette.controlRadius(), palette.background(), 0);
        }
    }

    protected void paintRowBackground(UiPainter painter) {
        if (!flat || overlayPaint || liveHover() || (!neutralPaint && (pressed || flashActive()))) {
            painter.surface(bounds(), palette.controlRadius(), background(), 0);
        }
    }

    /** Base-layer recording: dynamic focus/press/flash must not be baked into the cache. */
    public static void neutralPaint(boolean value) {
        neutralPaint = value;
    }

    protected static boolean neutralPaint() {
        return neutralPaint;
    }

    /** Live overlays must repaint an opaque row so cached text underneath cannot ghost through. */
    public static void overlayPaint(boolean value) {
        overlayPaint = value;
    }

    protected static boolean overlayPaint() {
        return overlayPaint;
    }

    private Runnable clickFeedback;

    /** Opt in from a host page. Popups, previews and unrelated screens stay silent by default. */
    public final void clickFeedback(Runnable feedback) { clickFeedback = feedback; }

    protected final void emitClick() {
        if (enabled() && clickFeedback != null) clickFeedback.run();
    }

    protected abstract void activate();

    public abstract void paint(UiPainter painter);

    protected int background() {
        // A flat row reveals the control surface over its card. Buttons use their own hover tint.
        if (neutralPaint) {
            return palette.background();
        }
        boolean active = pressed || System.nanoTime() < keyFlashUntil;
        return active ? palette.pressed() : palette.background();
    }

    protected void paintFocus(UiPainter painter) {
        if (focused && !neutralPaint) {
            // Keep the button's own surface inside the ring; drawing only the stroke on a
            // transparent rect can make some painters fill the whole rounded area.
            painter.surface(bounds(), palette.controlRadius(), background(), palette.focus());
        }
    }
}
