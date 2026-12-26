package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;

import java.util.function.Supplier;

/** Label and button share a hover surface. Only the button accepts clicks and keyboard focus. */
public final class ActionRow extends Box implements Painted {
    private final Supplier<String> label;
    private final Supplier<String> description;
    private final Button button;
    private final WidgetPalette palette;
    private boolean hovered;

    public ActionRow(Supplier<String> label, Button button, Style style, WidgetPalette palette) {
        this(label, null, button, style, palette);
    }

    public ActionRow(Supplier<String> label, Supplier<String> description, Button button, Style style, WidgetPalette palette) {
        super(style);
        this.description = description;
        this.label = label;
        this.button = button;
        this.palette = palette;
        add(button);
    }

    @Override public void onHoverChanged(boolean value) { hovered = value; }

    public boolean isHovered() { return hovered || button.isHovered(); }

    public boolean live() { return description != null; }
    public boolean skipBake() { return live() && Control.neutralPaint(); }

    @Override public void paint(UiPainter painter) {
        if (isHovered() && !Control.neutralPaint()) {
            painter.surface(bounds(), palette.controlRadius(), palette.background(), 0);
            // The right-aligned button and row can have different corner masks. Keep the
            // row's corner blits behind the button's solid fill even when MC sorts batches.
            painter.nextLayer();
        }
        float center = bounds().y() + bounds().height() / 2f;
        float x = bounds().x() + 11f;
        if (live()) {
            painter.pushClip(new dev.skypocket.ui.Rect(x, bounds().y(),
                    Math.max(0, button.bounds().x() - x - 8f), bounds().height()));
            painter.text(label.get(), x, center - painter.lineHeight(), palette.text());
            painter.textScaled(description.get(), x, center + 1f, palette.description(), 0.82f);
            painter.popClip();
        } else {
            painter.text(label.get(), x, center - painter.lineHeight() / 2f, palette.text());
        }
    }
}
