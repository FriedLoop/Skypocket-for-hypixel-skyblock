package dev.skypocket.gui.crosshair;

import dev.skypocket.crosshair.CrosshairEditor;
import dev.skypocket.crosshair.CrosshairStore.Entry;
import dev.skypocket.config.ModConfig;
import dev.skypocket.render.gui.GuiPixels;
import dev.skypocket.ui.mc.McUiPainter;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.ui.widget.WidgetPalette;

import static dev.skypocket.i18n.Localization.tr;

final class PresetTile extends Control {
    private final Entry entry;
    private final CrosshairEditor editor;
    private final Runnable apply, menu;
    private boolean managing;
    private PresetThumbnail thumbnail;
    private final java.util.function.Consumer<Entry> preview;

    PresetTile(Entry entry, CrosshairEditor editor, Runnable apply, Runnable menu,
               java.util.function.Consumer<Entry> preview, Style style, WidgetPalette palette) {
        super(style, palette);
        this.entry = entry;
        this.editor = editor;
        this.apply = apply;
        this.menu = menu;
        this.preview = preview;
    }

    @Override public void onHoverChanged(boolean hovered) {
        super.onHoverChanged(hovered);
        if (entry.preset() != null) preview.accept(hovered ? entry : null);
    }

    @Override public boolean onPointerDown(PointerEvent event) {
        pressed = event.isLeft() || event.isRight();
        managing = event.isRight();
        return true;
    }

    @Override public boolean onPointerUp(PointerEvent event) {
        boolean run = pressed && contains(event.x() - ancestorOffsetX(), event.y() - ancestorOffsetY());
        pressed = false;
        if (run) {
            if (managing) menu.run();
            else activate();
        }
        return true;
    }

    @Override protected void activate() {
        if (entry.preset() == null) menu.run();
        else apply.run();
        emitClick();
    }

    @Override public void paint(UiPainter p) {
        Rect b = bounds();
        boolean selected = entry == editor.current();
        int fill = liveHover() ? palette.hover() : selected ? palette.field() : background();
        p.surface(b, palette.controlRadius(), fill, focused && !neutralPaint() ? palette.focus() : 0);
        float cx = b.x() + b.width() / 2;
        float cy = b.y() + (b.height() - p.lineHeight()) / 2;
        var design = entry.preset();
        if (design != null) {
            // A neutral pad keeps white reticles visible even on a light theme.
            float side = Math.min(38, b.height() - p.lineHeight() - 6);
            p.fillRounded(new Rect(cx - side / 2, cy - side / 2, side, side), palette.controlRadius(), 0xFF555D69);
            int unit = Math.max(1, (int) ((side - 4) / ModConfig.GRID));
            float step = p instanceof McUiPainter ? GuiPixels.deviceStep() : 1f;
            if (thumbnail == null || !thumbnail.matches(unit, step))
                thumbnail = new PresetThumbnail(design, unit, step);
            thumbnail.paint(p, cx, cy);
        }
        if (design == null) p.text("!", cx - 3, cy - p.lineHeight() / 2, palette.text());
        if (selected) p.fillRounded(new Rect(b.right() - 12, b.y() + 6, 6, 6), 3, palette.accent());
        if (entry.builtin()) p.textScaled(tr("内置"), b.x() + 5, b.y() + 4, palette.muted(), .66f);
        String name = p.fitRaw(CrosshairPresetPanel.title(entry), b.width() - 10);
        p.textRaw(name, cx - p.textWidthRaw(name) / 2, b.bottom() - p.lineHeight() - 4, palette.text());
    }
}
