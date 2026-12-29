package dev.skypocket.gui;

import dev.skypocket.config.ClickGuiSoundConfig;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.SoundLibrarySetting;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** One instance per screen. Reinitialization and returns from a child share this gate. */
public final class PanelAudio {
    final Supplier<SoundLibrarySetting> library;
    final Function<ClickGuiSoundConfig, GroupSetting> settings;
    private final Consumer<Object> opened, clicked, stopped;
    private final BooleanSupplier previewActive;
    private final Predicate<Object> sliderChanged;
    private boolean clickAvailable, sliderAvailable;
    private boolean consumed;

    public PanelAudio(Supplier<SoundLibrarySetting> library, Function<ClickGuiSoundConfig, GroupSetting> settings,
                      Consumer<Object> opened, Consumer<Object> clicked, Consumer<Object> stopped,
                      BooleanSupplier previewActive, Predicate<Object> sliderChanged) {
        this.sliderChanged = sliderChanged;
        this.library = library;
        this.settings = settings;
        this.opened = opened;
        this.clicked = clicked;
        this.stopped = stopped;
        this.previewActive = previewActive;
    }

    // Press and release share a gesture. A key press starts its own action. Snapshot preview
    // ownership before a selection closes the picker and stops its preview.
    void beginInput() { clickAvailable = sliderAvailable = !previewActive.getAsBoolean(); }

    void click() {
        if (!clickAvailable) return;
        clickAvailable = false;
        sliderAvailable = false;
        clicked.accept(this);
    }

    boolean slider() {
        if (!sliderAvailable || !sliderChanged.test(this)) return false;
        clickAvailable = false;
        return true;
    }

    void reveal(boolean loading) {
        if (consumed || loading) return;
        consumed = true;
        opened.accept(this);
    }

    void close() {
        sliderAvailable = false;
        consumed = true;
        stopped.accept(this);
    }
}
