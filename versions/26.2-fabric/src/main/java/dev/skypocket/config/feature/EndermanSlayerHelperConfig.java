package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;
import dev.skypocket.util.ColorUtil;

/**
 * Persisted state for the <code>enderman_slayer_helper</code> feature.
 *
 * <p>The current implementation hides Voidgloom Seraph lasers emitted by other players' bosses.
 * The master switch keeps the whole helper off by default, like every other combat helper.
 */
public final class EndermanSlayerHelperConfig implements ConfigSection {

    /** Master switch. */
    public boolean endermanHelperEnabled = false;

    /** Hide lasers from Voidgloom bosses whose owner is not the local player. */
    public boolean endermanHelperHideOtherLasers = true;

    /** Draw latency-compensated prediction planes for Voidgloom lasers. */
    public boolean endermanHelperZeroPingLaser = false;

    /** Also predict lasers from other players' Voidgloom bosses. */
    public boolean endermanHelperZeroPingOthers = false;

    /** Hide the vanilla Guardian bubble particles for lasers that have prediction planes. */
    public boolean endermanHelperZeroPingHideParticles = false;

    /** ARGB colour of the prediction planes. */
    public int endermanHelperZeroPingColor = 0x8033CCFF;

    /** Boss radar HUD switch. */
    public boolean endermanHelperRadarEnabled = false;

    /** Keep the radar centred on screen, ignoring the stored top-left position. */
    public boolean endermanHelperRadarAutoCenter = true;

    /** Boss radar HUD stored position and scale (position is the square bounding box's top-left). */
    public int endermanHelperRadarX = 10;
    public int endermanHelperRadarY = 10;
    public float endermanHelperRadarScale = 1.0f;

    /** Radius of the invisible circular track, in HUD local units. */
    public double endermanHelperRadarRadius = 64.0;
    public double endermanHelperRadarArcWidth = 2.0;
    public double endermanHelperRadarTriangleGap = 5.0;
    public double endermanHelperRadarTriangleSize = 14.0;
    public double endermanHelperRadarHeadGap = 8.0;
    public int endermanHelperRadarHeadSize = 16;

    /** Distance stops in blocks: green <= near, yellow at mid, red >= far. */
    public double endermanHelperRadarNearDistance = 2.0;
    public double endermanHelperRadarMidDistance = 4.0;
    public double endermanHelperRadarFarDistance = 8.0;

    /** ARGB colours for the near (<=2 blocks), mid (4 blocks), and far (>=8 blocks) stops. */
    public int endermanHelperRadarNearColor = 0xFF4ADE80;
    public int endermanHelperRadarMidColor = 0xFFFFD23F;
    public int endermanHelperRadarFarColor = 0xFFFF5A5F;

    @Override
    public void sanitize() {
        endermanHelperRadarX = ColorUtil.clamp(endermanHelperRadarX, -100000, 100000);
        endermanHelperRadarY = ColorUtil.clamp(endermanHelperRadarY, -100000, 100000);
        endermanHelperRadarScale = ColorUtil.clamp(endermanHelperRadarScale, 0.25f, 6.0f);
        endermanHelperRadarRadius = ColorUtil.clamp(endermanHelperRadarRadius, 16.0, 200.0);
        endermanHelperRadarArcWidth = ColorUtil.clamp(endermanHelperRadarArcWidth, 1.0, 12.0);
        endermanHelperRadarTriangleGap = ColorUtil.clamp(endermanHelperRadarTriangleGap, 0.0, 40.0);
        endermanHelperRadarTriangleSize = ColorUtil.clamp(endermanHelperRadarTriangleSize, 4.0, 48.0);
        endermanHelperRadarHeadGap = ColorUtil.clamp(endermanHelperRadarHeadGap, 0.0, 40.0);
        endermanHelperRadarHeadSize = ColorUtil.clamp(endermanHelperRadarHeadSize, 4, 64);
        endermanHelperRadarNearDistance = ColorUtil.clamp(endermanHelperRadarNearDistance, 0.5, 256.0);
        endermanHelperRadarMidDistance = ColorUtil.clamp(endermanHelperRadarMidDistance,
                endermanHelperRadarNearDistance + 0.5, 512.0);
        endermanHelperRadarFarDistance = ColorUtil.clamp(endermanHelperRadarFarDistance,
                endermanHelperRadarMidDistance + 0.5, 1024.0);
    }
}
