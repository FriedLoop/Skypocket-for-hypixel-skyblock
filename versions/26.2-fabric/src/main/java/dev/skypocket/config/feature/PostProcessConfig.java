package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

import dev.skypocket.util.ColorUtil;

import java.util.List;

/**
 * Persisted state for the <code>post_process</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class PostProcessConfig implements ConfigSection {
    public static final String AA_LIGHT = "light";
    public static final String AA_STANDARD = "standard";
    public static final String AA_STRONG = "strong";
    public static final List<String> AA_PRESETS = List.of(AA_LIGHT, AA_STANDARD, AA_STRONG);

    public static final String GRADE_LIGHT = "light";
    public static final String GRADE_STANDARD = "standard";
    public static final String GRADE_CINEMATIC = "cinematic";
    public static final String GRADE_WARM = "warm";
    public static final String GRADE_CUSTOM = "custom";
    public static final List<String> GRADE_PRESETS =
            List.of(GRADE_LIGHT, GRADE_STANDARD, GRADE_CINEMATIC, GRADE_WARM, GRADE_CUSTOM);

    public boolean antialiasingEnabled = false;
    public float antialiasingSharpen = 0.0f;
    public boolean antialiasingSkipScreens = true;
    public String antialiasingStrength = AA_STANDARD;
    public boolean antialiasingWithShaders = true;
    public boolean bloomEnabled = false;
    public float bloomRadius = 28.0f;
    public float bloomStrength = 1.0f;
    public float bloomThreshold = 0.7f;
    public float colorGradeContrast = 1.12f;
    public boolean colorGradeEnabled = false;
    public float colorGradeExposure = 1.05f;
    public float colorGradeGamma = 0.98f;
    public float colorGradeLift = 0.005f;
    public String colorGradePreset = GRADE_STANDARD;
    public float colorGradeSaturation = 1.1f;
    public boolean colorGradeSkipScreens = false;
    public float colorGradeTemperature = 0.5f;
    public float colorGradeVignette = 0.3f;
    public boolean motionBlurDebug = false;
    /**
     * Rotation-only blur: the per-pixel parallax term is switched off, so every pixel of the frame
     * moves by the same screen velocity.
     *
     * <p>This is the "clean" look. Per-pixel parallax is the more accurate of the two - walking makes
     * near geometry slide further than distant geometry - but it is also what makes the blur shimmer,
     * because the velocity then depends on the depth buffer, which is noisy at the sub-pixel level. The
     * accurate look is the default; this is the opt-in for people who prefer the smear stable.
     */
    public boolean motionBlurRotationOnly = false;
    public boolean motionBlurEnabled = false;
    public float motionBlurExposureMs = 16.0f;
    public float motionBlurMaxRadius = 32.0f;
    public boolean motionBlurSkipScreens = true;
    public float motionBlurStrength = 0.65f;
    public boolean postProcessEnabled = false;
    /**

     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        if (!AA_PRESETS.contains(antialiasingStrength)) {
            antialiasingStrength = AA_STANDARD;
        }
        colorGradeExposure = ColorUtil.clamp(colorGradeExposure, 0.5f, 2f);
        colorGradeContrast = ColorUtil.clamp(colorGradeContrast, 0.5f, 2f);
        colorGradeSaturation = ColorUtil.clamp(colorGradeSaturation, 0f, 2f);
        colorGradeGamma = ColorUtil.clamp(colorGradeGamma, 0.5f, 2f);
        colorGradeLift = ColorUtil.clamp(colorGradeLift, -0.2f, 0.3f);
        colorGradeTemperature = ColorUtil.clamp(colorGradeTemperature, 0f, 1f);
        colorGradeVignette = ColorUtil.clamp(colorGradeVignette, 0f, 1f);
        antialiasingSharpen = ColorUtil.clamp(antialiasingSharpen, 0f, 1.5f);
        if (!GRADE_PRESETS.contains(colorGradePreset)) {
            colorGradePreset = GRADE_CUSTOM;
        }
        motionBlurStrength = ColorUtil.clamp(motionBlurStrength, 0f, 1f);
        motionBlurExposureMs = ColorUtil.clamp(motionBlurExposureMs, 1f, 50f);
        motionBlurMaxRadius = ColorUtil.clamp(motionBlurMaxRadius, 4f, 64f);
        bloomStrength = ColorUtil.clamp(bloomStrength, 0f, 2f);
        bloomThreshold = ColorUtil.clamp(bloomThreshold, 0f, 1f);
        bloomRadius = ColorUtil.clamp(bloomRadius, 1f, 64f);
    }
}
