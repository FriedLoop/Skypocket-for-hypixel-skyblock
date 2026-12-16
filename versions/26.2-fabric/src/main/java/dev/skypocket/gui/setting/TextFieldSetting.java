package dev.skypocket.gui.setting;


import java.util.function.Consumer;
import java.util.function.Supplier;

/** A single-line text input. */
public final class TextFieldSetting extends Setting {
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private final String placeholder;

    public TextFieldSetting(String label, Supplier<String> getter, Consumer<String> setter) {
        this(label, getter, setter, "");
    }

    public TextFieldSetting(String label, Supplier<String> getter, Consumer<String> setter,
                            String placeholder) {
        super(label);
        this.getter = getter;
        this.setter = touch(setter);
        this.placeholder = placeholder == null ? "" : placeholder;
    }

    @Override public int height() { return rowHeight(); }

    public String value() { return getter.get(); }

    public String placeholder() { return placeholder; }

    public void setValue(String value) { setter.accept(value); }
}
