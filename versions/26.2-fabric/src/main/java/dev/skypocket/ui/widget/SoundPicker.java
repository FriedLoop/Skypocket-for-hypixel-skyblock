package dev.skypocket.ui.widget;

import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.SoundPickerModel.Entry;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.skypocket.ui.widget.SoundBrowser.Icons;
import dev.skypocket.ui.widget.SoundBrowser.Indicator;
import dev.skypocket.ui.widget.SoundBrowser.Labels;
import dev.skypocket.ui.widget.SoundBrowser.Preview;

/** Setting row and anchored popup. Only explicit choices write the setting. */
public final class SoundPicker extends SoundPopup {
    private final Preview preview;
    private final Control previewButton;
    private final Labels labels;
    private final Supplier<String> selected;
    private final Consumer<String> select;
    private String errorCaption;

    public SoundPicker(Labels labels, Supplier<String> selected, Consumer<String> select,
                       Supplier<SoundPickerModel> catalog, Runnable refresh, Supplier<InputRouter> router,
                       WidgetPalette palette, WidgetPalette floating, Preview preview, Icons icons) {
        super(labels, selected, catalog, refresh, router, palette, floating, preview, icons, null);
        this.labels = labels;
        this.preview = preview;
        previewButton = preview == null ? null : new PreviewButton(palette);
        if (previewButton != null) add(previewButton);
        this.selected = selected;
        this.select = select;
    }

    @Override public boolean syncCatalog() {
        boolean updated = browser.syncCatalog();
        // The button paints live. Only a change of inline error text affects the cached field width.
        String id = selected.get();
        String error = preview != null && preview.indicator(id) == Indicator.ERROR ? preview.message(id) : null;
        boolean changed = !Objects.equals(errorCaption, error);
        errorCaption = error;
        return updated || changed;
    }

    @Override void choose(String id) {
        close();
        String before = selected.get();
        if (!Objects.equals(id, before)) {
            select.accept(id);
            if (!Objects.equals(before, selected.get())) emitClick();
        }
    }

    @Override public String hint(float x, float y) {
        if (isOpen()) return browser.hint(x, y);
        if (previewButton == null || !previewButton.contains(x - ancestorOffsetX(), y - ancestorOffsetY())) return null;
        return browser.model().find(selected.get()) == null ? labels.missing() : preview.message(selected.get());
    }

    @Override public void layoutPopup(TextMeasurer measurer, float viewWidth, float viewHeight) {
        float w = Math.min(viewWidth, bounds().width());
        float below = visualY() + bounds().height() + 2;
        float above = visualY() - 2;
        float room = Math.max(above, viewHeight - below);
        float height = Math.min(Math.min(368, viewHeight), Math.max(160, room));
        browser.layout(measurer, w, height);
        float y = below + height <= viewHeight || viewHeight - below >= above ? below : above - height;
        popup().offset(Math.clamp(visualX(), 0, viewWidth - w), Math.clamp(y, 0, viewHeight - height));
    }

    private final class PreviewButton extends Control {
        PreviewButton(WidgetPalette palette) {
            super(Style.builder().position(Style.Position.ABSOLUTE).right(10).top(4)
                    .width(32).height(32).build(), palette);
        }

        @Override public boolean dynamicOverlay() { return true; }
        @Override protected void activate() {
            String id = selected.get();
            if (browser.model().find(id) != null) preview.toggle(id);
        }
        @Override public boolean onPointerUp(PointerEvent event) {
            if (!contains(event.x() - ancestorOffsetX(), event.y() - ancestorOffsetY())) pressed = false;
            return super.onPointerUp(event);
        }
        @Override public void paint(UiPainter p) {
            browser.paintPreview(p, browser.model().find(selected.get()), bounds().x(), bounds().y(), liveHover(),
                    focused && !neutralPaint(), palette);
        }
    }

    @Override public void paint(UiPainter p) {
        // Focus and an open menu only outline the inset field, never tint the entire row.
        if (liveHover()) paintFieldRow(p);
        String id = Objects.toString(selected.get(), "");
        var model = browser.model();
        Entry entry = model == null ? null : model.find(id);
        String status = model == null || model.loading() ? labels.loading()
                : model.failed() && !id.contains(":") ? labels.failed() : labels.missing();
        String value = entry == null ? status + "  " + id : browser.caption(entry);
        float y = bounds().y() + (bounds().height() - p.lineHeight()) / 2;
        if (!overlayPaint() || liveHover()) p.text(labels.label(), bounds().x() + 11, y, palette.text());
        float reserve = preview == null ? 0 : 38;
        float w = Math.min(bounds().width() - p.textWidth(labels.label()) - 36 - reserve,
                Math.max(bounds().width() / 3, p.textWidthRaw(value) + 48));
        float x = bounds().right() - 10 - reserve - w;
        p.surface(new Rect(x, bounds().y() + 4, w, 32), palette.controlRadius(),
                liveHover() ? palette.hover() : palette.field(), (focused || isOpen()) && !neutralPaint() ? palette.focus() : 0);
        p.textRaw(SoundBrowser.fit(p, value, w - 42), x + 9, y, entry == null ? palette.accent() : palette.text());
        p.text(isOpen() ? "▲" : "▼", x + w - 26, y, palette.muted());
    }

}
