package dev.skypocket.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

public final class ConfigManager {
    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    // Resolving the Fabric directory is an I/O concern. In-memory edits only need touch().
    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("skypocket.json");
    }

    /** Shape version this build writes. Bump it together with a new entry in {@link #MIGRATIONS}. */
    public static final int CURRENT_VERSION = 28;

    /**
     * Ordered upgrade steps: entry {@code i} turns a v{i} file into v{i+1}.
     *
     * <p>This replaces the old safety net of "if the file does not parse, use defaults": that silently
     * threw a player's settings away, and the next save wrote the defaults over the file for good. A
     * change in a field's shape now gets an explicit step here - it can read the old value and write the
     * new one, and a step that fails leaves the file at the version it was on instead of destroying it.
     */
    private static final List<Consumer<ModConfig>> MIGRATIONS = List.of(
            // v0 -> v1: the bars gained artwork authored for a 20 px height. 6 was the old default and
            // crushed the design into a dark line; a height chosen deliberately (8 or more) is left alone.
            cfg -> {
                if (cfg.statsDisplayBlock.statsBarHeight == 6) {
                    cfg.statsDisplayBlock.statsBarHeight = 20;
                }
            },
            // v1 -> v2: hudSkyPocketFont was added; the field default is off, so no conversion.
            cfg -> {
            },
            // v2 -> v3: spawn/NPC hiding and the legendary warning were added; defaults are off.
            cfg -> {
            },
            // v3 -> v4: drill fuel and thunder bottle HUD fields were added; defaults are off.
            cfg -> {
            },
            // v4 -> v5: reserved version step; no persisted field shape changed.
            cfg -> {
            },
            // v5 -> v6: hide-other-players-presents was added; default is off.
            cfg -> {
            },
            // v6 -> v7: item pickup log was added; default is off.
            cfg -> {
            },
            // v7 -> v8: dropped-item glow was restored; default is off.
            cfg -> {
            },
            // v8 -> v9: the crosshair grid grew from 15x15 to 16x16 so every integer pixel size
            // produces an even, exactly centrable square. The old array is 225 entries and would be
            // rejected by sanitize() (which resets a wrong-length grid to the default), silently
            // throwing away the player's drawn crosshair - so it is reshaped here instead.
            cfg -> {
                cfg.crosshairBlock.crosshairGrid = regridCrosshair(cfg.crosshairBlock.crosshairGrid,
                        ModConfig.LEGACY_GRID_15, ModConfig.GRID);
            },
            // v9 -> v10: the hide-grass toggle was added; its default is off, so no conversion.
            // Present only because a bump without its step is refused by migrate() above.
            cfg -> {
            },
            // v10 -> v11: hide-grass grew per-category switches (grass / fern / dry grass / bushes).
            // The grass flag defaults to on, which preserves what v10 did - a player who had the
            // master switch on keeps hiding exactly the grass they had before; the other three are
            // new opt-ins and default to off.
            cfg -> {
            },
            // v11 -> v12: stats_display lost statsHideVanillaActionBar. The action bar is now
            // rewritten field by field, so "hide all of it" is no longer a meaningful choice: the
            // setting could only express "hide the fields this module replaces too", which is now
            // automatic and strictly better. The old value is dropped with the field; nothing
            // replaces it, so there is no conversion to write.
            cfg -> {
            },
            // v12 -> v13: motion blur gained the rotation-only switch. Its default is off, which is
            // the per-pixel parallax behaviour every existing config already had, so there is no
            // conversion to write - a player who never opens the setting keeps the look they had.
            cfg -> {
            },
            // v13 -> v14: mining_ability_reminder was split into an alert part and a cooldown
            // display part, each with its own switch. Both parts used to be covered by the single
            // module switch, so both new flags stay on; the master switch keeps its old value.
            cfg -> {
                cfg.miningAbilityReminderBlock.miningAbilityAlertEnabled = true;
                cfg.miningAbilityReminderBlock.miningAbilityCooldownEnabled = true;
            },
            // v14 -> v15: enderman_slayer_helper was added; its master switch defaults to off.
            cfg -> {
            },
            // v15 -> v16: enderman_slayer_helper gained zero-ping prediction switches and colour;
            // defaults are off, so no conversion.
            cfg -> {
            },
            // v16 -> v17: zero-ping prediction gained a hide-vanilla-particles switch; default off.
            cfg -> {
            },
            // v17 -> v18: enderman_slayer_helper gained the boss radar switch and appearance settings;
            // all new fields have defaults (radar off), so no conversion.
            cfg -> {
            },
            // v18 -> v19: the boss radar gained an auto-centre switch; existing configs opt in.
            cfg -> {
                cfg.slayerRadarBlock.autoCenter = true;
            },
            // v19 -> v20: ConfigJson moves radar fields before Gson drops the old keys.
            cfg -> {
            },
            // v20 -> v21: Yang Glyph tracking and alert are both opt-in.
            cfg -> {
            },
            // v21 -> v22: Nukekubi radar tracking defaults to off.
            cfg -> {
            },
            // v22 -> v23: Wolf Slayer radar is opt-in and reuses the existing HUD layout.
            cfg -> {
            },
            // v23 -> v24: Blaze Slayer is opt-in, with the existing shared radar appearance.
            cfg -> {
            },
            // v24 -> v25: independent Quazii prediction and beam suppression, both opt-in.
            cfg -> {
            },
            // v25 -> v26: initialize interface sounds with factory defaults, ignoring stray legacy keys.
            cfg -> cfg.clickGuiSounds = new ClickGuiSoundConfig(),
            // v26 -> v27: both visual overrides require explicit opt-in.
            cfg -> {
                cfg.timeChangerBlock = new dev.skypocket.config.feature.TimeChangerConfig();
                cfg.weatherChangerBlock = new dev.skypocket.config.feature.WeatherChangerConfig();
            },
            // v27 -> v28: no origin was persisted. Match the design when the library first opens.
            cfg -> cfg.crosshairBlock.crosshairPresetKey = "legacy");

    /**
     * Re-lays an {@code oldN x oldN} crosshair bitmap into a {@code newN x newN} one.
     *
     * <p>The old grid is copied with an offset of half the size difference, so an existing drawing
     * keeps its shape and lands as close to the middle as whole cells allow. For 15 into 16 that
     * offset is 0: the old centre cell 7 cannot sit at the new geometric centre 7.5, so the result is
     * half a cell up and to the left. There is no offset that avoids it - the alternative is to drop
     * the drawing and start from the default, which is worse. The new row and column stay empty, and
     * the player can repaint if the half-cell matters.
     */
    private static boolean[] regridCrosshair(boolean[] old, int oldN, int newN) {
        boolean[] out = new boolean[newN * newN];
        if (old == null || old.length != oldN * oldN) {
            // Already the new shape, or unusable: leave it to sanitize() to substitute the default.
            return old;
        }
        int offset = (newN - oldN) / 2;
        for (int y = 0; y < oldN; y++) {
            for (int x = 0; x < oldN; x++) {
                if (!old[y * oldN + x]) {
                    continue;
                }
                int nx = x + offset;
                int ny = y + offset;
                if (nx >= 0 && nx < newN && ny >= 0 && ny < newN) {
                    out[ny * newN + nx] = true;
                }
            }
        }
        return out;
    }

    private static ModConfig config = new ModConfig();
    /** Bumped on every load/save so cached UI can tell that some setting changed. */
    private static volatile long revision;

    private ConfigManager() {
    }

    public static ModConfig get() {
        return config;
    }

    /** Monotonic counter of config writes; part of the Click GUI panel's cache key. */
    public static long revision() {
        return revision;
    }

    /**
     * Signals that a setting changed <em>without</em> a save.
     *
     * <p>Most settings are plain field writes ({@code cfg.someFlag = v}) - the module
     * definitions and the panel settings never call {@link #save()}. The Click GUI panel cache
     * keys on {@link #revision()}, so without this the cached texture stayed on screen after a
     * toggle and only refreshed when some other part of the key changed (the mouse moving, or the
     * 600-frame backstop) - "switching a module updates the button very slowly, it feels laggy".
     * {@code Setting} / {@code Module} wrap every setter they expose with this call.
     */
    public static void touch() {
        revision++;
    }

    public static void load() {
        config = load(configPath());
    }

    static ModConfig load(Path path) {
        ModConfig config = null;
        if (Files.exists(path)) {
            try (var reader = Files.newBufferedReader(path)) {
                config = ConfigJson.read(GSON, reader);
            } catch (IOException | RuntimeException e) {
                // A parse failure used to be almost invisible: defaults replaced the settings in memory,
                // and the first later save wrote them over the file - everything reset, with one WARN to
                // explain it. Keep the unreadable file and say so at ERROR level, so it can be recovered
                // and the cause (usually a field whose type changed) is visible.
                backUpUnreadable(path, e);
            }
        }
        if (config == null) {
            config = new ModConfig();
            config.configVersion = CURRENT_VERSION;
        } else {
            migrate(config, path);
        }
        config.sanitize();
        return config;
    }

    /**
     * Brings a file written by an older build up to {@link #CURRENT_VERSION}, then writes the result
     * back once so the work is not repeated on every start.
     */
    private static void migrate(ModConfig config, Path path) {
        int from = Math.max(0, config.configVersion);
        if (from > CURRENT_VERSION) {
            LOGGER.warn("config is v{} but this build only knows v{}; unknown settings will be dropped "
                    + "on the next save", from, CURRENT_VERSION);
            config.configVersion = CURRENT_VERSION;
            return;
        }
        if (from == CURRENT_VERSION) {
            return;
        }
        if (MIGRATIONS.size() < CURRENT_VERSION) {
            // The version was bumped without adding the step that goes with it. Refuse instead of
            // throwing IndexOutOfBounds in the middle of loading the config.
            LOGGER.error("config v{} has no migration step (only {} defined); leaving the file as is",
                    CURRENT_VERSION, MIGRATIONS.size());
            return;
        }
        for (int i = from; i < CURRENT_VERSION; i++) {
            try {
                MIGRATIONS.get(i).accept(config);
            } catch (RuntimeException e) {
                // Leave the file at the version it was on: a broken step must not look like a successful
                // upgrade, or the data it was meant to convert is skipped for good.
                LOGGER.warn("config migration v{} -> v{} failed; the file stays at v{}", i, i + 1, i, e);
                config.configVersion = i;
                return;
            }
        }
        config.configVersion = CURRENT_VERSION;
        save(path, config);
    }

    /**
     * Copies an unreadable config aside before defaults take over.
     *
     * <p>Without this the settings were simply lost: the defaults are in memory, and the next save
     * rewrites the file from them. The copy keeps the original text, so a broken field can be fixed by
     * hand instead of re-entering every setting.
     */
    private static void backUpUnreadable(Path path, Exception cause) {
        Path backup = path.resolveSibling(path.getFileName() + ".unreadable");
        try {
            Files.copy(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOGGER.error("could not read the config; it was copied to {} and defaults are in use",
                    backup.getFileName(), cause);
        } catch (IOException copy) {
            LOGGER.error("could not read the config, and could not back it up", copy);
        }
    }

    public static void save() {
        save(configPath(), config);
    }

    static void save(Path path, ModConfig config) {
        revision++;
        config.sanitize();
        try {
            Files.createDirectories(path.getParent());
            // Keep the last good file next to it. Saves are infrequent (a setting change, closing a
            // screen), so the copy is cheap, and it turns "my settings were wiped" into "rename .bak".
            if (Files.exists(path)) {
                Files.copy(path, path.resolveSibling(path.getFileName() + ".bak"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            // Write to a temporary file and swap it in. Writing straight into the real file means a crash
            // (or a killed game) leaves it truncated, and the next start cannot parse it - which is one
            // way every setting ends up back at its default.
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            try (var writer = Files.newBufferedWriter(temp)) {
                GSON.toJson(config, writer);
            }
            try {
                Files.move(temp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to write config", e);
        }
    }
}
