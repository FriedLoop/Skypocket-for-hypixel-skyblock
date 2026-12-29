package dev.skypocket.gui.setting;

import java.util.Locale;

import dev.skypocket.config.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import dev.skypocket.i18n.Localization;
import java.util.function.Supplier;

/**
 * A dropdown picker with a live search field. Collapsed it is a single row
 * showing the current value; clicking it expands into a search box plus a
 * scrollable, filterable option list (reusing the shared text-field focus).
 */
public final class DropdownSetting extends Setting {
    private static final int LIST_ROWS = 8;

    private final Supplier<List<String>> options;
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private Consumer<String> restoreSetter;
    private Function<String, String> labelFor = Localization::tr;
    private Function<String, String> groupFor = id -> "";

    /** Options stay keyed by their stored value even when two groups share a display name. */
    public DropdownSetting grouped(Function<String, String> label, Function<String, String> group) {
        labelFor = label;
        groupFor = group;
        return this;
    }

    public String optionLabel(String id) { return labelFor.apply(id); }
    public String groupLabel(String id) { return groupFor.apply(id); }

    public String caption(String id) {
        String group = groupLabel(id);
        return group.isEmpty() ? optionLabel(id) : group + " · " + optionLabel(id);
    }

    /** Search text; kept on the setting so panel scrolling doesn't lose it. */
    private String filter = "";

    public DropdownSetting(String label, Supplier<List<String>> options,
                           Supplier<String> getter, Consumer<String> setter) {
        super(label);
        this.options = options;
        this.getter = getter;
        this.setter = touch(setter);
        this.restoreSetter = this.setter;
    }

    private static final int ITEM_H = 28;

    @Override public int height() {
        return rowHeight();
    }

    /**
     * Filter text, with a cache invalidation.
     *
     * <p>The panel is drawn from a cached texture keyed on things like the scroll offset and the
     * hover cell; neither the filter nor the list's scroll position is part of that key, so typing in
     * the search box only became visible after the mouse moved and changed the hover cell. Touching
     * the config revision (which <em>is</em> in the key) makes the change appear immediately - and it
     * also makes the scroll case below work.
     */
    public void setFilter(String value) {
        filter = value;
        dev.skypocket.config.ConfigManager.touch();
    }

    public String value() { return getter.get(); }

    public List<String> options() { return options.get(); }

    /** A manual edit may have side effects on other controls that reset must skip. */
    public DropdownSetting restoreWith(Consumer<String> setter) {
        restoreSetter = touch(setter);
        return this;
    }

    boolean independent() { return restoreSetter == setter; }

    void restoreValue(String value) { restoreSetter.accept(value); }

    /** Picks an option. */
    public void select(String option) {
        setter.accept(option);
    }

    public static int itemHeight() { return ITEM_H; }

    public static int listHeight() { return LIST_ROWS * ITEM_H; }

    public int scrollIndex() { return scrollIndex; }

    /** Scrolls the option list; invalidates the cache for the same reason {@link #setFilter} does. */
    public void scrollBy(int amount) {
        scrollIndex += amount;
        dev.skypocket.config.ConfigManager.touch();
    }

    /** Options matching the filter, refreshed only when the filter text changes. */
    public List<String> filtered() {
        String key = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        if (key.equals(lastFilter)) {
            return filteredCache;
        }
        lastFilter = key;
        List<String> all = options.get();
        List<String> out = new ArrayList<>();
        for (String option : all) {
            if (key.isEmpty() || option.toLowerCase(Locale.ROOT).contains(key)) {
                out.add(option);
            }
        }
        filteredCache = out;
        scrollIndex = 0;
        return out;
    }

    /** Keeps the scroll index inside the list - call after scrolling or filtering. */
    public void clampScroll(int visibleRows) {
        int max = Math.max(0, filtered().size() - Math.max(1, visibleRows));
        scrollIndex = Math.max(0, Math.min(max, scrollIndex));
    }

    private int scrollIndex;
    private List<String> filteredCache = List.of();
    private String lastFilter;

}
