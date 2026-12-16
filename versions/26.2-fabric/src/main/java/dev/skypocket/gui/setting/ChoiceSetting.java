package dev.skypocket.gui.setting;


import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** A mutually exclusive choice rendered as a segmented control in UI v2. */
public final class ChoiceSetting extends Setting {
    private final List<String> options;
    private final IntSupplier getter;
    private final IntConsumer setter;
    private final boolean rebuildsPage;

    public ChoiceSetting(String label, List<String> options, IntSupplier getter,
                         IntConsumer setter) {
        this(label, options, getter, setter, false);
    }

    public ChoiceSetting(String label, List<String> options, IntSupplier getter,
                         IntConsumer setter, boolean rebuildsPage) {
        super(label);
        this.options = List.copyOf(options);
        this.getter = getter;
        // Wrapped like every other setting subclass. This one used to store the raw setter,
        // which made it the single exception to the rule that a setting write bumps the config
        // revision - so switching an option could leave a cached page showing the old value
        // until something else invalidated it. Callers compensated by calling touch()
        // themselves, which only worked where someone remembered.
        this.setter = touch(setter);
        this.rebuildsPage = rebuildsPage;
    }

    public boolean rebuildsPage() {
        return rebuildsPage;
    }

    public List<String> options() {
        return options;
    }

    public int selected() {
        return Math.max(0, Math.min(options.size() - 1, getter.getAsInt()));
    }

    public void select(int index) {
        if (index >= 0 && index < options.size() && index != selected()) {
            setter.accept(index);
        }
    }

    @Override
    public int height() {
        return rowHeight();
    }

    @Override
    public boolean matches(String q) {
        return false;
    }
}
