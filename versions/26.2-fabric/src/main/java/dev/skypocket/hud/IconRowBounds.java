package dev.skypocket.hud;

import dev.skypocket.config.ModConfig;
import dev.skypocket.render.font.HudText;

import java.util.List;

/**
 * Box measurements shared by the HUD elements that draw an item icon beside a line of text.
 *
 * <p>Three elements do it and they all put the same frame around the same two pieces: a vanilla item
 * icon at the origin, then one line of text after a gap. The editor used to spell the arithmetic out
 * once per element, which is why migrating them needed three near-identical branches. It lives here
 * instead, so an element's {@link HudSpec#bounds()} is a one-line call and a fourth icon row would
 * not copy the rounding rules.
 *
 * <p>The rounding matters and is the reason these are not simply delegated to
 * {@link HudText#width}: the live draw path places the text at {@code TEXT_GAP} in local units and
 * lets the pose apply the scale, while the box has to be in screen pixels. Rounding the gap and the
 * text separately (as the editor always has) keeps the frame on the same pixel as the drawn edge;
 * multiplying a summed width would drift by one pixel at some scales.
 */
public final class IconRowBounds {

    private IconRowBounds() {
    }

    /**
     * Measures a single icon-plus-text row.
     *
     * @param iconSize width of the icon in local GUI units, before the scale
     * @param gap      space between the icon and the text, in local GUI units
     */
    public static void measure(ModConfig cfg, int originX, int originY, List<String> lines,
                               float scale, int[] out, int iconSize, int gap) {
        String line = lines.isEmpty() ? "" : lines.get(0);
        int text = (int) Math.ceil(HudText.width(cfg, line, scale) * scale);
        out[0] = originX;
        out[1] = originY;
        out[2] = Math.round(gap * scale) + text;
        out[3] = Math.round(iconSize * scale);
    }
}
