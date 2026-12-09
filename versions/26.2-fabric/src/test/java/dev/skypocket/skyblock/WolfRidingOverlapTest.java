package dev.skypocket.skyblock;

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
     * The threshold is half, not three quarters.
     *
     * <p>Measured on two 0.6-wide boxes: no offset is 100%, a tenth of a block is 69%, a fifth is 44%.
     * The boss walks onto its wolf rather than appearing exactly on it, so a threshold that only
     * accepts a near-exact stack rejected the real thing.
     */
    @Test
    void halfAThresholdAcceptsATenthOfABlockOfDrift() {
        assertTrue(shareAtOffset(0.10) >= 0.50, "share=" + shareAtOffset(0.10));
    }

    @Test
    void aFifthOfABlockIsAlreadyTooFar() {
        assertTrue(shareAtOffset(0.20) < 0.50, "share=" + shareAtOffset(0.20));
    }

    /**
     * Entering and leaving use different thresholds, which is what stops the hidden set flickering.
     *
     * <p>A share between the two is "already riding, keep riding" on the way out and "not yet riding"
     * on the way in - so a boss hovering at the boundary stays in whichever state it was in.
     */
    @Test
    void theHysteresisBandIsWideEnoughToMatter() {
        double enter = 0.50;
        double exit = 0.35;
        // Measured: 0.18 blocks off centre is 49%, 0.24 is 36% - both inside the band, so the exit
        // threshold is reachable without the entry one being.
        for (double offset : new double[] {0.18, 0.20, 0.22, 0.24}) {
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
