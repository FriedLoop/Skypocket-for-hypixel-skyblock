package dev.skypocket.gui.setting;

import dev.skypocket.gui.OneClickScreen;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A labeled on/off switch, the same animated control the group headers use. */
public final class BooleanSetting extends Setting {
    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;

    /**
     * Drawn and handled by the page instead of a widget - see {@code OneClickScreen}. Rows that are
     * immediate can be clipped and scrolled, which is what the theme studio's preview needs.
     */

    public boolean value() { return getter.getAsBoolean(); }

    void restoreValue(boolean value) { setter.accept(value); }

    public void toggle() { setter.accept(!getter.getAsBoolean()); }

    public BooleanSetting(String label, BooleanSupplier getter, Consumer<Boolean> setter) {
        super(label);
        this.getter = getter;
        this.setter = touch(setter);
    }

    @Override public int height() { return rowHeight(); }
}
