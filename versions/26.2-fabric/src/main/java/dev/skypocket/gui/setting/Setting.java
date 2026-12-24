package dev.skypocket.gui.setting;


import dev.skypocket.config.ConfigManager;
import dev.skypocket.i18n.Localization;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/** Declarative description of a single settings row in the Click GUI. UI v2 renders these directly. */
public abstract class Setting {
    private static final int ROW_HEIGHT = 52;

    /** Fixed row height: 20px widget + 5px spacing. */
    /**
     * Row height, from the theme's measurements.
     *
     * <p>One value for every row: the second line that {@code .hint()} used to add made those rows 38 px
     * and broke the page's rhythm, so hints became hover tooltips and the height is uniform again.
     */
    public static int rowHeight() {
        return ROW_HEIGHT;
    }
    protected final String label;

    /** The untranslated label; the page draws immediate rows itself and needs it. */
    public String label() {
        return label;
    }

    protected Setting(String label) {
        this.label = label;
    }

    /**
     * Whether the row is built at all. This is what lets a module hide the settings that only apply
     * to one of its modes (two display styles, say) instead of leaving dead controls for the other
     * one on screen.
     */
    private BooleanSupplier visibleWhen = () -> true;

    /**
     * Hides this row while {@code predicate} is false. Returns {@code this} so it can be chained onto
     * a constructor call inside a settings list.
     */
    public Setting visibleWhen(BooleanSupplier predicate) {
        this.visibleWhen = predicate;
        return this;
    }

    /** Whether the panel should build this row right now. */
    public boolean isVisible() {
        return visibleWhen.getAsBoolean();
    }

    /**
     * A short hover note for settings whose purpose is not obvious from their label. It is drawn by
     * the page tooltip layer rather than by the row itself, so no setting subclass handles it.
     */
    private String hint;

    /**
     * The row's full height - identical to {@link #height()} now that notes are tooltips.
     *
     * <p>Rows used to reserve 13 px for the note line. Once rows moved to page drawing the note was no
     * longer drawn for them, but the space was still reserved: the page showed gaps that depended on
     * whether a row happened to carry a note. Notes are hover tooltips now, so every row is one height.
     */
    public int totalHeight() {
        return height();
    }

    /** Attaches a note to this row; chainable onto a constructor call. */
    public Setting hint(String text) {
        this.hint = text;
        return this;
    }

    public String hint() {
        return hint;
    }

    /** Vertical space (px) this setting occupies. */
    public abstract int height();

    private java.util.Set<String> targets;

    /** Restrict the row (or whole group) to specific HUDs. No arguments means module only. */
    public final Setting hudTargets(String... ids) {
        targets = java.util.Set.of(ids);
        return this;
    }

    public final Setting moduleOnly() {
        return hudTargets();
    }

    final boolean appliesTo(String target) {
        return target == null || targets == null || targets.contains(target);
    }

    public final boolean explicitlyTargets(String target) {
        return targets != null && targets.contains(target);
    }

    // The binding travels with the row when the HUD editor takes a subset of the page.
    Runnable restore;
    Object factoryValue;
    BooleanSupplier modified;
    boolean preserve;
    boolean shared;

    /** Layout fields can be edited here but belong to the HUD position editor. */
    public final Setting preserveOnReset() {
        preserve = true;
        return this;
    }

    public final Setting sharedOnReset() {
        shared = true;
        return this;
    }

    /**
     * Wraps a setting's write so the Click GUI panel cache notices it.
     *
     * <p>The definitions and the panel settings write plain config fields - no
     * {@link ConfigManager#save()} - while the panel cache keys on
     * {@link ConfigManager#revision()}. Without this wrapper a toggle left the cached panel on
     * screen until some other part of the key changed (moving the mouse, or the 600-frame
     * backstop), which is the "switching a module updates the button very slowly, it feels laggy"
     * report. Every setter a {@code Setting} hands to a widget goes through here.
     */
    protected static <T> Consumer<T> touch(Consumer<T> setter) {
        return v -> {
            setter.accept(v);
            ConfigManager.touch();
        };
    }

    /** Double overload of {@link #touch(Consumer)} (sliders). */
    protected static DoubleConsumer touch(DoubleConsumer setter) {
        return v -> {
            setter.accept(v);
            ConfigManager.touch();
        };
    }

    /** Int overload of {@link #touch(Consumer)} (colour channels). */
    protected static IntConsumer touch(IntConsumer setter) {
        return v -> {
            setter.accept(v);
            ConfigManager.touch();
        };
    }


    public boolean searchable() {
        return label != null && !label.isBlank();
    }

    /** Whether this setting matches the search query (case-insensitive, both languages). */
    public boolean matches(String q) {
        if (!searchable()) {
            return false;
        }
        return Localization.matches(label, q);
    }
}
