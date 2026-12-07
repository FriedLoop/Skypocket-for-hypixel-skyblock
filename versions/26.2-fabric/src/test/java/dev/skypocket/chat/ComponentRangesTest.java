package dev.skypocket.chat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The rebuild step, against real {@link Component} objects.
 *
 * <p>This is the half that {@code ActionBarTextTest} cannot cover: that one proves the offsets are
 * arithmetic correct, but the offsets are applied to a component whose {@code visit} traversal may or
 * may not line up with them. Every previous attempt was verified only at the string level, which is
 * why a rebuild bug could survive a suite of passing arithmetic tests.
 *
 * <p>The action bar is built here the way the server sends it: a root component with styled siblings.
 */
class ComponentRangesTest {

    private static final char S = '\u00A7';
    private static final String HEART = "\uE010";

    /** Builds a component shaped like the real action bar: several styled runs in sequence. */
    private static Component actionBar() {
        return Component.empty()
                .append(Component.literal("5,395/5,020" + HEART)
                        .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xFFAA00))))
                .append(Component.literal("     ").withStyle(Style.EMPTY))
                .append(Component.literal("\uE067 ").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xAAAAAA))))
                .append(Component.literal("Dragon's Nest")
                        .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xAA00AA))))
                .append(Component.literal("     ").withStyle(Style.EMPTY))
                .append(Component.literal("1,003/1,003\uE003 ")
                        .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x5555FF))))
                .append(Component.literal("600\uE017").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x00AAAA))))
                .append(Component.literal("     ").withStyle(Style.EMPTY))
                .append(Component.literal("120/121\uE028")
                        .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xAA0000))));
    }

    /**
     * The premise everything else rests on: stripping the codes from the formatted form must give
     * exactly the string the component reports. If these ever diverge, every offset computed against
     * one is wrong for the other.
     */
    @Test
    void strippingTheFormattedFormEqualsGetString() {
        Component bar = actionBar();
        assertEquals(bar.getString(), strip(ChatText.formatted(bar)),
                "the two ways of obtaining the plain text must agree");
    }

    @Test
    void removingNothingReturnsTheSameInstance() {
        Component bar = actionBar();
        assertEquals(bar, ComponentRanges.withoutRanges(bar, List.of()));
    }

    /**
     * The case that matters: delete the leading health run and check that the region name comes out
     * whole and the remaining runs keep their own colours.
     */
    @Test
    void removingTheHealthPrefixKeepsTheRestIntact() {
        Component bar = actionBar();
        String plain = bar.getString();
        int end = plain.indexOf("     ") + 5;      // health run plus the separator after it

        Component out = ComponentRanges.withoutRanges(bar, List.of(new int[] {0, end}));

        assertEquals(plain.substring(end), out.getString(),
                "only the prefix may disappear");
        assertEquals(true, out.getString().contains("Dragon's Nest"),
                "the region name must survive whole, not be cut at the apostrophe");
    }

    /**
     * Deleting a middle run must not shift the runs after it: the rebuild walks the flat string, so a
     * deletion that consumed the wrong number of characters shows up here immediately.
     */
    @Test
    void removingAMiddleRunOnlyRemovesThatRun() {
        Component bar = actionBar();
        String plain = bar.getString();
        int from = plain.indexOf("1,003/1,003");
        int to = from + "1,003/1,003\uE003 600\uE017".length();

        Component out = ComponentRanges.withoutRanges(bar, List.of(new int[] {from, to}));
        String expected = plain.substring(0, from) + plain.substring(to);

        assertEquals(expected, out.getString());
    }

    /** A range spanning two neighbouring runs must delete across the boundary consistently. */
    @Test
    void rangeSpanningTwoRunsIsAppliedOnce() {
        Component bar = actionBar();
        String plain = bar.getString();
        int from = plain.indexOf("     ") + 5;                 // start of the grey glyph run
        int to = plain.indexOf("1,003/1,003");                 // start of the mana run

        Component out = ComponentRanges.withoutRanges(bar, List.of(new int[] {from, to}));
        String expected = plain.substring(0, from) + plain.substring(to);
        assertEquals(expected, out.getString());
    }

    /** Colour is the data here, so a rebuild that greys everything out is a failure. */
    @Test
    void survivingRunsKeepTheirOwnColour() {
        Component bar = actionBar();
        String plain = bar.getString();
        int end = plain.indexOf("     ") + 5;

        Component out = ComponentRanges.withoutRanges(bar, List.of(new int[] {0, end}));

        // The region name was purple (§5); after the rebuild it must still be purple, not inherit a
        // neighbour's colour - which is what a stray, half-deleted code produces.
        StringBuilder colours = new StringBuilder();
        out.visit((style, text) -> {
            if (text.contains("Dragon")) {
                colours.append(style.getColor() == null ? "none" : Integer.toHexString(style.getColor().getValue()));
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        assertEquals("aa00aa", colours.toString(), "region name must stay purple");
    }

    private static String strip(String coded) {
        StringBuilder out = new StringBuilder(coded.length());
        int i = 0;
        while (i < coded.length()) {
            if (coded.charAt(i) == S && i + 1 < coded.length()) {
                i += 2;
            } else {
                out.append(coded.charAt(i));
                i++;
            }
        }
        return out.toString();
    }
}
