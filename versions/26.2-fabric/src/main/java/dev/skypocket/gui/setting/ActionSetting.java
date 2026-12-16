package dev.skypocket.gui.setting;

import dev.skypocket.i18n.Localization;

import java.util.function.Supplier;

/** A button that runs an action; supports a static or dynamic label. */
public final class ActionSetting extends Setting {
    private final Supplier<String> display;
    private final Runnable action;

    public ActionSetting(String label, Runnable action) {
        this(() -> Localization.tr(label), action);
    }

    public ActionSetting(Supplier<String> display, Runnable action) {
        super(null);
        this.display = display;
        this.action = action;
    }

    @Override public int height() { return rowHeight(); }

    /** A button is pure drawing plus a callback, so the page draws it like any other row. */

    /** The already-translated caption. */
    public String text() { return display.get(); }

    public void run() { action.run(); }

    @Override public boolean matches(String q) { return false; }
}
