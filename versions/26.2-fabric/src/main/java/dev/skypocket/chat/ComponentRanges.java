package dev.skypocket.chat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Optional;

/**
 * Rebuilds a {@link Component} with some character ranges removed, keeping every run's style.
 *
 * <p>The ranges are offsets into {@link Component#getString()}. The rewrite walks the component with
 * {@link Component#visit} in that same order, so a run's characters line up with their offsets in the
 * flat string. Each surviving character keeps the {@link Style} of the run it came from, which is what
 * makes the result still look right: colours here are data, and a rebuilt line that lost them would
 * render grey and stop parsing as anything next time.
 *
 * <h2>The guard that matters</h2>
 *
 * <p>{@code visit} flattens the tree in the same order as {@code getString()}, but the two can only be
 * assumed to agree in length while every node holds literal text. A {@code translatable} node resolves
 * to a string whose length is not knowable from the tree, and if one ever appeared the offsets would
 * silently point at the wrong characters - the line would be drawn missing the wrong words, which
 * looks like a parsing bug in a feature nobody touched. So the flattened length is checked first and
 * the component is returned untouched when it does not match: losing the feature on an unexpected
 * message is acceptable, corrupting the action bar is not.
 */
public final class ComponentRanges {

    private ComponentRanges() {
    }

    /**
     * @param source component to rewrite
     * @param ranges half-open {@code {start, endExclusive}} pairs in {@code source.getString()}
     *               coordinates; overlapping or out-of-order ranges are accepted
     * @return a component without those ranges, or {@code source} itself when nothing was removed or
     *         the structure cannot be mapped safely
     */
    public static Component withoutRanges(Component source, List<int[]> ranges) {
        if (source == null || ranges == null || ranges.isEmpty()) {
            return source;
        }

        String flat = source.getString();
        if (!lengthMatches(source, flat.length())) {
            return source;
        }

        MutableComponent out = Component.empty();
        int[] offset = {0};
        source.visit((style, text) -> {
            int base = offset[0];
            StringBuilder kept = new StringBuilder(text.length());
            for (int i = 0; i < text.length(); i++) {
                if (!covered(ranges, base + i)) {
                    kept.append(text.charAt(i));
                }
            }
            if (kept.length() > 0) {
                out.append(Component.literal(kept.toString()).withStyle(style));
            }
            offset[0] = base + text.length();
            return Optional.empty();
        }, Style.EMPTY);

        return out;
    }

    /** Whether the flattened field text is the same length as the string the offsets refer to. */
    private static boolean lengthMatches(Component source, int expected) {
        int[] counter = {0};
        source.visit((style, text) -> {
            counter[0] += text.length();
            return Optional.empty();
        }, Style.EMPTY);
        return counter[0] == expected;
    }

    private static boolean covered(List<int[]> ranges, int index) {
        for (int[] range : ranges) {
            if (range != null && index >= range[0] && index < range[1]) {
                return true;
            }
        }
        return false;
    }
}
