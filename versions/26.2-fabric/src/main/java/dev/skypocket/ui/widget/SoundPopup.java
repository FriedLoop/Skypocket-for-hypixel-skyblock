package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.PopupOwner;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;

import java.util.function.Supplier;

/** Shared page lifecycle for an anchored picker or a centered file manager. */
public abstract class SoundPopup extends Control implements PopupOwner {
    final SoundBrowser browser;
    private final Supplier<InputRouter> router;

    SoundPopup(SoundBrowser.Labels labels, Supplier<String> selected, Supplier<SoundPickerModel> catalog,
               Runnable refresh, Supplier<InputRouter> router, WidgetPalette palette, WidgetPalette floating,
               SoundBrowser.Preview preview, SoundBrowser.Icons icons, SoundLibraryDialog.Words library) {
        super(Style.builder().width(Dimension.percent(100)).height(40).build(), palette);
        this.router = router;
        browser = new SoundBrowser(labels, selected, library == null ? this::choose : null, catalog, refresh,
                router, floating, preview, icons, this::close, library);
    }

    void choose(String id) {}
    public boolean syncCatalog() { return browser.syncCatalog(); }
    public String hint(float x, float y) { return isOpen() ? browser.hint(x, y) : null; }

    public void tools(SoundBrowser.Imports imports, SoundBrowser.ToolLabels words) {
        browser.tools(imports, words);
    }

    @Override public Box popup() { return browser.popup(); }
    @Override public boolean isOpen() { return browser.isOpen(); }
    @Override public boolean dynamicOverlay() { return isOpen(); }
    public void focusSearch() { browser.focusSearch(); }
    public void stopPreview() { browser.stopPreview(); }
    public void dispose() { browser.dispose(); }
    public void dismissOutside() { browser.dismissOutside(); }
    public boolean popupKey(KeyEvent event) { return browser.popupKey(event); }
    public boolean inside(float x, float y) { return browser.inside(x, y); }

    @Override protected void activate() {
        if (isOpen()) close();
        else {
            browser.open();
            emitClick();
        }
    }

    public void close() {
        boolean restoreFocus = isOpen();
        browser.close();
        if (restoreFocus) router.get().focus(this);
    }

}
