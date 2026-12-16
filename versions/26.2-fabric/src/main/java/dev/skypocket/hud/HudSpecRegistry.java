package dev.skypocket.hud;

import dev.skypocket.SkyPocketLog;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The {@link HudSpec} of every element that has migrated onto one, keyed by editor target name.
 *
 * <p>This exists so that the two halves of a migrated element's metadata - the editor's table and
 * {@link HudPositionSync}'s position mapping - read the same declaration. Without it the fallback
 * position was written down twice and only the sync copy was ever read, so a new element could look
 * completely correct and still lose its position the first time a player resized the window.
 *
 * <h2>Why a registry rather than a lookup through {@code feature}</h2>
 *
 * <p>{@code hud} must not depend on {@code feature} (see the layering note in {@link HudSpec}). The
 * direction is inverted instead: {@code ModuleAdapter} pushes each feature's spec in at registration
 * time, and this side never asks who registered it.
 *
 * <h2>Registration order matters, and is now guaranteed</h2>
 *
 * <p>{@code HudPositionSync.sync} runs from the per-frame HUD path, which starts long before the
 * player can open the Click GUI. Features therefore register during client init rather than lazily
 * on first panel construction - otherwise a session would run its first resize with an empty
 * registry, which is precisely the case the sync exists to handle.
 */
public final class HudSpecRegistry {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("hudSpec");

    /** Insertion-ordered; nothing depends on the order, but it keeps logs stable. */
    private static final Map<String, HudSpec> BY_TARGET = new LinkedHashMap<>();

    private HudSpecRegistry() {
    }

    /**
     * Attaches a spec to its target name.
     *
     * <p>A duplicate is a programming error: two features claiming one HUD target would mean one of
     * them silently loses its position mapping, which is invisible until a resize. Fail at startup.
     */
    public static void register(String targetName, HudSpec spec) {
        if (targetName == null || targetName.isEmpty() || spec == null) {
            LOGGER.error("refusing to register an incomplete HudSpec: target={}, spec={}",
                    targetName, spec);
            throw new IllegalArgumentException("incomplete HudSpec: target=" + targetName);
        }
        HudSpec previous = BY_TARGET.putIfAbsent(targetName, spec);
        if (previous != null) {
            LOGGER.error("duplicate HUD target '{}' (already registered by {})",
                    targetName, previous.getClass().getName());
            throw new IllegalArgumentException("duplicate HUD target: " + targetName);
        }
    }

    /** Every registered spec, in registration order. */
    public static List<HudSpec> all() {
        return List.copyOf(BY_TARGET.values());
    }

    /** The spec attached to this target name, or {@code null} when it has not migrated. */
    public static HudSpec byTarget(String targetName) {
        return targetName == null ? null : BY_TARGET.get(targetName);
    }

    /** How many targets have migrated. */
    public static int count() {
        return BY_TARGET.size();
    }
}
