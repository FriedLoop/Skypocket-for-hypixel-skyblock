package dev.skypocket.gui.setting;

import dev.skypocket.i18n.Localization;

import java.util.function.Supplier;
import java.util.function.BooleanSupplier;

/**
 * A settings row with a label on the left and an action button on the right.
 *
 * <p>The row label and the button caption are separate strings: the row says what the setting is
 * about, the button says what pressing it does. Both may be dynamic suppliers.
 */
public final class ActionSetting extends Setting {
    private final Supplier<String> rowLabel;
    private final Supplier<String> buttonLabel;
    private final Runnable action;
    private Supplier<String> description;
    private BooleanSupplier enabled = () -> true;

    public ActionSetting(String label, String buttonLabel, Runnable action) {
        this(() -> Localization.tr(label), () -> Localization.tr(buttonLabel), action);
    }

    public ActionSetting(Supplier<String> label, String buttonLabel, Runnable action) {
        this(label, () -> Localization.tr(buttonLabel), action);
    }

    public ActionSetting(Supplier<String> label, Supplier<String> buttonLabel, Runnable action) {
        super(null);
        this.rowLabel = label;
        this.buttonLabel = buttonLabel;
        this.action = action;
    }

    @Override public int height() { return rowHeight(); }

    /** The already-translated label shown at the left of the row. */
    public String labelText() { return rowLabel.get(); }

    /** The already-translated caption of the button on the right. */
    public String text() { return buttonLabel.get(); }

    public ActionSetting status(Supplier<String> description, BooleanSupplier enabled) {
        this.description = description;
        this.enabled = enabled;
        return this;
    }

    public Supplier<String> description() { return description; }
    public boolean enabled() { return enabled.getAsBoolean(); }
    public void run() { if (enabled()) action.run(); }

    @Override public boolean searchable() { return false; }
}
