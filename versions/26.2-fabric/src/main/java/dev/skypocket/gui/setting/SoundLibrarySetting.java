package dev.skypocket.gui.setting;

import dev.skypocket.ui.widget.SoundBrowser;
import dev.skypocket.ui.widget.SoundPickerModel;

import java.util.function.Supplier;

/** A management action with no config value or default to restore. */
public final class SoundLibrarySetting extends Setting {
    public final Supplier<SoundPickerModel> catalog;
    public final Runnable refresh;
    public final Supplier<SoundBrowser.Preview> preview;
    public final Supplier<SoundBrowser.Imports> imports;

    public SoundLibrarySetting(Supplier<SoundPickerModel> catalog, Runnable refresh,
                               Supplier<SoundBrowser.Preview> preview, Supplier<SoundBrowser.Imports> imports) {
        super("自定义音效库");
        this.catalog = catalog;
        this.refresh = refresh;
        this.preview = preview;
        this.imports = imports;
    }

    @Override public int height() { return rowHeight(); }
}
