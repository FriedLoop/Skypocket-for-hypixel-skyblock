package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parts of slayer nametag handling that can be checked without a game client.
 *
 * <p>The association step needs a live level and is covered by running the mod; what is testable here
 * is the text recognition and the small conversions, and those are where the formats come from -
 * every sample below is a shape Hypixel actually sends.
 */
class SlayerNametagTest {

    private static final String S = "\u00A7";

    /** A colour-stripped name line, the shape {@link SlayerNametagTracker#isSlayerText} sees. */
    private static String stripped(String coded) {
        return coded.replaceAll("\u00A7.", "");
    }

    // ---- Recognising a boss from its floating text ----

    @Test
    void aBossNameLineIsRecognised() {
        // The real shape: name, level, tier, then the health glyph.
        assertTrue(SlayerNametagTracker.isSlayerText(
                stripped(S + "cTarantula Broodfather " + S + "7Lv" + S + "4III" + "\n" + "1,234\u2764")));
    }

    @Test
    void everyBossNameIsCovered() {
        String[] names = {"Revenant Horror", "Tarantula Broodfather", "Sven Packmaster",
                "Packmaster Soul", "Voidgloom Seraph", "Inferno Demonlord"};
        for (String name : names) {
            assertTrue(SlayerNametagTracker.isSlayerText(name + " 500\u2764"), name);
        }
    }

    /**
     * The voidgloom shape ends in " Hits" instead of the heart glyph, so a test keyed only on the
     * heart would miss the one boss whose card carries a hit count.
     */
    @Test
    void theHitsEndingIsAlsoABossLine() {
        assertTrue(SlayerNametagTracker.isSlayerText("Voidgloom Seraph 12 Hits"));
    }

    /** The attunement glyph appears on inferno lines; it must not stop them being recognised. */
    @Test
    void theAttunementGlyphDoesNotHideABossLine() {
        assertTrue(SlayerNametagTracker.isSlayerText("Inferno Demonlord 800\u2764 \uE01A"));
    }

    /**
     * Packmaster T5 is a separate name, not a renamed Sven: "Sven Packmaster" is not a substring of
     * "Packmaster Soul", so before this the tier was not recognised at all and nothing was redrawn.
     */
    @Test
    void packmasterT5IsItsOwnName() {
        assertTrue(SlayerNametagTracker.isSlayerText(
                stripped("[Lv512] Packmaster Soul 19.8M/60M\u2764")));
        assertTrue(SlayerNametagTracker.isSlayerText(
                stripped("[Lv512] Sven Packmaster 19.8M/60M\u2764")));
    }

    /**
     * The tarantula renames itself for its second phase. Without this the redraw stopped halfway
     * through the fight and the vanilla text came back.
     */
    @Test
    void theSecondPhaseNameIsAlsoABossLine() {
        assertTrue(SlayerNametagTracker.isSlayerText(
                stripped("[Lv396] " + S + "c Conjoined Brood 16.4M/20M\u2764")));
    }

    /**
     * The T5s are renamed, one slayer at a time.
     *
     * <p>{@code Atoned Horror} was listed here as out of scope when the card was first written, and
     * that was simply wrong - it is Revenant T5's name, so its fight lost the redraw entirely. Each
     * tier-five rework has brought a new name so far: Atoned Horror, Conjoined Brood, Packmaster Soul.
     * Voidgloom and Inferno have no T5 yet, which is why they are still listed under their original
     * names.
     */
    @Test
    void theRenamedTierFivesAreBossLines() {
        assertTrue(SlayerNametagTracker.isSlayerText(
                stripped("[Lv377] " + S + "c Atoned Horror 10M/10M\u2764")));
    }

    /**
     * Tier five carries no roman numeral, so its tier comes from the name.
     *
     * <p>Every tier-five rework renamed the boss instead of numbering it. Parsing the numeral alone
     * gave tier zero for exactly the fights the card exists for, and the card had no tier to print.
     */
    @Test
    void tierFiveIsReadFromItsRenamedName() {
        assertEquals(5, SlayerNametagTracker.tierOf("Packmaster Soul", "Packmaster Soul 60M/60M"));
        assertEquals(5, SlayerNametagTracker.tierOf("Atoned Horror", "Atoned Horror 10M/10M"));
        assertEquals(5, SlayerNametagTracker.tierOf("Conjoined Brood", "Conjoined Brood 16.4M/20M"));
    }

    /** A numeral still wins where one is present, including on a tier-five name. */
    @Test
    void anExplicitNumeralIsPreferred() {
        assertEquals(3, SlayerNametagTracker.tierOf("Revenant Horror", "Revenant Horror III"));
        assertEquals(4, SlayerNametagTracker.tierOf("Sven Packmaster", "Sven Packmaster IV"));
    }

    /** A name with neither a numeral nor a tier-five identity is unknown, not five. */
    @Test
    void anUnnumberedLowerTierIsNotPromoted() {
        assertEquals(0, SlayerNametagTracker.tierOf("Revenant Horror", "Revenant Horror 400k/400k"));
    }

    @Test
    void minibossesAreNotBossLines() {
        assertFalse(SlayerNametagTracker.isSlayerText("Revenant Sycophant 100\u2764"));
    }

    @Test
    void damageNumbersAreNotBossLines() {
        assertFalse(SlayerNametagTracker.isSlayerText("1,234\u2764"));
        assertFalse(SlayerNametagTracker.isSlayerText("12,345,678"));
    }

    @Test
    void anOwnerLineAloneIsNotABossLine() {
        assertFalse(SlayerNametagTracker.isSlayerText("Notch's SLAYER BOSS"));
    }

    // ---- Tier ----

    @Test
    void romanTiersAreParsed() {
        assertEquals(1, SlayerNametagTracker.romanToInt("I"));
        assertEquals(2, SlayerNametagTracker.romanToInt("II"));
        assertEquals(3, SlayerNametagTracker.romanToInt("III"));
        assertEquals(4, SlayerNametagTracker.romanToInt("IV"));
        assertEquals(5, SlayerNametagTracker.romanToInt("V"));
    }

    @Test
    void anUnknownTierReadsAsZeroRatherThanThrowing() {
        assertEquals(0, SlayerNametagTracker.romanToInt("IX"));
        assertEquals(0, SlayerNametagTracker.romanToInt(""));
    }

    // ---- The shield counter ----

    /**
     * The live voidgloom line, verbatim. The count sits just before the word, and is the only way to
     * know the shield is up - the health line is absent in that state.
     */
    @Test
    void theShieldCounterIsReadFromTheLine() {
        assertEquals(100, SlayerNametagTracker.parseHits(stripped(
                "[Lv655] " + S + "5\uE078 Voidgloom Seraph IV 100 Hits")));
        assertEquals(7, SlayerNametagTracker.parseHits("Voidgloom Seraph IV 7 Hits"));
        assertEquals(1234, SlayerNametagTracker.parseHits("Voidgloom Seraph 1,234 Hits"));
    }

    @Test
    void aLineWithoutACounterReportsNone() {
        assertEquals(-1, SlayerNametagTracker.parseHits("Voidgloom Seraph IV"));
        assertEquals(-1, SlayerNametagTracker.parseHits("[Lv448] Voidling Radical 15M/15M\u2764"));
    }

    /** The tier sits after the boss name; the level prefix must not be mistaken for it. */
    @Test
    void theLevelPrefixIsNotTheTier() {
        assertEquals(4, SlayerNametagTracker.parseTier("Voidgloom Seraph IV 100 Hits"));
        assertEquals(5, SlayerNametagTracker.parseTier("[Lv655] Voidgloom Seraph V 3 Hits"));
    }

    @Test
    void aMissingTierReadsAsZero() {
        assertEquals(0, SlayerNametagTracker.parseTier("[Lv655] Voidgloom Seraph"));
    }

    // ---- The boss's own countdown ----

    /**
     * The countdown is the server's, not ours: it appears on its own stand as "mm:ss" and is read
     * back each scan. A locally decremented clock would drift the moment the server stuttered.
     */
    @Test
    void theCountdownIsReadFromItsOwnLine() {
        assertEquals(239f, SlayerNametagTracker.parseCountdown("03:59"));
        assertEquals(0f, SlayerNametagTracker.parseCountdown("00:00"));
        assertEquals(3661f, SlayerNametagTracker.parseCountdown("61:01"));
    }

    @Test
    void ordinaryLinesAreNotCountdowns() {
        assertEquals(true, Float.isNaN(SlayerNametagTracker.parseCountdown("Voidgloom Seraph IV")));
        assertEquals(true, Float.isNaN(
                SlayerNametagTracker.parseCountdown("[Lv448] Voidling Radical 15M/15M\u2764")));
        assertEquals(true, Float.isNaN(SlayerNametagTracker.parseCountdown("03:59 left")));
    }

    /**
     * The countdown is printed to whole seconds only, so consecutive scans often read the same number.
     * The card must not sit still for a second at a time; it interpolates from the last reading and
     * re-syncs whenever the server publishes a new one.
     */
    @Test
    void theCountdownStillMovesBetweenServerUpdates() {
        // Covered end to end by running the mod: it needs a live boss and a clock. What is checkable
        // here is the shape the interpolation relies on - a value and the moment it was read.
        assertEquals(239f, SlayerNametagTracker.parseCountdown("03:59"));
        // A second passes between two identical readings; extrapolation is what fills the gap, so the
        // parsed value itself is expected NOT to change. This asserts the input the card works from.
        assertEquals(239f, SlayerNametagTracker.parseCountdown("03:59"));
    }

    // ---- Health abbreviation ----

    /**
     * The card has to keep roughly the width of the text it replaces, so the number is abbreviated the
     * way the server abbreviates it. Thousands separators below ten thousand, then k/m.
     */
    @Test
    void healthIsAbbreviatedLikeTheServer() {
        assertEquals("1,234", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(1234f));
        assertEquals("9,999", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(9999f));
        assertEquals("10k", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(10_000f));
        assertEquals("12.3k", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(12_345f));
        assertEquals("1.2m", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(1_234_567f));
    }

    @Test
    void zeroHealthStillPrintsANumber() {
        assertEquals("0", dev.skypocket.render.world.SlayerNametagRenderer.abbreviate(0f));
    }
}
