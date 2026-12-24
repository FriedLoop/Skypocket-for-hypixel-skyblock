package dev.skypocket.gui.setting;


import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A collapsible group of settings, optionally with its own on/off switch.
 *
 * <p>The switch belongs to groups that are real sub-features: it writes that feature's own enable
 * flag, so turning it off actually stops the feature (and an existing config keeps meaning what it
 * did). A group that is only a cluster of parameters - a position, a set of colours - has no flag
 * to write and gets a header without a switch; it still folds away, there is just nothing to turn
 * off. A switch that did nothing would be worse than none.
 *
 * <p>Children keep the full width of the page (no indent): the group header's darker surface and
 * its "+/-" indicator already say what belongs to what, and indenting would mean shrinking the
 * pickers and grids whose layouts are tuned to the full width.
 */
public final class GroupSetting extends Setting {
    /** Null when the group has no switch of its own. */
    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;
    private final List<Setting> children;
    private GroupSetting source;

    /** Project a group without wrapping its setter again or resetting excluded children. */
    private GroupSetting(GroupSetting group, List<Setting> rows) {
        super(group.label());
        source = group;
        subtitle = group.subtitle;
        children = List.copyOf(rows);
        getter = group.getter;
        setter = group.setter;
        restore = group.restore;
        preserve = group.preserve;
        shared = group.shared;
        visibleWhen(group::isVisible);
    }

    GroupSetting project(List<Setting> rows) {
        return new GroupSetting(this, rows);
    }

    public GroupSetting source() { return source == null ? this : source; }

    private String subtitle = "";

    /** A section without a switch. */
    public GroupSetting(String label, List<Setting> children) {
        this(label, null, null, children);
    }

    /** A sub-feature: the switch writes {@code setter}'s feature flag. */
    public GroupSetting(String label, BooleanSupplier getter, Consumer<Boolean> setter,
                        List<Setting> children) {
        super(label);
        this.getter = getter;
        this.setter = getter == null ? null : touch(setter);
        this.children = List.copyOf(children);
    }

    /** Explanation rendered under the card header. */
    public GroupSetting subtitle(String text) {
        this.subtitle = text == null ? "" : text;
        return this;
    }

    public String subtitle() { return subtitle; }

    @Override public int height() {
        int h = rowHeight();
        for (Setting child : children) {
            if (child.isVisible()) {
                h += child.totalHeight();
            }
        }
        return h;
    }

    public List<Setting> children() { return children; }

    public boolean hasSwitch() { return getter != null; }

    public boolean switchValue() { return getter != null && getter.getAsBoolean(); }

    void restoreValue(boolean value) { setter.accept(value); }

    public void toggleSwitch() {
        if (getter != null) {
            setter.accept(!getter.getAsBoolean());
        }
    }

    /** A group matches when its own label or any child does, so search still reaches children. */
    @Override public boolean matches(String q) {
        if (super.matches(q)) {
            return true;
        }
        for (Setting child : children) {
            if (child.isVisible() && child.matches(q)) {
                return true;
            }
        }
        return false;
    }
}
