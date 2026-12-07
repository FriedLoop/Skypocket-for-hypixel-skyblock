package dev.skypocket.skyblock;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The action-bar rewrite, exercised against the line shapes Hypixel actually sends.
 *
 * <h2>The two rules these pin down</h2>
 *
 * <p><b>Split on runs of three or more spaces.</b> Live samples separate fields with five, four
 * (before a sword ticker) or twelve (around a race timer). Two spaces are normal spacing inside a
 * field and must not split it.
 *
 * <p><b>Delete the stat core, not the whole section.</b> Hypixel attaches things to a field with only
 * two spaces, so they land in the same section: {@code "5,385/5,010❤  §64⚔"} carries the Soulflow
 * stack count, and {@code "1039❈§a |||§a§l  T3!"} carries a bow tier. Neither is replaced by this mod,
 * so neither may disappear. Matching the value and its glyph and stopping there leaves them in place
 * without having to know what they are.
 */
class ActionBarRewriteTest {

    private static final char S = '\u00A7';
    private static final String HEART = "\uE010";
    private static final String GLYPH_DEFENSE = "\uE008";
    private static final String GLYPH_MANA = "\uE003";
    private static final String GLYPH_OVERFLOW = "\uE017";
    private static final String GLYPH_VITALITY = "\uE028";
    /** Soulflow stack counter. */
    private static final String SOULFLOW = "\u1750";

    private static final String SEP = "     ";

    /** The separator rule: three or more spaces, with colour codes optional at each position. */
    private static final Pattern SEPARATOR = Pattern.compile("(?:\u00A7.)* (?:(?:\u00A7.)* ){2,}");

    /** The four stat cores, matched on colour-stripped text - value and glyph, nothing else. */
    private static final Pattern[] CORES = {
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE010"),
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE003(?: ?-?[\\d,.]+\uE017)?"),
            Pattern.compile("[\\d,.]+\uE008"),
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE028"),
    };

    /** The skill-gain line: "+<amount> <name> (<progress>)". */
    private static final Pattern SKILL_SECTION =
            Pattern.compile("\\+[\\d,.]+[kKmMbB]?\\s+[A-Za-z]+\\s*\\(.*\\)");

    /**
     * The drill-fuel readout, matched with the same pattern the tracker reads.
     *
     * <p>Copied here rather than referenced so the test keeps pinning the shape down. The magnitude
     * suffix is the part that matters: a copy that omitted it failed on the live sample
     * {@code "217,083/50k Drill Fuel"} while the tracker - which had it - parsed the same line happily,
     * so the bar was drawn and the duplicate was not removed.
     */
    private static final Pattern DRILL_FUEL = Pattern.compile(
            "(?<fuel>[0-9][0-9,.]*[kmbKMB]?)\\s*/\\s*(?<max>[0-9][0-9,.]*[kmbKMB]?)\\s+Drill(?:\\s+Fuel)?",
            Pattern.CASE_INSENSITIVE);

    // ---- Splitting ----

    @Test
    void splitsOnRunsOfAtLeastThreeSpaces() {
        assertEquals(3, split(S + "c1390/1390" + HEART + SEP + S + "a720" + GLYPH_DEFENSE + SEP
                + S + "b183/171" + GLYPH_MANA).size());
    }

    @Test
    void twoSpacesAreNotASeparator() {
        assertEquals(1, split("aa  bb").size());
        assertEquals(2, split("aa   bb").size());
    }

    @Test
    void raceTimersTwelveSpaceGapIsASeparator() {
        assertEquals(2, split(S + "d" + S + "lTHE END RACE " + S + "e00:52.370            "
                + S + "b147/147" + GLYPH_MANA).size());
    }

    // ---- The attachments that must survive ----

    /**
     * Soulflow stacks ride the health section with two spaces, not a separator. The count is a field
     * this mod does not replace, so hiding health must leave it visible.
     */
    @Test
    void soulflowStackSurvivesHealthBeingHidden() {
        String line = S + "65,385/5,010" + HEART + "  " + S + "64" + SOULFLOW + SEP
                + S + "a953" + GLYPH_DEFENSE;
        String out = rewrite(line, true, false);

        assertEquals(S + "64" + SOULFLOW, out,
                "the stack count stays and nothing else remains: [" + escape(out) + "]");
    }

    /** The same line with nothing attached loses the whole field, spacing included. */
    @Test
    void plainHealthLeavesNothingBehind() {
        String line = S + "65,385/5,010" + HEART + SEP + S + "a953" + GLYPH_DEFENSE;
        assertEquals("", rewrite(line, true, false));
    }

    /**
     * The healing wand ticker keeps the colour code that introduces the field.
     *
     * <p>It is written {@code "6,705/6,330❤+§c120▆"} - a bare {@code +} with no code of its own,
     * inheriting the {@code §6} in front of the health number. Deleting that code with the field, as
     * this did at first, left the {@code +} with nothing to inherit and it rendered white.
     */
    @Test
    void wandTickerKeepsTheColourItInherits() {
        String line = S + "66,705/6,330" + HEART + "+" + S + "c120\u2586" + SEP + S + "a1,204"
                + GLYPH_DEFENSE;
        String out = rewrite(line, true, false);

        assertEquals(S + "6+" + S + "c120\u2586", out,
                "the §6 stays for the bare '+': [" + escape(out) + "]");
    }

    /** The health number itself is still removed; only the code in front of it survives. */
    @Test
    void wandTickerDoesNotKeepTheHealthNumber() {
        String line = S + "66,705/6,330" + HEART + "+" + S + "c120\u2586";
        String out = rewrite(line, true, false);
        assertFalse(out.contains("6,330"), "the health value is gone: [" + escape(out) + "]");
    }

    /**
     * A survivor that carries its own code does not get a second one: the removed field's leading code
     * belongs to the field and goes with it.
     */
    @Test
    void survivorWithItsOwnCodeDoesNotInheritOne() {
        String line = S + "65,385/5,010" + HEART + "  " + S + "64" + SOULFLOW;
        assertEquals(S + "64" + SOULFLOW, rewrite(line, true, false),
                "no doubled §6 in front of the stack count");
    }

    /** A bow tier appended to defense is not ours either. */
    @Test
    void bowTierSurvivesDefenseBeingHidden() {
        String line = S + "a1039" + S + "a" + GLYPH_DEFENSE + S + "a |||" + S + "a" + S + "l  T3!";
        String out = rewrite(line, true, false);

        assertTrue(out.contains("T3!"), "the tier text stays: [" + escape(out) + "]");
        assertFalse(out.contains("1039"), "the defense value goes");
    }

    /**
     * The tier keeps its own colour code and the space in front of it.
     *
     * <p>Both were lost by reading the end of the defense core as "where the next character begins"
     * rather than "just past the last matched one": that swallowed the {@code §a} introducing the
     * tier, so the tier inherited defense's green, and it swallowed the space, so the tier collided
     * with whatever came before it.
     */
    @Test
    void bowTierKeepsItsColourAndLeadingSpace() {
        String line = S + "a1039" + S + "a" + GLYPH_DEFENSE + S + "a |||" + S + "a" + S + "l  T3!";
        String out = rewrite(line, true, false);

        assertEquals(S + "a |||" + S + "a" + S + "l  T3!", out,
                "tier keeps its §a and the space before it: [" + escape(out) + "]");
    }

    /**
     * A field this mod does not replace keeps normal spacing around it. Dropping the blank space on
     * both sides of every removed span is what glued the survivors together.
     */
    @Test
    void untouchedFieldKeepsItsSpacing() {
        String line = S + "7drill 100/1000" + SEP + S + "b500/500" + GLYPH_MANA;
        assertEquals(S + "7drill 100/1000", rewrite(line, true, false));
    }

    /** A region name is a section of its own and never matches a core. */
    @Test
    void regionNameSurvives() {
        String line = S + "r" + S + "65,385/5,010" + HEART + SEP + S + "7\uE067 " + S + "5Dragon's Nest"
                + SEP + S + "b998/998" + GLYPH_MANA;
        assertEquals(S + "7\uE067 " + S + "5Dragon's Nest", rewrite(line, true, false));
    }

    /** Overflow mana belongs to the mana bar, so it goes with mana rather than surviving as a stub. */
    @Test
    void overflowManaGoesWithMana() {
        String line = S + "b683/683" + GLYPH_MANA + " " + S + "3600" + GLYPH_OVERFLOW + SEP
                + S + "4120/120" + GLYPH_VITALITY;
        assertEquals("", rewrite(line, true, false));
    }

    // ---- The skill line ----

    @Test
    void skillSectionIsRecognisedByItsGainShape() {
        assertTrue(isSkill(S + "3+10.9 Combat (313,937.1/600,000)"));
        assertTrue(isSkill(S + "5+" + S + "d30 " + S + "5Runecrafting (969/1000)"));
        assertTrue(isSkill(S + "3+2 Farming (1.01%)"));
        assertTrue(isSkill(S + "5+" + S + "60 " + S + "5Runecrafting (118,084/0)"));
    }

    /** A bracket alone is not enough; the loose test deleted unrelated sections. */
    @Test
    void bracketedSectionsThatAreNotSkillGainsStay() {
        assertFalse(isSkill(S + "7Some Readout (part 2)"));
        assertFalse(isSkill(S + "610 DPS"));
    }

    @Test
    void skillLineGoesWhenTheSkillModuleIsOn() {
        String line = S + "c1390/1390" + HEART + SEP + S + "3+10.9 Combat (313,937.1/600,000)" + SEP
                + S + "b183/171" + GLYPH_MANA;
        assertEquals("", rewrite(line, true, true));
    }

    @Test
    void skillLineStaysWhenOnlyStatsAreHidden() {
        // Stats hidden, skill module off: the mana section goes, the skill line stays.
        String line = S + "3+10.9 Combat (313,937.1/600,000)" + SEP + S + "b183/171" + GLYPH_MANA;
        assertEquals(S + "3+10.9 Combat (313,937.1/600,000)", rewrite(line, true, false, false));
    }

    // ---- The drill fuel readout, replaced by its own HUD bar ----

    @Test
    void drillFuelGoesWhenItsBarIsOn() {
        // Only the fuel module is on here, so the mana section is not ours to touch.
        String line = S + "a1234/2000 Drill Fuel" + SEP + S + "b500/500" + GLYPH_MANA;
        String out = rewrite(line, false, false, true);
        assertFalse(out.contains("Drill"), "the fuel readout goes: [" + escape(out) + "]");
        assertEquals(S + "b500/500" + GLYPH_MANA, out, "the mana section stays");
    }

    @Test
    void drillFuelGoesWithEverythingElseWhenAllModulesAreOn() {
        String line = S + "a1234/2000 Drill Fuel" + SEP + S + "b500/500" + GLYPH_MANA;
        assertEquals("", rewrite(line, true, false, true));
    }

    @Test
    void drillFuelStaysWhenItsBarIsOff() {
        String line = S + "a1234/2000 Drill Fuel";
        assertEquals(line, rewrite(line, false, false, false));
    }

    /** A bare number pair is not fuel; the word has to be there. */
    @Test
    void aNumberPairWithoutTheWordIsNotFuel() {
        assertFalse(DRILL_FUEL.matcher("1234/2000").find());
        assertTrue(DRILL_FUEL.matcher("1234/2000 Drill").find());
    }

    /**
     * The regression that shipped: a magnitude suffix on either number.
     *
     * <p>{@code "217,083/50k Drill Fuel"} is the live shape. A pattern without {@code [kmbKMB]} reads
     * {@code 50} and then expects a space, finds {@code k}, and reports no match - so the tracker drew
     * its bar while the original stayed in the action bar.
     */
    @Test
    void fuelWithMagnitudeSuffixIsRecognised() {
        assertTrue(DRILL_FUEL.matcher("217,083/50k Drill Fuel").find());
        assertTrue(DRILL_FUEL.matcher("1,234/2,000 Drill Fuel").find());
        assertTrue(DRILL_FUEL.matcher("500/500 Drill").find());
        assertTrue(DRILL_FUEL.matcher("180/1.5m Drill Fuel").find(), "m suffix");
        assertTrue(DRILL_FUEL.matcher("180/1.5M Drill Fuel").find(), "case-insensitive suffix");
    }

    /** The live line, end to end: fuel is removed and the stat cores around it are not touched. */
    @Test
    void liveFuelLineIsRemovedWhole() {
        String line = S + "65,360/4,985" + HEART + SEP + S + "7217,083/50k Drill Fuel" + SEP
                + S + "a950" + GLYPH_DEFENSE;
        String out = rewrite(line, false, false, true);
        assertFalse(out.contains("Drill"), "the fuel readout goes: [" + escape(out) + "]");
        assertTrue(out.contains("950"), "the defense section is not ours here");
    }

    // ---- Helpers mirroring the implementation ----

    private static List<String> split(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = SEPARATOR.matcher(text);
        int last = 0;
        while (m.find()) {
            out.add(text.substring(last, m.start()));
            last = m.end();
        }
        out.add(text.substring(last));
        return out;
    }

    private static boolean isSkill(String section) {
        return SKILL_SECTION.matcher(stripCodes(section)).find();
    }

    private static String rewrite(String text, boolean hideStats, boolean hideSkill) {
        return rewrite(text, hideStats, hideSkill, false);
    }

    /**
     * Applies the same steps the implementation does: cut into sections, remove the cores (plus the
     * skill line and the fuel readout when those modules are on), and drop the separator in front of a
     * section that was removed in full.
     */
    private static String rewrite(String text, boolean hideStats, boolean hideSkill,
                                  boolean hideDrill) {
        List<int[]> spans = new ArrayList<>();
        List<int[]> separators = new ArrayList<>();
        Matcher m = SEPARATOR.matcher(text);
        int start = 0;
        int previousSeparator = -1;
        while (m.find()) {
            int before = spans.size();
            collect(text, start, m.start(), hideStats, hideSkill, hideDrill, spans);
            if (spans.size() > before
                    && isWhole(start, m.start(), spans.subList(before, spans.size()))) {
                if (previousSeparator >= 0) {
                    separators.add(new int[] {previousSeparator, start});
                } else {
                    separators.add(new int[] {m.start(), m.end()});
                }
            }
            previousSeparator = m.start();
            start = m.end();
        }
        int before = spans.size();
        collect(text, start, text.length(), hideStats, hideSkill, hideDrill, spans);
        if (spans.size() > before && isWhole(start, text.length(), spans.subList(before, spans.size()))
                && previousSeparator >= 0) {
            separators.add(new int[] {previousSeparator, start});
        }
        if (spans.isEmpty()) {
            return text;
        }
        List<int[]> all = new ArrayList<>(spans);
        all.addAll(separators);
        List<int[]> merged = merge(all);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            boolean drop = false;
            for (int[] span : merged) {
                if (i >= span[0] && i < span[1]) {
                    drop = true;
                    break;
                }
            }
            if (!drop) {
                out.append(text.charAt(i));
            }
        }
        return out.toString();
    }

    /**
     * Whether the spans cover the section end to end; only then may the separator beside it go.
     */
    private static boolean isWhole(int from, int to, List<int[]> spans) {
        if (spans.isEmpty()) {
            return false;
        }
        int covered = 0;
        for (int[] span : spans) {
            covered += Math.min(span[1], to) - Math.max(span[0], from);
        }
        return covered >= to - from;
    }

    private static void collect(String text, int from, int to, boolean hideStats,
                                boolean hideSkill, boolean hideDrill, List<int[]> spans) {
        if (from >= to) {
            return;
        }
        String section = text.substring(from, to);
        String stripped = stripCodes(section);
        if (hideDrill) {
            Matcher m = DRILL_FUEL.matcher(stripped);
            if (m.find() && m.start() == 0) {
                spans.add(new int[] {from, to});
                return;
            }
        }
        if (hideSkill && isSkill(section)) {
            spans.add(new int[] {from, to});
            return;
        }
        if (!hideStats) {
            return;
        }
        for (Pattern core : CORES) {
            Matcher m = core.matcher(stripped);
            if (m.find()) {
                int start = originalIndex(section, m.start());
                int end = originalEnd(section, m.end());
                boolean whole = m.start() == 0 && m.end() == stripped.length();
                if (whole) {
                    while (start >= 2 && section.charAt(start - 2) == S) {
                        start -= 2;
                    }
                    while (start > 0 && section.charAt(start - 1) == ' ') {
                        start--;
                    }
                    while (end < section.length() && section.charAt(end) == ' ') {
                        end++;
                    }
                } else if (m.start() == 0) {
                    while (end < section.length() && section.charAt(end) == ' ') {
                        end++;
                    }
                    int k = end;
                    while (k < section.length() && section.charAt(k) == ' ') {
                        k++;
                    }
                    if (k < section.length() && section.charAt(k) == S) {
                        while (start >= 2 && section.charAt(start - 2) == S) {
                            start -= 2;
                        }
                    }
                }
                spans.add(new int[] {from + start, from + end});
            }
        }
    }

    /** Where the character at a stripped offset begins in the original. */
    private static int originalIndex(String section, int strippedIndex) {
        int visible = 0;
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == S && i + 1 < section.length()) {
                i += 2;
                continue;
            }
            if (visible == strippedIndex) {
                return i;
            }
            visible++;
            i++;
        }
        return section.length();
    }

    /**
     * The index just past the last matched character.
     *
     * <p>Not the same as {@code originalIndex} at the same offset: that one answers where the next
     * character begins, and the codes between belong to whatever comes next.
     */
    private static int originalEnd(String section, int strippedEnd) {
        int visible = 0;
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == S && i + 1 < section.length()) {
                i += 2;
                continue;
            }
            visible++;
            i++;
            if (visible == strippedEnd) {
                return i;
            }
        }
        return section.length();
    }

    private static List<int[]> merge(List<int[]> ranges) {
        ranges.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> out = new ArrayList<>();
        for (int[] range : ranges) {
            if (!out.isEmpty() && range[0] <= out.get(out.size() - 1)[1]) {
                int[] last = out.get(out.size() - 1);
                last[1] = Math.max(last[1], range[1]);
            } else {
                out.add(new int[] {range[0], range[1]});
            }
        }
        return out;
    }

    private static String stripCodes(String section) {
        StringBuilder out = new StringBuilder(section.length());
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == S && i + 1 < section.length()) {
                i += 2;
            } else {
                out.append(section.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    private static String escape(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c < 0x20 || c > 0x7E) {
                b.append(String.format("\\u%04X", (int) c));
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }
}
