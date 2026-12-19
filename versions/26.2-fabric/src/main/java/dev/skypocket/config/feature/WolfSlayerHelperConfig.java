package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;


/**
 * Persisted state for the <code>wolf_slayer_helper</code> feature.
 *
 * <p>The radar follows the local boss at every tier. Summon hiding and world markers are T5 only.
 */
public final class WolfSlayerHelperConfig implements ConfigSection {

    /** Master switch. */
    public boolean wolfHelperEnabled = false;

    /** Track only the local player's T1-T5 boss on the shared radar. */
    public boolean wolfHelperRadarEnabled = false;

    /** Hide the summons that the boss is not currently riding. */
    public boolean wolfHelperHideSummons = true;

    /** Draw a marker above the boss. */
    public boolean wolfHelperMarkerEnabled = true;

    /** Marker scale, matching the nametag's own setting. */
    public float wolfHelperMarkerScale = 1.0f;

    /** Marker height above the top of the boss's hitbox, in blocks. */
    public float wolfHelperMarkerHeightOffset = 0.25f;

    /** Marker tint. */
    public int wolfHelperMarkerColor = -1;

    /** How far the marker drifts up and down, in blocks. Zero disables the motion. */
    public float wolfHelperMarkerBob = 0.1f;

    public void sanitize() {
        wolfHelperMarkerScale = Math.max(0.25f, Math.min(4.0f, wolfHelperMarkerScale));
        wolfHelperMarkerHeightOffset = Math.max(-1.0f, Math.min(4.0f, wolfHelperMarkerHeightOffset));
        wolfHelperMarkerBob = Math.max(0.0f, Math.min(1.0f, wolfHelperMarkerBob));
    }
}
