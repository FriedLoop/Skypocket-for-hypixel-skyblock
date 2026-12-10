package dev.skypocket.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Breaks a string into the lines it needs to fit a width.
 *
 * <p>Pure string arithmetic: the width of a run is supplied as a function, so this has no font, no
 * Minecraft state and no renderer behind it. That is what makes it testable, and the split rules are
 * exactly the part whose bugs are invisible on screen - a wrong break reads as "the label looks a
 * bit odd" rather than as a failure.
 *
 * <p>Two split rules, because the two languages fail differently:
 * <ul>
 *   <li>Chinese has no spaces, so a break may fall between any two characters. Breaking only on
 *       spaces would leave a CJK string as one unbreakable run that overflows its box.
 *   <li>Latin text breaks at spaces. Splitting mid-word is what makes wrapped text read as broken
 *       rather than as wrapped.
 * </ul>
 * A single word wider than the width is broken by character rather than allowed to overflow - no
 * break opportunity can save it, and overflowing is the worse failure.
 */
public final class TextWrap {

    /** The marker appended when the line budget is exceeded. */
    public static final String ELLIPSIS = "...";

    private TextWrap() {
    }

    /**
     * Wraps {@code text} to {@code maxWidth}, returning one entry per line in paint order.
     *
     * <p>An empty or unbreakable-to-nothing input returns an empty list; callers draw nothing rather
     * than an empty line.
     */
    public static List<String> wrap(String text, float maxWidth, ToIntFunction<String> width) {
        return wrap(text, maxWidth, width, Integer.MAX_VALUE);
    }

    /**
     * Wraps {@code text}, keeping at most {@code maxLines} lines.
     *
     * <p>When the text needs more, the last kept line is shortened and given {@link #ELLIPSIS}. That
     * is the one place a truncation is still correct: the alternative is drawing past the caller's
     * box, and no arrangement of the text can fit.
     */
    public static List<String> wrap(String text, float maxWidth, ToIntFunction<String> width,
                                    int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || maxWidth <= 0f || maxLines <= 0) {
            return lines;
        }
        if (width.applyAsInt(text) <= maxWidth) {
            lines.add(text);
            return lines;
        }

        StringBuilder line = new StringBuilder();
        for (String word : splitWords(text)) {
            if (line.isEmpty()) {
                appendBroken(lines, line, word, maxWidth, width);
                continue;
            }
            if (width.applyAsInt(line + word) <= maxWidth) {
                line.append(word);
            } else {
                lines.add(trimTrailing(line.toString()));
                line.setLength(0);
                appendBroken(lines, line, word, maxWidth, width);
            }
        }
        if (!line.isEmpty()) {
            lines.add(trimTrailing(line.toString()));
        }
        return clamp(lines, maxWidth, width, maxLines);
    }

    /** Keeps the first {@code maxLines}, ellipsising the last if anything was dropped. */
    private static List<String> clamp(List<String> lines, float maxWidth, ToIntFunction<String> width,
                                      int maxLines) {
        if (lines.size() <= maxLines) {
            return lines;
        }
        List<String> kept = new ArrayList<>(lines.subList(0, maxLines));
        String last = kept.get(maxLines - 1);
        while (!last.isEmpty() && width.applyAsInt(last + ELLIPSIS) > maxWidth) {
            last = last.substring(0, last.length() - 1);
        }
        kept.set(maxLines - 1, trimTrailing(last) + ELLIPSIS);
        return kept;
    }

    /**
     * Words to lay out, each keeping the space that followed it so joining them reproduces the input.
     *
     * <p>Every CJK character becomes its own word so it is a break opportunity; Latin runs stay
     * whole.
     */
    private static List<String> splitWords(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!current.isEmpty()) {
                    words.add(current.toString());
                    current.setLength(0);
                }
                // The space belongs to the preceding word, so a wrapped line never starts blank.
                if (!words.isEmpty()) {
                    int last = words.size() - 1;
                    words.set(last, words.get(last) + ' ');
                }
                continue;
            }
            if (isCjk(c)) {
                if (!current.isEmpty()) {
                    words.add(current.toString());
                    current.setLength(0);
                }
                words.add(String.valueOf(c));
                continue;
            }
            current.append(c);
        }
        if (!current.isEmpty()) {
            words.add(current.toString());
        }
        return words;
    }

    /**
     * Whether {@code c} may begin a new line without a space.
     *
     * <p>The ranges the bundled fonts cover: CJK unified ideographs and their extension A, plus the
     * CJK punctuation and fullwidth forms that appear in module names.
     */
    public static boolean isCjk(char c) {
        return (c >= 0x4E00 && c <= 0x9FFF)
                || (c >= 0x3400 && c <= 0x4DBF)
                || (c >= 0x3000 && c <= 0x303F)
                || (c >= 0xFF00 && c <= 0xFFEF);
    }

    /**
     * Appends {@code word} to an empty {@code line}, breaking it by character when it cannot fit.
     *
     * <p>Only ever called with an empty line, so the "does the next character still fit" test can
     * flush the line without losing a partial word.
     */
    private static void appendBroken(List<String> lines, StringBuilder line, String word,
                                     float maxWidth, ToIntFunction<String> width) {
        if (width.applyAsInt(word) <= maxWidth) {
            line.append(word);
            return;
        }
        for (int i = 0; i < word.length(); i++) {
            String next = line + String.valueOf(word.charAt(i));
            if (!line.isEmpty() && width.applyAsInt(next) > maxWidth) {
                lines.add(trimTrailing(line.toString()));
                line.setLength(0);
            }
            line.append(word.charAt(i));
        }
    }

    private static String trimTrailing(String text) {
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
