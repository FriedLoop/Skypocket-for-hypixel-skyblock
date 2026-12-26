package dev.skypocket.ui.widget;

import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;

import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.BooleanSupplier;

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
    private BooleanSupplier enabled = () -> true;

    public Button enabledWhen(BooleanSupplier condition) {
        enabled = condition;
        return this;
    }

    @Override public boolean focusable() { return enabled.getAsBoolean(); }

    @Override public boolean onPointerDown(dev.skypocket.ui.input.PointerEvent event) {
        if (!enabled.getAsBoolean()) {
            pressed = false;
            return true;
        }
        return super.onPointerDown(event);
    }

    @Override public boolean onKeyDown(dev.skypocket.ui.input.KeyEvent event) {
        return enabled.getAsBoolean() && super.onKeyDown(event);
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
        if (enabled.getAsBoolean()) action.run();
    }

    @Override
    protected int background() {
        if (!enabled.getAsBoolean()) return palette.field();
        if (neutralPaint() || pressed || flashActive()) return super.background();
        if (liveHover()) return palette.hover();
        // Keep the target distinct when the row behind it takes the control colour.
        return parent() instanceof ActionRow row && row.isHovered() ? palette.field() : palette.background();
    }

    @Override
    public void paint(UiPainter painter) {
        if (surfaceMode == SurfaceMode.CARD) {
            painter.surface(bounds(), palette.controlRadius(), background(), 0);
            if (enabled.getAsBoolean()) paintFocus(painter);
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
        float x = bounds().x() + (bounds().width() - painter.textWidth(text)) / 2f;
        float y = bounds().y() + (bounds().height() - painter.lineHeight()) / 2f;
        painter.text(text, x, y, enabled.getAsBoolean() ? palette.text() : palette.muted());
    }
}
