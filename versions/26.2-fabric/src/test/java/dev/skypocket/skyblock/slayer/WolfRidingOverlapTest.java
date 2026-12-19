package dev.skypocket.skyblock.slayer;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.slayer.WolfSlayerHelper.RidingDecision.*;
import static dev.skypocket.skyblock.slayer.WolfSlayerHelper.ridingDecision;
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

    private static double overlap(AABB a, AABB b) {
        return WolfSlayerHelper.overlaps(a, b);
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

    @Test
    void locksAtFortyPercent() {
        assertEquals(LOCK, ridingDecision(0, 0.40, Long.MAX_VALUE));
        assertEquals(RELEASE, ridingDecision(0, 0.399, Long.MAX_VALUE));
        assertEquals(LOCK, ridingDecision(0, shareAtOffset(0.20), Long.MAX_VALUE));
        assertEquals(RELEASE, ridingDecision(0, shareAtOffset(0.24), Long.MAX_VALUE));
    }

    @Test
    void crowdedSummonsSwitchOnlyAfterSeparationWithoutWaitingForGrace() {
        assertEquals(KEEP, ridingDecision(0.35, 1, 50));
        assertEquals(KEEP, ridingDecision(shareAtOffset(0.24), 0.90, 50));
        assertEquals(LOCK, ridingDecision(0.349, 0.40, 50));
        assertEquals(LOCK, ridingDecision(0, 0.80, 900));
    }

    @Test
    void separationWithoutReplacementStillHasFullGrace() {
        assertEquals(GRACE, ridingDecision(0.34, 0.39, 1500));
        assertEquals(RELEASE, ridingDecision(0.34, 0.39, 1501));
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
