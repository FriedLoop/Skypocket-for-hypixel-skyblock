package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;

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

    @Override
    public void sanitize() {
        // Boolean switches need no range repair.
    }
}
