package dev.skypocket.feature.config;

/**
 * Persisted state for the <code>damage_splash_compact</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class DamageSplashCompactConfig {
    /** Merges splashes into fewer numbers. A sub-option of the module below, not its switch. */
    public boolean damageSplashCompactEnabled = true;
    /** The module's own switch. Named without the block prefix - see DamageSplashFeature. */
    public boolean damageSplashEnabled = false;
    public int damageSplashFadeMs = 300;
    public int damageSplashLifetimeMs = 1500;
    public double damageSplashRadius = 1.5f;
    public double damageSplashRightOffset = 0.6f;
    public double damageSplashRowHeight = 0.3f;
    public boolean damageSplashShowCount = false;
    public boolean damageSplashUppercase = true;
    public int damageSplashWindowMs = 1000;
}
