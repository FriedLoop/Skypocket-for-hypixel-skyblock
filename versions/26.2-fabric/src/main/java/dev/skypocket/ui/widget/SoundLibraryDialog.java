package dev.skypocket.ui.widget;

import dev.skypocket.ui.Rect;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.PointerEvent;

import java.util.function.Supplier;

/** A file manager without a selection binding. The row and popup share a snapshot. */
public final class SoundLibraryDialog extends SoundPopup {
    public record Words(String manage, String close, String one, String units, String failed,
                        String empty, String help, String limits) {}

    private final SoundBrowser.Labels labels;
    private final Words words;

    public SoundLibraryDialog(SoundBrowser.Labels labels, Supplier<SoundPickerModel> catalog, Runnable refresh,
                              Supplier<InputRouter> router, WidgetPalette palette, WidgetPalette floating,
                              SoundBrowser.Preview preview, SoundBrowser.Icons icons, Words words) {
        super(labels, () -> null, catalog, refresh, router, palette, floating, preview, icons, words);
        this.labels = labels;
        this.words = words;
    }

    @Override public void layoutPopup(TextMeasurer measurer, float viewWidth, float viewHeight) {
        float width = Math.min(520, viewWidth > 320 ? viewWidth - 32 : viewWidth);
        float height = Math.min(440, viewHeight > 240 ? viewHeight - 32 : viewHeight);
        browser.layout(measurer, width, height);
        popup().offset((viewWidth - width) / 2, (viewHeight - height) / 2);
    }

    @Override public boolean onPointerUp(PointerEvent event) {
        if (!contains(event.x() - ancestorOffsetX(), event.y() - ancestorOffsetY())) pressed = false;
        return super.onPointerUp(event);
    }

    public String countText() { return browser.countText(); }

    @Override public void paint(UiPainter p) {
        paintFieldRow(p);
        float y = bounds().y() + (bounds().height() - p.lineHeight()) / 2;
        float width = Math.max(80, p.textWidth(words.manage) + 28);
        float x = bounds().right() - 10 - width;
        String count = countText();
        float left = bounds().x() + 11;
        float countX = x - 12 - p.textWidth(count);
        boolean showCount = countX > left + 72;
        p.textRaw(SoundBrowser.fit(p, labels.label(), (showCount ? countX : x) - left - 12), left, y, palette.text());
        if (showCount) p.text(count, countX, y, palette.muted());
        p.surface(new Rect(x, bounds().y() + 4, width, 32), palette.controlRadius(),
                liveHover() ? palette.hover() : palette.field(), focused && !neutralPaint() ? palette.focus() : 0);
        p.text(words.manage, x + (width - p.textWidth(words.manage)) / 2, y, palette.text());
    }
}
