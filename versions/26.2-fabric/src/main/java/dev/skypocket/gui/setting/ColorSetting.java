package dev.skypocket.gui.setting;


import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * An editable colour: the row is drawn by the page, and opening it shows the immediate picker
 */
public final class ColorSetting extends Setting {
    private final IntSupplier getter;
    private final IntConsumer setter;

    public ColorSetting(String label, IntSupplier getter, IntConsumer setter) {
        super(label);
        this.getter = getter;
        this.setter = touch(setter);
    }

    @Override public int height() {
        return rowHeight();
    }

    /** The row is drawn by the page; only the picker below it needs to be a widget. */

    public int value() { return getter.getAsInt(); }

    /** Writes a new colour, for hosts that draw the picker themselves. */
    public void setValue(int argb) { setter.accept(argb); }
}
