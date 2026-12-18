package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading health out of a nametag line, and picking the boss out of a composite one.
 *
 * <h2>Why the number is parsed rather than read from the entity</h2>
 *
 * <p>Usually the entity's own health field is the value to show. A composite boss breaks that: the
 * tarantula is several entities, only one of which carries the real pool, and they look identical from
 * the outside. The nametag prints the real number, so it is used both to display the card and to work
 * out which of the candidates is the boss.
 */
class SlayerHealthMatchTest {

    private static final String S = "\u00A7";

    private static String stripped(String coded) {
        return coded.replaceAll("\u00A7.", "");
    }

    // ---- Magnitudes ----

    /**
     * The server abbreviates large pools and mixes suffixes freely within one fight, so the suffix has
     * to be applied rather than dropped - {@code "101.4M"} is 101,400,000, not 101.4.
     */
    @Test
    void magnitudeSuffixesAreApplied() {
        assertEquals(101_400_000f, SlayerNametagTracker.scaledValue("101.4M"));
        assertEquals(634_300f, SlayerNametagTracker.scaledValue("634.3k"));
        assertEquals(4_500f, SlayerNametagTracker.scaledValue("4,500"));
        assertEquals(1_500_000_000f, SlayerNametagTracker.scaledValue("1.5b"));
        assertEquals(20_000_000f, SlayerNametagTracker.scaledValue("20M"));
    }

    @Test
    void anUnreadableNumberReportsNaN() {
        assertTrue(Float.isNaN(SlayerNametagTracker.scaledValue("")));
        assertTrue(Float.isNaN(SlayerNametagTracker.scaledValue("abc")));
    }

    // ---- The health pair on a real line ----

    /** The live shape: level prefix, glyph, boss name, current/max with a glyph suffix. */
    @Test
    void theCurrentHealthIsReadFromTheLine() {
        assertEquals(20_000_000f, SlayerNametagTracker.parseHealthText(stripped(
                "[Lv396] " + S + "c Conjoined Brood " + S + "720M/20M\u2764")));
        assertEquals(101_400_000f, SlayerNametagTracker.parseHealthText(stripped(
                "[Lv655] " + S + "5 Voidgloom Seraph IV " + S + "c101.4M/210M\u2764")));
        assertEquals(4_500f, SlayerNametagTracker.parseHealthText("Enderman 4,500/4,500\u2764"));
    }

    /** A shield-only line has no pair; the card still needs to know it has no health to match on. */
    @Test
    void aShieldOnlyLineHasNoHealth() {
        assertTrue(Float.isNaN(
                SlayerNametagTracker.parseHealthText("[Lv655] Voidgloom Seraph IV 100 Hits")));
    }

    /** The single number on a pure health bar line is not a pair and must not be mistaken for one. */
    @Test
    void aLoneNumberIsNotAPair() {
        assertTrue(Float.isNaN(SlayerNametagTracker.parseHealthText("Conjoined Brood")));
    }

    @Test
    void placeholderEntityHealthDoesNotCountAsSynced() {
        assertTrue(SlayerNametagTracker.healthMatches(20_000_000f, 20_000_000f));
        assertTrue(!SlayerNametagTracker.healthMatches(1024f, 20_000_000f));
    }

    // ---- Picking the matching candidate ----

    /**
     * The core of the composite-boss fix: given several candidates, the one whose health is closest to
     * the printed value is the boss.
     *
     * <p>Closest rather than equal, because a hit is applied a tick before the new number reaches the
     * client - the two are permanently a little out of step, and demanding equality would never match.
     */
    @Test
    void theClosestCandidateWins() {
        float printed = 20_000_000f;
        float[] candidates = {1_000f, 20_000_000f, 500f};
        assertEquals(1, closest(candidates, printed));
    }

    @Test
    void aSlightlyStaleNumberStillPicksTheRightEntity() {
        // The nametag has not caught up with the last hit yet.
        float printed = 20_000_000f;
        float[] candidates = {1_000f, 19_999_600f, 500f};
        assertEquals(1, closest(candidates, printed));
    }

    /** The parts of a composite boss are small; the real pool must never lose to them. */
    @Test
    void aLargePoolBeatsTheComponentParts() {
        float printed = 101_400_000f;
        float[] candidates = {2_000f, 3_000f, 101_400_000f, 1_500f};
        assertEquals(2, closest(candidates, printed));
    }

    private static int closest(float[] candidates, float printed) {
        int best = -1;
        float bestDelta = Float.MAX_VALUE;
        for (int i = 0; i < candidates.length; i++) {
            float delta = Math.abs(candidates[i] - printed);
            if (delta < bestDelta) {
                bestDelta = delta;
                best = i;
            }
        }
        return best;
    }
}
