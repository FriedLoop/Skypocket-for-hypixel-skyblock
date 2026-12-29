package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PointerEvent;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * A colour row with a v2 picker popup: SV square, hue/alpha bars, preset swatches and HEX/RGBA text
 * fields. It is a separate layer, like Dropdown, so it can escape the page's scroll clip.
 */
public final class ColorField extends Control implements dev.skypocket.ui.PopupOwner {
    private final String label;
    private final IntSupplier value;
    private final Card popup;
    private final ColorEditor editor;
    private boolean open;

    public ColorField(String label, IntSupplier value, IntConsumer setter, String closeLabel,
                      Style style, WidgetPalette palette) {
        super(style, palette);
        this.label = label;
        this.value = value;
        editor = new ColorEditor(value, setter, palette, true);
        popup = new Card(Style.builder().width(ColorEditor.CONTENT_W)
                .height(ColorEditor.CONTENT_H).padding(0f).build(), palette.forPopup());
        popup.add(editor);
        popup.visible(false);
    }

    public Box popup() {
        return popup;
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        editor.seed();
        open = true;
        popup.visible(true);
    }

    public void close() {
        open = false;
        popup.visible(false);
    }

    /** Closes only when focus left both the row and its popup. */
    public void closeIfFocusOutside(dev.skypocket.ui.UiElement focused) {
        if (!open) {
            return;
        }
        if (focused == null
                || (!focused.isDescendantOf(this) && !focused.isDescendantOf(popup))) {
            close();
        }
    }

    /** Lays the popup inside the page viewport, above the row when there is no room below. */
    public void layoutPopup(TextMeasurer measurer, float viewWidth, float viewHeight) {
        if (!open) {
            return;
        }
        float popupWidth = ColorEditor.CONTENT_W;
        float popupHeight = ColorEditor.CONTENT_H;
        LayoutEngine.layout(popup, popupWidth, popupHeight, measurer);
        // Snap to design pixels like the page cache does; otherwise the live popup can sit 1px off
        // the cached color row even though both use the same page origin.
        float anchorX = Math.round(visualX());
        float anchorY = Math.round(visualY() + bounds().height() + 2f);
        float x = Math.max(0f, Math.min(anchorX, Math.max(0f, viewWidth - popupWidth)));
        float y = anchorY >= 0f && anchorY + popupHeight <= viewHeight
                ? anchorY
                : Math.round(visualY() - popupHeight - 2f);
        // Never let a field's clip cross the page/render area; that is what made RenderPearl reject
        // the scissor while the wheel was scrolling an open popup near the bottom/top edge.
        y = Math.max(0f, Math.min(y, Math.max(0f, viewHeight - popupHeight)));
        popup.offset(x, y);
    }

    @Override
    protected void activate() {
        if (open) {
            close();
        } else {
            open();
            if (isOpen()) emitClick();
        }
    }

    @Override
    public boolean onKeyDown(KeyEvent event) {
        if (event.key() == Keys.ENTER || event.key() == Keys.SPACE) {
            activate();
            return true;
        }
        if (event.key() == Keys.ESCAPE && open) {
            close();
            return true;
        }
        return false;
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        pressed = true;
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        if (pressed) {
            activate();
        }
        pressed = false;
        return true;
    }

    @Override
    public void syncBeforePaint() {
        editor.syncFields();
    }

    @Override
    public void paint(UiPainter painter) {
        paintRowBackground(painter);
        paintFocus(painter);
        painter.text(label, bounds().x() + 11f,
                bounds().y() + (bounds().height() - painter.lineHeight()) / 2f, palette.text());
        int argb = value.getAsInt();
        float sx = bounds().right() - 46f;
        float sy = bounds().y() + 8f;
        painter.fillRounded(new Rect(sx, sy, 36f, bounds().height() - 16f), palette.controlRadius(), argb);
        String hexText = String.format("#%08X", argb);
        painter.text(hexText, sx - painter.textWidth(hexText) - 11f,
                bounds().y() + (bounds().height() - painter.lineHeight()) / 2f, palette.muted());
    }
}
