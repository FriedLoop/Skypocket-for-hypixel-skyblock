package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

/**
 * Persisted state for the {@code hide_grass} feature.
 *
 * <p>{@link #enabled} is the master switch (the module card's toggle). The four category flags are
 * per-plant opt-ins shown in the settings page; each is independent, so hiding ferns does not
 * require hiding grass.
 *
 * <h2>Why these four groups</h2>
 *
 * <p>They follow what a player actually distinguishes in the world, not the block classes:
 *
 * <ul>
 *   <li>{@link #hideGrass} - the two ordinary grass blocks, both heights at once. They are the same
 *       plant at two sizes, and a player who wants one hidden wants both.</li>
 *   <li>{@link #hideFern} - ferns. Visually similar to grass but a distinct plant; the large fern is
 *       a two-block plant like tall grass.</li>
 *   <li>{@link #hideDryGrass} - the dry variants, both heights. {@code tall_dry_grass} is <b>one</b>
 *       block tall despite the name ({@code TallDryGrassBlock} does not extend
 *       {@code DoublePlantBlock}), so it is grouped here rather than with the real two-block plants.</li>
 *   <li>{@link #hideBushes} - bushes and dead bushes.</li>
 * </ul>
 *
 * <p>All flags default to off, so a config written by the previous build keeps its behaviour (only
 * the master switch existed then) and simply gains the new opt-ins.
 */
public final class HideGrassConfig implements ConfigSection {
    /** Hide grass. Toggled from the module card. */
    public boolean enabled = false;

    /** {@code short_grass} and {@code tall_grass}. On by default: this is what the feature is named after. */
    public boolean hideGrass = true;

    /** {@code fern} and {@code large_fern}. */
    public boolean hideFern = false;

    /** {@code short_dry_grass} and {@code tall_dry_grass}. */
    public boolean hideDryGrass = false;

    /** {@code bush} and {@code dead_bush}. */
    public boolean hideBushes = false;

    /**
     * Nothing to clamp: every field is a boolean, so there is no value that could be out of range.
     *
     * <p>Present anyway so this block follows the same shape as the others - {@code ModConfig}
     * {@code sanitize()} calls every block's method, and a block without one would be a special case
     * someone has to remember.
     */
    public void sanitize() {
    }
}
