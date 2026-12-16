package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;


import dev.skypocket.util.ColorUtil;
import dev.skypocket.config.HotspotOverlayStyle;

/**
 * Persisted state for the <code>fishing_hotspot_overlay</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class FishingHotspotOverlayConfig implements ConfigSection {
    public int hotspotColorDoubleHook = 1179997695;
    public int hotspotColorFishingSpeed = 1180041215;
    public int hotspotColorSeaCreature = 1174448810;
    public int hotspotColorTreasure = 1191152640;
    public int hotspotColorTrophy = 1191160320;
    public int hotspotOverlayColor = 1006689535;
    public boolean hotspotOverlayEnabled = false;
    public float hotspotOverlayHeight = 1.0f;
    public float hotspotOverlayLineWidth = 2.0f;
    public float hotspotOverlayRange = 64.0f;
    public String hotspotOverlayStyle = "cylinder";
    /**

     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        hotspotOverlayStyle = HotspotOverlayStyle.byId(hotspotOverlayStyle).id();

        hotspotOverlayHeight = ColorUtil.clamp(hotspotOverlayHeight, 0.25f, 256f);

        hotspotOverlayLineWidth = ColorUtil.clamp(hotspotOverlayLineWidth, 0.5f, 4f);

        hotspotOverlayRange = ColorUtil.clamp(hotspotOverlayRange, 8f, 256f);
    }
}
