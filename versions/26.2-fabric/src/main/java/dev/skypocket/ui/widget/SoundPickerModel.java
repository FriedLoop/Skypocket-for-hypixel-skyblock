package dev.skypocket.ui.widget;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Immutable search index shared by all pickers for one catalog snapshot. */
public final class SoundPickerModel {
    public enum Group { CUSTOM, BUILTIN, MINECRAFT, MOD }
    public record Preset(String name, String aliases) {}
    public record Entry(String id, String name, Group group, String key, String compact, String path) {}
    public record Row(Group group, int count, Entry entry) {
        public int height() { return entry == null ? 28 : 40; }
    }

    private static final Pattern SEPARATORS = Pattern.compile("[\\s:._/-]+");
    private final List<Entry> entries;
    private final Map<String, Entry> byId;
    private final boolean loading, failed;
    private final int fileCount;

    public SoundPickerModel(List<String> events, List<String> files, boolean loading, boolean failed) {
        this(events, files, loading, failed, Map.of());
    }

    public SoundPickerModel(List<String> events, List<String> files, boolean loading, boolean failed,
                            Map<String, Preset> presets) {
        fileCount = files.size();
        entries = new ArrayList<>();
        byId = new HashMap<>();
        this.loading = loading;
        this.failed = failed;
        for (String file : files) add(file, file, Group.CUSTOM);
        for (String event : events) {
            var preset = presets.get(event);
            if (preset != null) {
                add(event, preset.name(), Group.BUILTIN, preset.aliases());
                continue;
            }
            int colon = event.indexOf(':');
            String namespace = event.substring(0, colon);
            boolean vanilla = namespace.equals("minecraft");
            String name = title(event.substring(colon + 1));
            add(event, vanilla ? name : name + " · " + namespace, vanilla ? Group.MINECRAFT : Group.MOD);
        }
        entries.sort(java.util.Comparator.comparing(Entry::group).thenComparing(Entry::key).thenComparing(Entry::id));
    }

    private SoundPickerModel(SoundPickerModel source, boolean loading, boolean failed) {
        fileCount = source.fileCount;
        entries = source.entries;
        byId = source.byId;
        this.loading = loading;
        this.failed = failed;
    }

    public SoundPickerModel withStatus(boolean loading, boolean failed) {
        return this.loading == loading && this.failed == failed ? this : new SoundPickerModel(this, loading, failed);
    }

    boolean sharesEntries(SoundPickerModel other) { return entries == other.entries; }
    public int fileCount() { return fileCount; }
    public boolean loading() { return loading; }
    public boolean failed() { return failed; }
    public Entry find(String id) { return byId.get(id); }

    private static String normalize(String raw) {
        return SEPARATORS.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    private static String title(String path) {
        var out = new StringBuilder();
        for (String word : normalize(path).split(" ")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(word.equals("ui") ? "UI" : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return out.isEmpty() ? path : out.toString();
    }

    private void add(String id, String name, Group group) {
        add(id, name, group, "");
    }

    private void add(String id, String name, Group group, String aliases) {
        String key = normalize(aliases.isEmpty() ? id : id + " " + aliases);
        String path = group == Group.CUSTOM ? key : normalize(id.substring(id.indexOf(':') + 1));
        Entry entry = new Entry(id, name, group, key, key.replace(" ", ""), path);
        entries.add(entry);
        byId.put(id, entry);
    }

    public List<Row> filter(String query) {
        return filter(query, false);
    }

    /** Custom entries sort first. Skip event rows and group headers for a files-only list. */
    public List<Row> filterCustom(String query) {
        return filter(query, true);
    }

    private List<Row> filter(String query, boolean customOnly) {
        String q = normalize(query.replace('·', ' '));
        String[] tokens = q.split(" ");
        var rows = new ArrayList<Row>();
        var exact = new ArrayList<Entry>();
        var prefix = new ArrayList<Entry>();
        var other = new ArrayList<Entry>();
        for (Group group : Group.values()) {
            if (customOnly && group != Group.CUSTOM) continue;
            exact.clear();
            prefix.clear();
            other.clear();
            for (Entry e : customOnly ? entries.subList(0, fileCount) : entries) {
                if (e.group != group) continue;
                if (q.isEmpty() || e.key.equals(q) || e.path.equals(q)) exact.add(e);
                else if (e.key.startsWith(q) || e.path.startsWith(q)) prefix.add(e);
                else if (matches(e, tokens)) other.add(e);
            }
            int count = exact.size() + prefix.size() + other.size();
            if (count == 0 && !(group == Group.CUSTOM && q.isEmpty())) continue;
            if (!customOnly) rows.add(new Row(group, count, null));
            for (var bucket : List.of(exact, prefix, other))
                for (Entry e : bucket) rows.add(new Row(group, 0, e));
        }
        return rows;
    }

    private static boolean matches(Entry e, String[] tokens) {
        for (String token : tokens)
            if (!e.key.contains(token) && !e.compact.contains(token)) return false;
        return true;
    }
}
