package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;
import dev.skypocket.util.ColorUtil;

/** Appearance and editor placement shared by all slayer radar markers. */
public final class SlayerRadarConfig implements ConfigSection {

    /** Keep the radar centred on screen, ignoring the stored top-left position. */
    public boolean autoCenter = true;

    /** Boss radar HUD stored position and scale (position is the square bounding box's top-left). */
    public int x = 10;
    public int y = 10;
    public float scale = 1.0f;

    /** Radius of the invisible circular track, in HUD local units. */
    public double radius = 160.0;
    public double arcWidth = 2.0;
    public double triangleGap = 5.0;
    public double triangleSize = 10.0;
    public double headGap = 8.0;
    public int headSize = 16;

    /** Distance stops in blocks: green <= near, yellow at mid, red >= far. */
    public double nearDistance = 2.0;
    public double midDistance = 4.0;
    public double farDistance = 8.0;

    /** ARGB colours for the near (<=2 blocks), mid (4 blocks), and far (>=8 blocks) stops. */
    public int nearColor = 0xFF4ADE80;
    public int midColor = 0xFFFFD23F;
    public int farColor = 0xFFFF5A5F;

    @Override
    public void sanitize() {
        x = ColorUtil.clamp(x, -100000, 100000);
        y = ColorUtil.clamp(y, -100000, 100000);
        scale = ColorUtil.clamp(scale, 0.25f, 6.0f);
        radius = ColorUtil.clamp(radius, 16.0, 200.0);
        arcWidth = ColorUtil.clamp(arcWidth, 1.0, 12.0);
        triangleGap = ColorUtil.clamp(triangleGap, 0.0, 40.0);
        triangleSize = ColorUtil.clamp(triangleSize, 4.0, 48.0);
        headGap = ColorUtil.clamp(headGap, 0.0, 40.0);
        headSize = ColorUtil.clamp(headSize, 4, 64);
        nearDistance = ColorUtil.clamp(nearDistance, 0.5, 256.0);
        midDistance = ColorUtil.clamp(midDistance,
                nearDistance + 0.5, 512.0);
        farDistance = ColorUtil.clamp(farDistance,
                midDistance + 0.5, 1024.0);
    }
}
