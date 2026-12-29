package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.widget.WidgetPalette;

/** Maps the existing ClickGUI theme tokens onto the reusable widget palette. */
public final class Ui2Theme {
    private Ui2Theme() {
    }

    public static WidgetPalette palette() {
        return palette(ClickGuiStyle.card());
    }

    public static WidgetPalette floatingPalette() {
        return palette(ClickGuiStyle.popup());
    }

    private static WidgetPalette palette(int surface) {
        return new WidgetPalette(
                surface,
                ClickGuiStyle.popup(),
                ClickGuiStyle.button(),
                ClickGuiStyle.buttonHover(),
                ClickGuiStyle.accent(),
                ClickGuiStyle.outline(),
                ClickGuiStyle.accent(),
                ClickGuiStyle.text(),
                ClickGuiStyle.textMuted(),
                ClickGuiStyle.accent(),
                ClickGuiStyle.field(),
                ClickGuiStyle.fieldInner(),
                ClickGuiStyle.sliderTrack(),
                ClickGuiStyle.switchOn(),
                ClickGuiStyle.switchOff(),
                ClickGuiStyle.onAccent(),
                ClickGuiStyle.description(),
                ClickGuiStyle.scrollbarTrack(),
                ClickGuiStyle.scrollbarThumb(),
                ClickGuiStyle.selection(),
                ClickGuiStyle.cardRadius(),
                ClickGuiStyle.controlRadius(),
                ClickGuiStyle.PILL);
    }
}
