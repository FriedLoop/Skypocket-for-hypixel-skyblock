package dev.skypocket.gui.setting;

import dev.skypocket.ui.widget.SoundPickerModel;
import dev.skypocket.ui.widget.SoundBrowser;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Persist the literal ID even when the current catalog cannot resolve it. */
public final class SoundSetting extends Setting {
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private final Supplier<SoundPickerModel> catalog;
    private final Runnable refresh;
    private Supplier<SoundBrowser.Preview> previews;
    private Supplier<SoundBrowser.Imports> imports;

    public SoundSetting imports(Supplier<SoundBrowser.Imports> factory) {
        imports = factory;
        return this;
    }

    public SoundBrowser.Imports newImports() {
        return imports == null ? null : imports.get();
    }

    public SoundSetting preview(Supplier<SoundBrowser.Preview> factory) {
        previews = factory;
        return this;
    }

    public SoundBrowser.Preview newPreview() {
        return previews == null ? null : previews.get();
    }

    public SoundSetting(String label, Supplier<String> getter, Consumer<String> setter,
                        Supplier<SoundPickerModel> catalog, Runnable refresh) {
        super(label);
        this.getter = getter;
        this.setter = touch(setter);
        this.catalog = catalog;
        this.refresh = refresh;
    }

    @Override public int height() { return rowHeight(); }
    public String value() { return getter.get(); }
    public SoundPickerModel catalog() { return catalog.get(); }
    public void refresh() { refresh.run(); }
    public void select(String id) {
        if (!Objects.equals(id, value())) setter.accept(id);
    }
}
