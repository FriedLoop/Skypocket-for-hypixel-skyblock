package dev.skypocket.ui.widget;

import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;

import java.util.Objects;
import java.util.function.Supplier;

/** A focusable push button with a dynamic label. */
public final class Button extends Control {
    public enum SurfaceMode {
        CARD,
        MENU_ONLY,
        MENU_TOP,
        MENU_MIDDLE,
        MENU_BOTTOM
    }

    private final Supplier<String> label;
    private final Runnable action;
    private final SurfaceMode surfaceMode;
    private boolean releaseInside;
    private boolean literal;

    /** Menu entries supplied by the user must not be translated as UI commands. */
    public Button literalLabel() {
        literal = true;
        return this;
    }

    /** For destructive actions, dragging away before release cancels the click. */
    public Button requireReleaseInside() {
        releaseInside = true;
        return this;
    }

    @Override public boolean onPointerUp(dev.skypocket.ui.input.PointerEvent event) {
        if (releaseInside && !contains(event.x() - ancestorOffsetX(), event.y() - ancestorOffsetY()))
            pressed = false;
        return super.onPointerUp(event);
    }

    public Button(String label, Runnable action, Style style, WidgetPalette palette) {
        this(() -> label, action, style, palette);
    }

    public Button(Supplier<String> label, Runnable action, Style style, WidgetPalette palette) {
        this(label, action, style, palette, SurfaceMode.CARD);
    }

    public Button(String label, Runnable action, Style style, WidgetPalette palette,
                  SurfaceMode surfaceMode) {
        this(() -> label, action, style, palette, surfaceMode);
    }

    public Button(Supplier<String> label, Runnable action, Style style, WidgetPalette palette,
                  SurfaceMode surfaceMode) {
        super(style, palette);
        this.label = Objects.requireNonNull(label);
        this.action = Objects.requireNonNull(action);
        this.surfaceMode = Objects.requireNonNull(surfaceMode);
    }

    @Override
    protected void activate() {
        action.run();
        emitClick();
    }

    @Override
    protected int background() {
        if (neutralPaint() || pressed || flashActive()) return super.background();
        if (liveHover()) return palette.hover();
        // Keep the target distinct when the row behind it takes the control colour.
        return parent() instanceof ActionRow row && row.isHovered() ? palette.field() : palette.background();
    }

    @Override
    public void paint(UiPainter painter) {
        if (surfaceMode == SurfaceMode.CARD) {
            painter.surface(bounds(), palette.controlRadius(), background(), 0);
            paintFocus(painter);
        } else {
            int fill = background();
            if (surfaceMode == SurfaceMode.MENU_ONLY) {
                painter.fillRounded(bounds(), palette.controlRadius(), fill);
            } else if (surfaceMode == SurfaceMode.MENU_TOP) {
                painter.fillRoundedTop(bounds(), palette.controlRadius(), fill);
            } else if (surfaceMode == SurfaceMode.MENU_BOTTOM) {
                painter.fillRoundedBottom(bounds(), palette.controlRadius(), fill);
            } else {
                painter.fill(bounds(), fill);
            }
            paintFocus(painter);
        }
        String text = label.get();
        if (literal) text = painter.fitRaw(text, bounds().width() - 16f);
        float width = literal ? painter.textWidthRaw(text) : painter.textWidth(text);
        float x = bounds().x() + (bounds().width() - width) / 2f;
        float y = bounds().y() + (bounds().height() - painter.lineHeight()) / 2f;
        if (literal) painter.textRaw(text, x, y, palette.text());
        else painter.text(text, x, y, palette.text());
    }
}
