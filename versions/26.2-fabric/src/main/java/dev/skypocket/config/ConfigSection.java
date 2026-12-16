package dev.skypocket.config;

/**
 * A nested configuration block that clamps and repairs its own fields after the file is loaded.
 *
 * <p>{@link ModConfig#sanitize()} discovers every field of this type reflectively, so a newly
 * added block is picked up without editing a hand-maintained call list.
 */
public interface ConfigSection {
    void sanitize();
}
