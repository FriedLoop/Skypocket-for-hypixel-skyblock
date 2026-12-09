package dev.skypocket.render;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Colour behaviour of a card line built from several pieces.
 *
 * <p>The status line has to show a shield counter and a health number in two different colours. That
 * is only possible if the pieces keep their own styles when joined - flattening them into one literal
 * would collapse the line to a single colour, which is exactly what this pins down.
 */
class SlayerNametagColourTest {

    /** One piece in a flat colour, the same way the renderer builds a line. */
    private static Component styled(String text, int rgb) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)));
    }

    /**
     * Walks a component and collects every styled run's colour, in order.
     *
     * <p>This is how the text is actually consumed for drawing, so it is the right level to assert at.
     */
    private static List<String> runs(Component component) {
        List<String> out = new ArrayList<>();
        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                TextColor colour = style.getColor();
                out.add((colour == null ? "none" : Integer.toHexString(colour.getValue())) + ":" + text);
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    @Test
    void joiningTwoPiecesKeepsBothColours() {
        Component line = Component.empty()
                .append(styled("100 Hits ", 0x55FFFF))
                .append(styled("101.4M\u2764", 0xFF5555));

        assertEquals(List.of("55ffff:100 Hits ", "ff5555:101.4M\u2764"), runs(line),
                "the counter stays cyan and the health stays red in the same line");
    }

    @Test
    void theTextOfAJoinedLineIsTheConcatenation() {
        Component line = Component.empty()
                .append(styled("100 Hits ", 0x55FFFF))
                .append(styled("101.4M\u2764", 0xFF5555));

        assertEquals("100 Hits 101.4M\u2764", line.getString());
    }

    /** A single piece keeps its colour without going through the wrapper. */
    @Test
    void aLoneHealthNumberKeepsItsColour() {
        assertEquals(List.of("ff5555:101.4M\u2764"), runs(styled("101.4M\u2764", 0xFF5555)));
    }
}
