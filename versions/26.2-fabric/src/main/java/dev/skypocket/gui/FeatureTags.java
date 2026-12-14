package dev.skypocket.gui;

import dev.skypocket.gui.widget.ClickGuiStyle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The tags shown on a module card, shared by the card painter and the search filter.
 *
 * <p>Keeping the list in one place is what makes the search and the visible pills stay in sync: a
 * new kind of tag only needs to be added here, or it would be drawn on cards but never match a
 * query (or the reverse).
 */
final class FeatureTags {
    private FeatureTags() {
    }

    /** One pill: its three-letter label and its outline colour. */
    record Tag(String text, int color) {
    }

    /**
     * The tags for {@code feature}, in the order they are painted on its card.
     *
     * <p>Scope and status lead; the category comes last because it is the least surprising - the
     * sidebar has already told the reader which domain they are looking at. All three are limited to
     * three characters so the row keeps a steady rhythm and fits without wrapping.
     */
    static List<Tag> of(Feature feature) {
        List<Tag> tags = new ArrayList<>(3);
        if (feature.skyBlockOnly()) {
            tags.add(new Tag("SKB", ClickGuiStyle.tagSkyblock()));
        }
        if (feature.wip()) {
            tags.add(new Tag("WIP", ClickGuiStyle.tagWip()));
        }
        String code = feature.category().code();
        if (!code.isEmpty()) {
            tags.add(new Tag(code, ClickGuiStyle.accent()));
        }
        return tags;
    }

    /** Whether any tag label contains {@code query}, ignoring case. */
    static boolean matches(Feature feature, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        for (Tag tag : of(feature)) {
            if (tag.text().toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }
}
