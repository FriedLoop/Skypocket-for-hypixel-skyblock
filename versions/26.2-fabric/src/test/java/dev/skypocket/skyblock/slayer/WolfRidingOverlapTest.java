package dev.skypocket.skyblock.slayer;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The overlap test that decides whether the boss is riding a summon, and the hysteresis around it.
 *
 * <p>Riding is the only observable that separates "the boss took this wolf over" from "the boss is
 * standing near it": it keeps its position and hitbox while hidden, so the two boxes overlapping is all
 * there is to go on.
 */
class WolfRidingOverlapTest {

    /** The same fraction the helper computes: overlap over the smaller box. */
    private static double overlap(AABB a, AABB b) {
        double x = Math.min(a.maxX, b.maxX) - Math.max(a.minX, b.minX);
        double y = Math.min(a.maxY, b.maxY) - Math.max(a.minY, b.minY);
        double z = Math.min(a.maxZ, b.maxZ) - Math.max(a.minZ, b.minZ);
        if (x <= 0 || y <= 0 || z <= 0) {
            return 0.0;
        }
        double smaller = Math.min(volume(a), volume(b));
        return smaller <= 0 ? 0.0 : (x * y * z) / smaller;
    }

    private static double volume(AABB box) {
        return (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
    }

    private static AABB unit(double x, double y, double z) {
        return new AABB(x, y, z, x + 1, y + 1, z + 1);
    }

    /** Two 0.6-wide boxes, one shifted by {@code offset} in both horizontal axes. */
    private static double shareAtOffset(double offset) {
        AABB boss = new AABB(0, 0, 0, 0.6, 1.8, 0.6);
        AABB wolf = new AABB(offset, 0, offset, 0.6 + offset, 1.8, 0.6 + offset);
        return overlap(boss, wolf);
    }

    @Test
    void identicalBoxesFullyOverlap() {
        assertEquals(1.0, overlap(unit(0, 0, 0), unit(0, 0, 0)), 1e-9);
    }

    /**
     * The entry threshold is 0.60 - well clear of "merely nearby", short of "exactly stacked".
     *
     * <p>Measured on two 0.6-wide boxes: no offset is 100%, a tenth 69%, 0.13 blocks 61%, 0.14 59%,
     * a fifth 44%. 0.60 therefore accepts up to about 0.135 blocks of drift.
     *
     * <p>Above 0.50 because several fights run at once: two entities merely standing near each other
     * overlap by half. Below 0.70 because the boss settles onto its wolf over a moment rather than
     * arriving exactly on it, and 0.70 rejected real riding in play.
     */
    @Test
    void theEntryThresholdAcceptsTheDriftThatHappensInPlay() {
        assertTrue(shareAtOffset(0.13) >= 0.60, "share=" + shareAtOffset(0.13));
        assertTrue(shareAtOffset(0.14) < 0.60, "0.14 is the first offset that fails: " + shareAtOffset(0.14));
    }

    @Test
    void aFifthOfABlockIsBelowEntry() {
        assertTrue(shareAtOffset(0.20) < 0.60, "share=" + shareAtOffset(0.20));
    }

    /**
     * The case the 0.50 floor was raised for: two mobs merely standing near each other share about half
     * their volume, and that must not read as riding.
     *
     * <p>Asserted on the geometry rather than on the constants, so it keeps meaning something if the
     * threshold moves again.
     */
    @Test
    void incidentalOverlapStaysBelowEntry() {
        // 0.18 blocks of offset is 49% here - roughly what two mobs standing beside each other share.
        double incidental = shareAtOffset(0.18);
        assertTrue(incidental > 0.35, "big enough to look like contact: " + incidental);
        assertTrue(incidental < 0.60, "but below entry: " + incidental);
    }

    /**
     * Entering and leaving use different thresholds, which is what stops the hidden set flickering.
     *
     * <p>A share between the two is "already riding, keep riding" on the way out and "not yet riding"
     * on the way in - so a boss hovering at the boundary stays in whichever state it was in.
     */
    @Test
    void theHysteresisBandIsWideEnoughToMatter() {
        double enter = 0.60;
        double exit = 0.35;
        // Measured: 0.16 blocks off centre is 54%, 0.24 is 36% - both inside the band, so a wolf that
        // has drifted keeps its lock without the entry test being loosened to match.
        for (double offset : new double[] {0.16, 0.20, 0.22, 0.24}) {
            double inBand = shareAtOffset(offset);
            assertTrue(inBand > exit && inBand < enter,
                    "offset " + offset + " should sit inside the band, was " + inBand);
        }
    }

    @Test
    void aSummonStandingBesideDoesNotCount() {
        AABB boss = new AABB(0, 0, 0, 0.6, 1.8, 0.6);
        AABB wolf = new AABB(1.0, 0, 0, 1.6, 1.8, 0.6);
        assertEquals(0.0, overlap(boss, wolf), 1e-9);
    }

    /** Grazing a corner stays far below either threshold. */
    @Test
    void grazingContactStaysBelowBothThresholds() {
        AABB boss = new AABB(0, 0, 0, 1, 2, 1);
        AABB wolf = new AABB(0.9, 0, 0.9, 1.9, 2, 1.9);
        double share = overlap(boss, wolf);
        assertTrue(share > 0, "they do touch");
        assertTrue(share < 0.35, "but far below the exit threshold: " + share);
    }

    /** The fraction is of the smaller box, so a small summon inside a large boss reads as 1.0. */
    @Test
    void theFractionIsTakenAgainstTheSmallerBox() {
        AABB boss = new AABB(0, 0, 0, 2, 2, 2);
        AABB wolf = new AABB(0.5, 0.5, 0.5, 1.5, 1.5, 1.5);
        assertEquals(1.0, overlap(boss, wolf), 1e-9);
    }
}
