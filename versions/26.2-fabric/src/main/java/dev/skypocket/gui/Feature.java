package dev.skypocket.gui;

import java.util.Locale;

import dev.skypocket.gui.setting.Setting;

import java.util.List;
import java.util.Set;

/**
 * The standard contract every Click GUI feature follows. A feature is a toggleable
 * unit identified by a stable {@link #id()}, grouped under a {@link #category()}, and
 * optionally exposing a declarative list of {@link Setting}s.
 *
 * <p>Whether a feature {@link #hasSettings()} drives how the panel renders its card:
 * a feature without settings shows a disabled "no settings" button and is only
 * togglable, while a feature with settings opens the shared UI v2 settings page.
 *
 * <p>This interface is the feature template: a new feature is added by providing these
 * members (typically via {@link Module}) and registering an instance in
 * {@link ModuleRegistry}.
 */
public interface Feature {

    /** Stable identifier, used to look up the feature's icon texture. */
    String id();

    /** Localized display name (current UI language). */
    String name();

    /** Source (Chinese) name, so search works across languages. */
    String rawName();

    Category category();

    /** Optional cross-category capabilities, fixed for the lifetime of this module. */
    default Set<FeatureTag> functionalTags() {
        return Set.of();
    }

    /** Whether the feature is meaningful only on Hypixel SkyBlock; used for the SB badge. */
    default boolean skyBlockOnly() {
        return false;
    }

    /**
     * Whether the feature is still being worked on; used for the WIP badge.
     *
     * <p>A declaration, not a behaviour switch: nothing gates on this. It exists so a card can say
     * "this is not finished" instead of a player discovering it.
     */
    default boolean wip() {
        return false;
    }

    /** Whether the module card should show a live warning icon right now. */
    default boolean warningVisible() {
        return false;
    }

    /** Tooltip text for the warning icon, or null when the module has no warning. */
    default String warningTooltip() {
        return null;
    }

    boolean isEnabled();

    void setEnabled(boolean value);

    List<Setting> settings();

    /** Convenience: whether the feature exposes any settings. */
    default boolean hasSettings() {
        return !settings().isEmpty();
    }

    /** Whether the name matches the query (both localized and source). */
    default boolean matchesName(String query) {
        String q = query.toLowerCase(Locale.ROOT);
        return name().toLowerCase(Locale.ROOT).contains(q) || dev.skypocket.i18n.Localization.matches(rawName(), q);
    }

    /** Whether any setting matches the query. */
    default boolean matchesAnySetting(String query) {
        String q = query.toLowerCase(Locale.ROOT);
        for (Setting s : settings()) {
            if (s.isVisible() && s.matches(q)) {
                return true;
            }
        }
        return false;
    }

    /** Whether any card tag (scope, status, category or capability) matches the query. */
    default boolean matchesTag(String query) {
        return FeatureTags.matches(this, query);
    }

    /** Total expanded height in px, derived from the settings list. */
    default int settingsHeight() {
        int h = 0;
        for (Setting s : settings()) {
            if (s.isVisible()) {
                h += s.totalHeight();
            }
        }
        return h;
    }
}
