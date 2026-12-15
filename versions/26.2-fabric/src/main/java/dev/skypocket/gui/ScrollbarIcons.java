package dev.skypocket.gui;

import dev.skypocket.ui.widget.Scrollbar;

/**
 * Supplies the scrollbar's chevron end indicators from the ClickGUI icon atlas.
 *
 * <p>The scrollbar is painted by the UI kernel, which cannot import the GUI layer (and so cannot
 * reach {@link IconAtlas}). It exposes a painter hook instead, and the client installs this
 * implementation once during setup.
 */
public final class ScrollbarIcons {
    private ScrollbarIcons() {
    }

    /** Installs the chevron painter on the kernel scrollbar. Call once during client init. */
    public static void install() {
        Scrollbar.endIconPainter((painter, box, up, color) -> IconAtlas.paint(painter,
                up ? IconAtlas.Icon.CHEVRON_UP : IconAtlas.Icon.CHEVRON_DOWN, box, color));
    }
}
