package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.i18n.Localization;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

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
    record Tag(String text, IntSupplier tint, Supplier<String> hint) {
        Tag(String text, IntSupplier tint, String key) {
            this(text, tint, () -> Localization.tr(key));
        }

        int color() { return tint.getAsInt(); }
        String tooltip() { return hint.get(); }
    }

    /** Scope, status, category, then optional capabilities in declaration order. */
    static List<Tag> of(Feature feature) {
        List<Tag> tags = new ArrayList<>(3);
        if (feature.skyBlockOnly()) {
            tags.add(new Tag("SKB", ClickGuiStyle::tagSkyblock, "此模块为 SkyBlock 模块"));
        }
        if (feature.wip()) {
            tags.add(new Tag("WIP", ClickGuiStyle::tagWip, "此模块正在开发中"));
        }
        Category category = feature.category();
        if (!category.code().isEmpty()) {
            tags.add(new Tag(category.code(), ClickGuiStyle::accent,
                    () -> Localization.tr("此模块属于{category}分类")
                            .replace("{category}", Localization.tr(category.label()))));
        }
        if (!feature.functionalTags().isEmpty()) {
            for (FeatureTag tag : FeatureTag.values()) {
                if (feature.functionalTags().contains(tag)) {
                    tags.add(new Tag(tag.name(), ClickGuiStyle::functionalTag, tag.label()));
                }
            }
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
