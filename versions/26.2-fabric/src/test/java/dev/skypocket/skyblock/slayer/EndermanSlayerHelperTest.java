package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure recognition and proximity rules used by Enderman Slayer Helper. */
class EndermanSlayerHelperTest {

    @Test
    void voidgloomHealthAndHitsLinesAreRecognised() {
        assertTrue(EndermanSlayerHelper.isVoidgloomText(
                "[Lv655] Voidgloom Seraph IV 100 Hits"));
        assertTrue(EndermanSlayerHelper.isVoidgloomText(
                "[Lv655] Voidgloom Seraph IV 101.4M/210M\u2764"));
        assertTrue(EndermanSlayerHelper.isVoidgloomText(
                "Voidgloom Seraph 500\u2764 \uE01A"));
    }

    @Test
    void unrelatedBossAndMinionLinesAreIgnored() {
        assertFalse(EndermanSlayerHelper.isVoidgloomText("Voidling Radical 15M/15M\u2764"));
        assertFalse(EndermanSlayerHelper.isVoidgloomText("Voidgloom Seraph IV"));
        assertFalse(EndermanSlayerHelper.isVoidgloomText("03:59"));
        assertFalse(EndermanSlayerHelper.isVoidgloomText(null));
    }

    @Test
    void ownerLineIsParsed() {
        assertEquals("Notch", EndermanSlayerHelper.ownerInLine("Notch's SLAYER BOSS"));
        assertEquals("A_B", EndermanSlayerHelper.ownerInLine("A_B's SLAYER BOSS"));
        assertNull(EndermanSlayerHelper.ownerInLine("Not an owner line"));
    }

    @Test
    void ownerComparisonIgnoresCase() {
        assertTrue(EndermanSlayerHelper.isOwnedBy("Notch", "notch"));
        assertFalse(EndermanSlayerHelper.isOwnedBy("Notch", "Other"));
        assertFalse(EndermanSlayerHelper.isOwnedBy(null, "Notch"));
    }

    @Test
    void guardianMatchesOnlyInsideItsBossReach() {
        assertTrue(EndermanSlayerHelper.nearBoss(0.5, 5.0, -0.5, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.51, 0.0, 0.0, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.0, 0.0, 0.51, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.0, 5.01, 0.0, 0.0, 0.0, 0.0));
    }
}
