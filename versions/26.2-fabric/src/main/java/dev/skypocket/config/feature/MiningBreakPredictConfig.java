package dev.skypocket.config.feature;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.ConfigSection;
import dev.skypocket.config.SoundDefaults;
import dev.skypocket.util.ColorUtil;
import java.util.HashMap;
import java.util.Map;

/**
 * Persisted state for the <code>mining_break_predict</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename.
 */
public final class MiningBreakPredictConfig implements ConfigSection {
    public String miningAlignTarget = "zero";
    public boolean miningAutoScale = true;
    public int miningBreakBiasTicks = 1;
    public boolean miningBreakDebugHud = false;
    public int miningBreakOutlineColor = -754974721;
    public boolean miningBreakOutlineEnabled = true;
    public boolean miningBreakPredictEnabled = false;
    public String miningBreakSound = SoundDefaults.BLOCK_BREAK;
    public float miningBreakSoundPitch = 1.0f;
    public float miningBreakSoundVolume = 1.0f;
    public Map<String, Double> miningCategoryScale = new HashMap<>();
    public int miningMinBreakTicks = 4;
    public boolean miningPhaseAlign = true;
    public Map<String, Integer> miningResolvedStrength = new HashMap<>();
    public String miningTickRounding = "ceil";
    /**

     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        miningBreakBiasTicks = ColorUtil.clamp(miningBreakBiasTicks, -6, 3);
        miningMinBreakTicks = ColorUtil.clamp(miningMinBreakTicks, 1, 20);
        if (miningCategoryScale == null) {
            miningCategoryScale = new HashMap<>();
        }
        for (Map.Entry<String, Double> entry : miningCategoryScale.entrySet()) {
            if (entry.getValue() == null || !Double.isFinite(entry.getValue())) {
                entry.setValue(1.0);
            } else {
                entry.setValue(Math.max(0.4, Math.min(2.5, entry.getValue())));
            }
        }
        if (miningAlignTarget == null || !(miningAlignTarget.equals("zero")
                || miningAlignTarget.equals("server") || miningAlignTarget.equals("client"))) {
            miningAlignTarget = "zero";
        }
        if (miningTickRounding == null || !(miningTickRounding.equals("ceil")
                || miningTickRounding.equals("floor") || miningTickRounding.equals("round"))) {
            miningTickRounding = "ceil";
        }
        miningBreakSoundVolume = ColorUtil.clamp(miningBreakSoundVolume, 0f, 2f);
        miningBreakSoundPitch = ColorUtil.clamp(miningBreakSoundPitch, 0.5f, 2f);
        if (!AlertSoundConfig.validSound(miningBreakSound)) {
            miningBreakSound = SoundDefaults.BLOCK_BREAK;
        }
        if (miningResolvedStrength == null) {
            miningResolvedStrength = new HashMap<>();
        }
    }
}
