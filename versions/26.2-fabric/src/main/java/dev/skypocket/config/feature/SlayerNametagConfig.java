package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;


/**
 * Persisted state for the <code>slayer_nametag</code> feature.
 *
 * <p>There is no line-spacing setting on purpose. The gap between lines is derived from the text scale,
 * so resizing the card keeps it readable instead of letting the lines drift apart or overlap. A
 * separate spacing knob only produces combinations that look broken.
 */
public final class SlayerNametagConfig implements ConfigSection {

    /** Master switch. */
    public boolean slayerNametagEnabled = false;

    /**
     * Whether a boss that belongs to someone else is redrawn too.
     *
     * <p>On by default. The alternative is to redraw only the local player's boss, which requires
     * reading the owner out of the {@code "<name>'s SLAYER BOSS"} line; that line is not always present
     * when the boss first appears, so a strict owner check is what made the reference implementation
     * skip its own boss.
     */
    public boolean slayerNametagOthersEnabled = true;

    /** Whether the vanilla floating text is suppressed. */
    public boolean slayerNametagHideOriginal = true;

    /** Show the boss's current health, read from the entity rather than parsed out of the text. */
    public boolean slayerNametagShowHealth = true;

    /** Show the shield hit counter while it is up (voidgloom only). */
    public boolean slayerNametagShowHits = true;

    /** Show the boss's own countdown. */
    public boolean slayerNametagShowTimer = true;

    /** Whether to keep drawing the kill time for a moment after the boss dies. */
    public boolean slayerNametagShowKillTime = true;

    /** Text scale multiplier. */
    public float slayerNametagScale = 1.0f;

    /** Colours per line, ARGB. Flat rather than styled: each line is a single run. */
    public int slayerNametagNameColor = -43691;
    public int slayerNametagHealthColor = -43691;
    public int slayerNametagHitsColor = -11141121;
    public int slayerNametagTimerColor = -11141121;
    public int slayerNametagVulnerableColor = -43691;
    public int slayerNametagProtectedColor = -11184641;
    public int slayerNametagPhaseColor = -171;

    public void sanitize() {
        slayerNametagScale = Math.max(0.25f, Math.min(4.0f, slayerNametagScale));
    }
}
