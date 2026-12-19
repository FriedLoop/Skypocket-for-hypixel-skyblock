package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Sven countdown line, which carries optional state segments in front of the clock.
 *
 * <h2>The shapes below are captured, not invented</h2>
 *
 * <p>Every format here was logged from a live Sven fight. The server rewrites the whole line each tick
 * and any combination of segments can appear, so all of them are optional and none can be assumed:
 *
 * <pre>
 * 03:46
 * \uE02F2 03:46
 * Vulnerable (5s) 03:46
 * Vulnerable (5s) Protected (80%) 03:46
 * Vulnerable (5s) Protected (80%) \uE02F2 03:46
 * </pre>
 */
class SlayerClockLineTest {
    @Test
    void infernoClockIncludesAttunementOrImmunity() {
        for (String mode : new String[]{"ASHEN", "AURIC", "SPIRIT", "CRYSTAL"}) {
            assertEquals(259f, SlayerNametagTracker.parseCountdown(mode + " ♨8 04:19"), mode);
            assertEquals(mode + " ♨8", SlayerNametagTracker.parseClockLine(mode + " ♨8 04:19").shield().label());
        }
        assertEquals(251f, SlayerNametagTracker.parseCountdown("IMMUNE 04:11"));
        assertEquals("IMMUNE", SlayerNametagTracker.parseClockLine("IMMUNE 04:11").shield().label());
        for (String other : new String[]{"Danger!", "SPIRIT 04:11", "ASHEN ♨8", "unrelated 04:11"}) {
            assertFalse(SlayerNametagTracker.parseClockLine(other).present(), other);
        }
    }

    @Test
    void infernoSplitLabelsAreRecognizedForRedraw() {
        for (String name : new String[]{"ⓆⓊⒶⓏⒾⒾ", "ⓉⓎⓅⒽⓄⒺⓊⓈ"}) {
            assertEquals(name, SlayerBossTracker.nameOf("[Lv99] " + name + " 5M/5M❤"));
        }
    }


    // Written as plain code points on purpose. Java expands unicode escapes before it parses the
    // source, so an escape written inside a character literal is replaced by the raw character first
    // and the literal no longer reads as one character.
    /**
     * The phase marker. The logged text read {@code \uE02F1}, {@code \uE02F2}, {@code \uE02F5} - one
     * private-use glyph followed by a plain digit, not three glyphs. The digit is part of the marker's
     * meaning and is kept as text; only the glyph itself is matched.
     */
    private static final char GLYPH = 0xE02F;

    // ---- Bare clock, used by every boss except Sven ----

    @Test
    void aBareClockIsStillParsed() {
        SlayerNametagTracker.ClockLine line = SlayerNametagTracker.parseClockLine("03:46");
        assertTrue(line.present());
        assertEquals(226f, line.seconds());
        assertTrue(Float.isNaN(line.vulnerable()), "no vulnerability segment");
        assertTrue(Float.isNaN(line.protectedPct()), "no protection segment");
        assertEquals(0, line.glyph(), "no phase glyph");
    }

    // ---- Each segment on its own ----

    @Test
    void theVulnerabilitySegmentIsRead() {
        SlayerNametagTracker.ClockLine line =
                SlayerNametagTracker.parseClockLine("Vulnerable (5s) 03:51");
        assertEquals(231f, line.seconds());
        assertEquals(5f, line.vulnerable());
        assertTrue(Float.isNaN(line.protectedPct()));
    }

    @Test
    void theProtectionSegmentIsRead() {
        SlayerNametagTracker.ClockLine line = SlayerNametagTracker.parseClockLine(
                "Vulnerable (5s) Protected (80%) 03:46");
        assertEquals(226f, line.seconds());
        assertEquals(5f, line.vulnerable());
        assertEquals(80f, line.protectedPct());
    }

    /** The glyph changes as the fight progresses; named literals would break on the next phase. */
    @Test
    void thePhaseMarkerIsAcceptedWhateverDigitFollowsIt() {
        for (String marker : new String[] {GLYPH + "1", GLYPH + "2", GLYPH + "5"}) {
            SlayerNametagTracker.ClockLine line =
                    SlayerNametagTracker.parseClockLine(marker + " 03:42");
            assertTrue(line.present(), "marker " + marker);
            assertEquals(222f, line.seconds());
            assertEquals(GLYPH, line.glyph(), "the glyph code point is what gets reported");
        }
    }

    @Test
    void allThreeSegmentsTogetherAreRead() {
        SlayerNametagTracker.ClockLine line = SlayerNametagTracker.parseClockLine(
                "Vulnerable (5s) Protected (80%) " + GLYPH + "2 03:46");
        assertEquals(226f, line.seconds());
        assertEquals(5f, line.vulnerable());
        assertEquals(80f, line.protectedPct());
        assertEquals(GLYPH, line.glyph());
    }

    // ---- Decimal values ----

    /** The parentheses carry numbers whose precision can vary; truncating them would lose the value. */
    @Test
    void decimalSegmentValuesAreKept() {
        SlayerNametagTracker.ClockLine line = SlayerNametagTracker.parseClockLine(
                "Vulnerable (4.5s) Protected (62.5%) 01:23");
        assertEquals(4.5f, line.vulnerable());
        assertEquals(62.5f, line.protectedPct());
        assertEquals(83f, line.seconds());
    }

    // ---- Rejection ----

    @Test
    void aLineWithoutAClockIsNotACountdown() {
        assertFalse(SlayerNametagTracker.parseClockLine("Vulnerable (5s)").present());
        assertFalse(SlayerNametagTracker.parseClockLine("Voidgloom Seraph IV").present());
        assertFalse(SlayerNametagTracker.parseClockLine("").present());
        assertFalse(SlayerNametagTracker.parseClockLine(null).present());
    }

    /** The clock is anchored to the end, so a time inside a segment cannot be mistaken for it. */
    @Test
    void aClockFollowedByMoreTextIsNotTheCountdown() {
        assertFalse(SlayerNametagTracker.parseClockLine("03:46 Vulnerable (5s)").present());
    }

    /** The simple accessor still works for callers that only need the clock. */
    @Test
    void theSecondsAccessorAgreesWithTheFullParse() {
        assertEquals(226f, SlayerNametagTracker.parseCountdown(
                "Vulnerable (5s) Protected (80%) " + GLYPH + "5 03:46"));
        assertTrue(Float.isNaN(SlayerNametagTracker.parseCountdown("Voidgloom Seraph IV")));
    }
}
