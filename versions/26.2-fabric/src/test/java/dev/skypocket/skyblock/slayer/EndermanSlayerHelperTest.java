package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure recognition and proximity rules used by Enderman Slayer Helper. */
class EndermanSlayerHelperTest {

    private static boolean isVoidgloomText(String text) {
        return "Voidgloom Seraph".equals(SlayerBossTracker.nameOf(text));
    }

    @Test
    void voidgloomHealthAndHitsLinesAreRecognised() {
        assertTrue(isVoidgloomText(
                "[Lv655] Voidgloom Seraph IV 100 Hits"));
        assertTrue(isVoidgloomText(
                "[Lv655] Voidgloom Seraph IV 101.4M/210M\u2764"));
        assertTrue(isVoidgloomText(
                "Voidgloom Seraph 500\u2764 \uE01A"));
    }

    @Test
    void unrelatedBossAndMinionLinesAreIgnored() {
        assertFalse(isVoidgloomText("Voidling Radical 15M/15M\u2764"));
        assertFalse(isVoidgloomText("Voidgloom Seraph IV"));
        assertFalse(isVoidgloomText("03:59"));
        assertFalse(isVoidgloomText(null));
    }

    @Test
    void ownerLineIsParsed() {
        assertEquals("Notch", SlayerLabelBinding.ownerInLine("Notch's SLAYER BOSS"));
        assertEquals("A_B", SlayerLabelBinding.ownerInLine("A_B's SLAYER BOSS"));
        assertNull(SlayerLabelBinding.ownerInLine("Not an owner line"));
    }

    @Test
    void possessiveAfterFinalSRetainsTheWholePlayerName() {
        for (String quote : new String[]{"'", "’", "‘"}) {
            assertEquals("James", SlayerLabelBinding.ownerInLine("James" + quote + " SLAYER BOSS"));
            assertEquals("James", SlayerLabelBinding.ownerInLine("James" + quote + "s SLAYER BOSS"));
            assertEquals("BOSS", SlayerLabelBinding.ownerInLine("BOSS" + quote + " slayer boss"));
            assertEquals("Notch", SlayerLabelBinding.ownerInLine("Notch" + quote + "s SLAYER BOSS"));
        }
        assertNull(SlayerLabelBinding.ownerInLine("Notch' SLAYER BOSS"));
        assertNull(SlayerLabelBinding.ownerInLine("James SLAYER BOSS"));
    }

    @Test
    void ownerComparisonIgnoresCase() {
        assertTrue(SlayerLabelBinding.isOwnedBy("Notch", "notch"));
        assertFalse(SlayerLabelBinding.isOwnedBy("Notch", "Other"));
        assertFalse(SlayerLabelBinding.isOwnedBy(null, "Notch"));
    }

    @Test
    void guardianMatchesOnlyInsideItsBossReach() {
        assertTrue(EndermanSlayerHelper.nearBoss(0.5, 5.0, -0.5, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.51, 0.0, 0.0, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.0, 0.0, 0.51, 0.0, 0.0, 0.0));
        assertFalse(EndermanSlayerHelper.nearBoss(0.0, 5.01, 0.0, 0.0, 0.0, 0.0));
    }
}
