package dev.skypocket.crosshair;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.skypocket.SkyPocketLog;
import dev.skypocket.config.ModConfig;
import dev.skypocket.util.FileName;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Saved crosshairs on disk, plus the built-ins.
 *
 * <p>One JSON file per preset under {@code config/skypocket/crosshairs/}, following the pattern
 * {@code ThemeStore} established for themes: presets are design assets, they are edited outside the
 * game as often as inside it, and a broken one must not be able to corrupt the player's live config.
 * Keeping them out of {@code skypocket.json} is what makes that true.
 *
 * <p>Every operation is failure-tolerant by design. A preset that cannot be read is skipped with a
 * log line rather than aborting the list; a write that fails reports {@code false} so the caller can
 * tell the player. None of these paths is worth a crash.
 */
public final class CrosshairStore {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("crosshair");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int FORMAT_VERSION = 1;
    private final Path dir;

    public CrosshairStore() {
        this(FabricLoader.getInstance().getConfigDir().resolve("skypocket/crosshairs"));
    }

    public CrosshairStore(Path dir) {
        this.dir = dir;
    }

    public record Entry(String name, boolean builtin, CrosshairPreset preset) {
        public String key() { return (builtin ? "builtin:" : "user:") + name; }
    }

    public enum Result { OK, INVALID, EXISTS, FAILED }

    /** Load once per library refresh. A legacy file can share a title with a new built-in. */
    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (String name : BuiltinCrosshairs.names())
            entries.add(new Entry(name, true, BuiltinCrosshairs.byName(name)));
        if (Files.isDirectory(dir)) {
            try (var files = Files.list(dir)) {
                files.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5)).filter(FileName::usable)
                        .sorted().forEach(n -> entries.add(new Entry(n, false, read(n))));
            } catch (IOException e) {
                LOGGER.warn("cannot list crosshair presets: {}", e.toString());
            }
        }
        return List.copyOf(entries);
    }

    private CrosshairPreset read(String name) {
        try (Reader reader = Files.newBufferedReader(file(name))) {
            return fromJson(name, GSON.fromJson(reader, JsonObject.class));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("could not read crosshair preset {}: {}", name, e.toString());
            return null;
        }
    }

    private Path file(String name) {
        return FileName.resolve(dir, name, ".json");
    }

    private boolean writable(Entry entry) {
        return entry != null && !entry.builtin() && FileName.usable(entry.name())
                && Files.isRegularFile(file(entry.name()), java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    /** A null target means create. Only a specific existing user entry permits replacement. */
    public Result save(CrosshairPreset value, Entry target) {
        if (!value.hasUsableName()) return Result.INVALID;
        if (target == null && BuiltinCrosshairs.isBuiltin(value.name())) return Result.EXISTS;
        if (target != null && (!writable(target) || !target.name().equals(value.name()))) return Result.FAILED;
        Path temp = null;
        try {
            Files.createDirectories(dir);
            Path output = file(value.name());
            temp = Files.createTempFile(dir, ".crosshair-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp)) {
                GSON.toJson(toJson(value), writer);
            }
            if (target == null) Files.move(temp, output);
            else {
                try {
                    Files.move(temp, output, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            return Result.OK;
        } catch (java.nio.file.FileAlreadyExistsException e) {
            return Result.EXISTS;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("cannot save crosshair {}: {}", value.name(), e.toString());
            return Result.FAILED;
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); }
                catch (IOException e) { LOGGER.warn("cannot clean up preset: {}", e.toString()); }
            }
        }
    }

    public Result rename(Entry entry, String name) {
        if (!writable(entry)) return Result.FAILED;
        if (!FileName.usable(name)) return Result.INVALID;
        if (entry.name().equals(name)) return Result.OK;
        if (BuiltinCrosshairs.isBuiltin(name) || Files.exists(file(name))) return Result.EXISTS;
        try {
            // Filename is authoritative, preserve unknown fields in older user files.
            Files.move(file(entry.name()), file(name));
            return Result.OK;
        } catch (IOException e) {
            LOGGER.warn("cannot rename crosshair: {}", e.toString());
            return Result.FAILED;
        }
    }

    public boolean delete(Entry entry) {
        if (!writable(entry)) return false;
        try {
            return Files.deleteIfExists(file(entry.name()));
        } catch (IOException e) {
            LOGGER.warn("cannot delete crosshair: {}", e.toString());
            return false;
        }
    }

    // ---- serialisation --------------------------------------------------------------------

    private static JsonObject toJson(CrosshairPreset preset) {
        JsonObject root = new JsonObject();
        root.addProperty("version", FORMAT_VERSION);
        root.addProperty("name", preset.name());
        root.addProperty("pixelSize", preset.pixelSize());
        root.addProperty("scale", preset.scale());
        root.addProperty("stroke", preset.stroke());
        root.addProperty("strokeWidth", preset.strokeWidth());
        // Stored as a hex string rather than a number: the value is a packed ARGB int, and Gson
        // writes those as signed decimals, which is unreadable when hand-editing a preset.
        root.addProperty("color", String.format("#%08X", preset.color()));

        // The grid as a list of row strings ("#..#"), which is compact and editable by hand compared
        // with an array of 256 booleans.
        JsonArray rows = new JsonArray();
        int n = ModConfig.GRID;
        boolean[] grid = preset.grid();
        for (int y = 0; y < n; y++) {
            StringBuilder row = new StringBuilder(n);
            for (int x = 0; x < n; x++) {
                row.append(grid != null && y * n + x < grid.length && grid[y * n + x] ? '#' : '.');
            }
            rows.add(row.toString());
        }
        root.add("rows", rows);
        return root;
    }

    private static CrosshairPreset fromJson(String name, JsonObject root) {
        if (root == null) {
            return null;
        }
        int version = root.has("version") ? root.get("version").getAsInt() : 0;
        if (version > FORMAT_VERSION) {
            LOGGER.warn("crosshair preset {} is v{} but this build knows v{}", name, version,
                    FORMAT_VERSION);
            return null;
        }

        boolean[] grid = new boolean[ModConfig.GRID * ModConfig.GRID];
        JsonArray rows = root.has("rows") ? root.getAsJsonArray("rows") : null;
        if (rows == null || rows.isEmpty()) return null;
        int n = ModConfig.GRID;
        for (int y = 0; y < Math.min(n, rows.size()); y++) {
            String row = rows.get(y).getAsString();
            for (int x = 0; x < Math.min(n, row.length()); x++) {
                grid[y * n + x] = row.charAt(x) == '#';
            }
        }
        float pixel = getFloat(root, "pixelSize", 1f);
        float scale = getFloat(root, "scale", 1f);
        float stroke = getFloat(root, "strokeWidth", 1f);
        if (!Float.isFinite(pixel) || !Float.isFinite(scale) || !Float.isFinite(stroke)) return null;
        return new CrosshairPreset(name, grid, Math.clamp(pixel, 1f, 3f), Math.clamp(scale, .25f, 4f),
                root.has("stroke") && root.get("stroke").getAsBoolean(), Math.clamp(stroke, .5f, 4f),
                parseColor(root.has("color") ? root.get("color").getAsString() : "#FFFFFFFF"));
    }

    private static float getFloat(JsonObject root, String key, float fallback) {
        return root.has(key) ? root.get(key).getAsFloat() : fallback;
    }

    /** {@code #AARRGGBB} or {@code #RRGGBB}; anything else falls back to opaque white. */
    private static int parseColor(String text) {
        if (text == null) {
            return 0xFFFFFFFF;
        }
        String hex = text.trim();
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        try {
            long value = Long.parseLong(hex, 16);
            return hex.length() <= 6 ? (int) (0xFF000000L | value) : (int) value;
        } catch (NumberFormatException e) {
            return 0xFFFFFFFF;
        }
    }

}
