package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;

import java.util.function.Supplier;

/** Label and button share a hover surface. Only the button accepts clicks and keyboard focus. */
public final class ActionRow extends Box implements Painted {
    private final Supplier<String> label;
    private final Button button;
    private final WidgetPalette palette;
    private boolean hovered;

    public ActionRow(Supplier<String> label, Button button, Style style, WidgetPalette palette) {
        super(style);
        this.label = label;
        this.button = button;
        this.palette = palette;
        add(button);
    }

    @Override public void onHoverChanged(boolean value) { hovered = value; }

    public boolean isHovered() { return hovered || button.isHovered(); }

    @Override public void paint(UiPainter painter) {
        if (isHovered() && !Control.neutralPaint()) {
            painter.surface(bounds(), palette.controlRadius(), palette.background(), 0);
            // The right-aligned button and row can have different corner masks. Keep the
            // row's corner blits behind the button's solid fill even when MC sorts batches.
            painter.nextLayer();
        }
        painter.text(label.get(), bounds().x() + 11f,
                bounds().y() + (bounds().height() - painter.lineHeight()) / 2f, palette.text());
    }
}
