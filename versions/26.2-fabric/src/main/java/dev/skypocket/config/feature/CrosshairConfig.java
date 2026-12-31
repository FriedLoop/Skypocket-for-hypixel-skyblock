package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;
import dev.skypocket.config.ModConfig;
import dev.skypocket.util.ColorUtil;

/**
 * Persisted state for the <code>crosshair</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class CrosshairConfig implements ConfigSection {
    /** Origin only. The live grid and appearance remain independent of the saved file. */
    public String crosshairPresetKey = "";
    public int crosshairAlpha = 255;
    public int crosshairBlue = 255;
    public int crosshairContainerColor = -16711681;
    public boolean crosshairEnabled = false;
    public boolean crosshairEntityColorEnabled = false;
    public int crosshairFriendlyColor = -16711936;
    public int crosshairGreen = 255;
    public boolean[] crosshairGrid = {false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,true,true,false,false,false,false,false,false,false,false,false,false,false,false,false,false,true,true,false,false,false,false,false,false,false,false,false,false,false,false,true,true,true,true,true,true,false,false,false,false,false,false,false,false,false,false,true,true,true,true,true,true,false,false,false,false,false,false,false,false,false,false,false,false,true,true,false,false,false,false,false,false,false,false,false,false,false,false,false,false,true,true,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false};
    public int crosshairHostileColor = -65536;
    public int crosshairNeutralColor = -256;
    public float crosshairPixelSize = 1.0f;
    public int crosshairRed = 255;
    public float crosshairScale = 0.5f;
    public boolean crosshairStroke = true;
    public float crosshairStrokeWidth = 1.0f;
    /**
     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        if (crosshairPresetKey == null) crosshairPresetKey = "";
        if (crosshairGrid == null || crosshairGrid.length != ModConfig.GRID * ModConfig.GRID) {
            crosshairGrid = ModConfig.defaultCrosshair();
        }
        crosshairRed = ColorUtil.clamp(crosshairRed, 0, 255);
        crosshairGreen = ColorUtil.clamp(crosshairGreen, 0, 255);
        crosshairBlue = ColorUtil.clamp(crosshairBlue, 0, 255);
        crosshairAlpha = ColorUtil.clamp(crosshairAlpha, 0, 255);
        crosshairPixelSize = ColorUtil.clamp(crosshairPixelSize, 1f, 3f);
        crosshairScale = ColorUtil.clamp(crosshairScale, 0.25f, 4f);
        crosshairStrokeWidth = ColorUtil.clamp(crosshairStrokeWidth, 0.5f, 4f);
    }
}
