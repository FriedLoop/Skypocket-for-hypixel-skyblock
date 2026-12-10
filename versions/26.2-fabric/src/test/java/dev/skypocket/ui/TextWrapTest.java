package dev.skypocket.ui;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TextWrap} is pure string arithmetic, so it is tested directly rather than through the card.
 *
 * <p>Widths are supplied by a stub measurer: every Latin character is 10 wide, every CJK character
 * 18, and a space 5. The real font differs in the numbers, not in the shape of the rules, so these
 * tests pin the rules - where a break may fall, and what happens when a word or a whole title is
 * too wide - without pinning the font.
 */
class TextWrapTest {

    /** Latin 10, CJK 18, space 5 - enough to make the arithmetic checkable by hand. */
    private static final ToIntFunction<String> WIDTH = text -> {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            w += c == ' ' ? 5 : TextWrap.isCjk(c) ? 18 : 10;
        }
        return w;
    };

    @Test
    void shortTextStaysOnOneLine() {
        assertEquals(List.of("Item Model"), TextWrap.wrap("Item Model", 200f, WIDTH));
    }

    @Test
    void latinBreaksAtSpacesNotInsideWords() {
        // "Legendary Sea Creature Warning" = 30 chars -> 300 wide; 160 fits "Legendary Sea".
        List<String> lines = TextWrap.wrap("Legendary Sea Creature Warning", 160f, WIDTH);
        assertEquals(List.of("Legendary Sea", "Creature Warning"), lines);
        for (String line : lines) {
            assertTrue(WIDTH.applyAsInt(line) <= 160, "line overflows: " + line);
        }
    }

    @Test
    void wrappedLinesNeverStartOrEndWithTheBreakSpace() {
        List<String> lines = TextWrap.wrap("Hide Other Players Presents", 170f, WIDTH);
        for (String line : lines) {
            assertEquals(line.strip(), line, "line has stray whitespace: '" + line + "'");
        }
    }

    @Test
    void chineseBreaksBetweenCharacters() {
        // No spaces anywhere: only a per-character rule can wrap this at all. At 18 per character a
        // 72-wide column holds four.
        List<String> lines = TextWrap.wrap("隐藏其他玩家礼物", 72f, WIDTH);
        assertEquals(List.of("隐藏其他", "玩家礼物"), lines);
    }

    @Test
    void mixedTextBreaksAtBothSpacesAndCharacterBoundaries() {
        List<String> lines = TextWrap.wrap("隐藏 NPC 附近玩家", 90f, WIDTH);
        assertTrue(lines.size() > 1, "mixed text should wrap");
        for (String line : lines) {
            assertTrue(WIDTH.applyAsInt(line) <= 90, "line overflows: " + line);
        }
    }

    @Test
    void aWordWiderThanTheWidthIsBrokenRatherThanOverflowing() {
        List<String> lines = TextWrap.wrap("Supercalifragilistic", 40f, WIDTH);
        assertTrue(lines.size() > 1, "an over-wide word must be split");
        for (String line : lines) {
            assertTrue(WIDTH.applyAsInt(line) <= 40, "line overflows: " + line);
        }
        assertEquals("Supercalifragilistic", String.join("", lines));
    }

    @Test
    void exceedingTheLineBudgetEllipsisesTheLastLine() {
        List<String> lines = TextWrap.wrap("Legendary Sea Creature Warning", 160f, WIDTH, 1);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).endsWith(TextWrap.ELLIPSIS), "expected an ellipsis: " + lines);
        assertTrue(WIDTH.applyAsInt(lines.get(0)) <= 160, "ellipsised line still overflows");
    }

    @Test
    void textWithinTheBudgetIsNotEllipsised() {
        List<String> lines = TextWrap.wrap("Legendary Sea Creature Warning", 160f, WIDTH, 3);
        assertEquals(List.of("Legendary Sea", "Creature Warning"), lines);
    }

    @Test
    void emptyInputProducesNoLines() {
        assertTrue(TextWrap.wrap("", 100f, WIDTH).isEmpty());
        assertTrue(TextWrap.wrap(null, 100f, WIDTH).isEmpty());
    }

    @Test
    void nonPositiveWidthProducesNoLinesRatherThanInfiniteLoop() {
        assertTrue(TextWrap.wrap("anything", 0f, WIDTH).isEmpty());
        assertTrue(TextWrap.wrap("anything", -1f, WIDTH).isEmpty());
    }

    @Test
    void joiningTheLinesWithASpaceRecoversTheTextWhenNothingWasEllipsised() {
        // The trailing space a break leaves on a line is trimmed, so the lines are joined with one.
        String text = "Hide Players Near NPCs";
        List<String> lines = TextWrap.wrap(text, 120f, WIDTH, 10);
        assertEquals(text, String.join(" ", lines));
    }

    @Test
    void cjkDetectionCoversTheRangesTheFontsUse() {
        assertTrue(TextWrap.isCjk('隐'));
        assertTrue(TextWrap.isCjk('。'), "CJK punctuation should break like CJK");
        assertTrue(!TextWrap.isCjk('A'));
        assertTrue(!TextWrap.isCjk('/'));
    }
}
