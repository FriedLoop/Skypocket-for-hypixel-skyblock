package dev.skypocket.gui;

import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.i18n.Localization;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

/** Keep the exact row: labels can repeat in different groups on the same page. */
record SearchResult(Feature feature, Setting setting, List<String> groups) {
    /** One screen owns this snapshot. The grid, both sidebars and the overlay share a traversal. */
    static final class Index {
        private String query;
        private long revision;
        private List<SearchResult> hits = List.of();
        private List<Feature> matches = List.of();

        Index update(List<Feature> features, String text, long configRevision) {
            if (text.equals(query) && revision == configRevision) return this;
            hits = find(features, text);
            matches = text.isBlank() ? features : modules(hits);
            revision = configRevision;
            query = text;
            return this;
        }

        List<SearchResult> hits() { return hits; }
        List<Feature> matches() { return matches; }
    }

    private record Ranked(SearchResult hit, int rank) {}

    private static List<Feature> modules(List<SearchResult> hits) {
        return hits.stream().map(SearchResult::feature).distinct().toList();
    }

    static List<Feature> matchingFeatures(List<Feature> features, String query) {
        return query == null || query.isBlank() ? features : modules(find(features, query));
    }

    static List<SearchResult> find(List<Feature> features, String query) {
        if (query.isBlank()) return List.of();
        SearchQuery q = new SearchQuery(query);
        List<Ranked> results = new ArrayList<>();
        for (Feature feature : features) {
            var module = q.module(feature);
            if (module.rank() > 0) results.add(new Ranked(new SearchResult(feature, null, List.of()), module.rank()));
            collect(results, feature, feature.settings(), List.of(), q, module);
        }
        results.sort(Comparator.comparingInt(Ranked::rank).reversed());
        return results.stream().map(Ranked::hit).toList();
    }

    private static void collect(List<Ranked> results, Feature feature, List<Setting> rows,
                                List<String> parents, SearchQuery query, SearchQuery.Match path) {
        for (Setting row : rows) {
            if (!row.isVisible() || row.label() == null) continue;
            boolean group = row instanceof GroupSetting;
            if (!group && !row.searchable()) continue;
            var match = query.child(path, row.label(), group ? SearchQuery.Field.GROUP : SearchQuery.Field.SETTING);
            if (match.rank() > 0) {
                results.add(new Ranked(new SearchResult(feature, row, parents), match.rank()));
            }
            if (row instanceof GroupSetting nested) {
                var pathLabels = new ArrayList<>(parents);
                pathLabels.add(nested.label());
                collect(results, feature, nested.children(), List.copyOf(pathLabels), query, match);
            }
        }
    }

    String title() {
        if (setting == null) return feature.name();
        StringBuilder title = new StringBuilder(feature.name());
        for (String group : groups) title.append("  ›  ").append(Localization.tr(group));
        return title.append("  ›  ").append(Localization.tr(setting.label())).toString();
    }
}
