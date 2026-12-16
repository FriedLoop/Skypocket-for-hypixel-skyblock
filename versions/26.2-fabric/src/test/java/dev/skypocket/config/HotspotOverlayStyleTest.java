package dev.skypocket.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * What a hotspot style stores, and what it shows.
 *
 * <p>The stored value used to be the label the player reads. That made the config depend on wording:
 * renaming a style invalidated every file that had it, and a file written under one language read back
 * as the fallback under another. The two are now separate, with the labels still accepted on read so
 * existing configs survive.
 */
class HotspotOverlayStyleTest {

    @Test
    void anIdResolvesToItsStyle() {
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId("cylinder"));
        assertEquals(HotspotOverlayStyle.FILLED_CIRCLE, HotspotOverlayStyle.byId("filled_circle"));
        assertEquals(HotspotOverlayStyle.HOLLOW_CIRCLE, HotspotOverlayStyle.byId("hollow_circle"));
    }

    /** Older configs hold the label, because that is what used to be written. */
    @Test
    void theOldLabelStillResolvesToItsStyle() {
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId("无底圆柱（侧面）"));
        assertEquals(HotspotOverlayStyle.FILLED_CIRCLE, HotspotOverlayStyle.byId("实心圆"));
        assertEquals(HotspotOverlayStyle.HOLLOW_CIRCLE, HotspotOverlayStyle.byId("空心圆"));
    }

    /**
     * Anything unrecognised falls back rather than throwing.
     *
     * <p>One config in the wild held a string matching no style at all - it had been hand-edited into
     * something meaningless, and the fallback is why nobody noticed: the overlay drew a cylinder
     * throughout.
     */
    @Test
    void anUnknownValueFallsBackToTheCylinder() {
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId("优的圆环（仿装）"));
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId("no_such_style"));
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId(""));
        assertEquals(HotspotOverlayStyle.CYLINDER, HotspotOverlayStyle.byId(null));
    }

    /** Every style must have both forms, and they must not collide. */
    @Test
    void idsAndLabelsAreDistinct() {
        for (HotspotOverlayStyle style : HotspotOverlayStyle.values()) {
            assertNotEquals(style.id(), style.label(), "id and label must differ: " + style.name());
            assertEquals(style, HotspotOverlayStyle.byId(style.id()));
            assertEquals(style, HotspotOverlayStyle.byId(style.label()));
        }
        assertEquals(HotspotOverlayStyle.values().length, HotspotOverlayStyle.ids().size());
        assertEquals(HotspotOverlayStyle.ids().size(), HotspotOverlayStyle.labels().size());
    }

    /** The list the settings screen offers, and the order it offers them in. */
    @Test
    void theListsPairUp() {
        var ids = HotspotOverlayStyle.ids();
        var labels = HotspotOverlayStyle.labels();
        for (int i = 0; i < ids.size(); i++) {
            assertEquals(labels.get(i), HotspotOverlayStyle.labelOf(ids.get(i)));
        }
    }

    /** What the screen shows for a stored id; an id naming nothing shows itself rather than crashing. */
    @Test
    void labelOfIsSafeForAnything() {
        assertEquals("无底圆柱（侧面）", HotspotOverlayStyle.labelOf("cylinder"));
        assertEquals("无底圆柱（侧面）", HotspotOverlayStyle.labelOf("not_a_style"));
    }
}
