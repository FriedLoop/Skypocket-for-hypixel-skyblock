package dev.skypocket.util;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Validation for user-supplied single-file names (theme names, crosshair presets, sound files).
 *
 * <p>These names come from text fields and hand-edited config files and are appended to a base
 * directory. Resolving {@code "../x"} or an absolute path would escape that directory, so every
 * caller goes through here rather than forming {@code base.resolve(name + suffix)} directly.
 */
public final class FileName {
    private static final Set<String> WINDOWS_RESERVED = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");

    private FileName() {
    }

    /** True when {@code name} is one safe path segment on the supported host filesystems. */
    public static boolean usable(String name) {
        if (name == null || name.isBlank() || name.length() > 240) {
            return false;
        }
        if (name.equals(".") || name.equals("..") || name.contains("..")) {
            return false;
        }
        if (name.endsWith(".") || name.endsWith(" ")) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return false;
            }
            if ("/\\:*?\"<>|".indexOf(c) >= 0) {
                return false;
            }
        }
        String base = name;
        int dot = base.indexOf('.');
        if (dot >= 0) {
            base = base.substring(0, dot);
        }
        return !WINDOWS_RESERVED.contains(base.toUpperCase(Locale.ROOT));
    }

    /**
     * Resolves {@code name + suffix} inside {@code base}, or returns {@code null} when the name is
     * invalid or the normalized result would leave the base directory.
     */
    public static Path resolve(Path base, String name, String suffix) {
        if (base == null || !usable(name) || suffix == null) {
            return null;
        }
        Path root = base.toAbsolutePath().normalize();
        Path target = root.resolve(name + suffix).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            return null;
        }
        return target;
    }
}
