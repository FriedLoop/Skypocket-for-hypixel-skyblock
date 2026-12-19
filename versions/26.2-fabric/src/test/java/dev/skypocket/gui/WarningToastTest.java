package dev.skypocket.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WarningToastTest {
    @Test void slidesForQuarterSecondsWithinThreeSecondLifetime() {
        var toast = new WarningToast();
        assertTrue(toast.begin("locked", 100));
        assertEquals(1f, toast.offset(100));
        assertEquals(.125f, toast.offset(225));
        assertEquals(0f, toast.offset(350));
        assertEquals(.5f, toast.remaining(1600));
        assertEquals(0f, toast.offset(2850));
        assertEquals(.125f, toast.offset(2975));
        assertEquals(1f, toast.offset(3100));
        assertEquals(0f, toast.remaining(3100));
    }

    @Test void duplicateRefreshesWithoutJumpOrRepeatedSound() {
        var toast = new WarningToast();
        assertTrue(toast.begin("locked", 0));
        float before = toast.offset(2900);
        assertFalse(toast.begin("locked", 2900));
        assertEquals(before, toast.offset(2900));
        assertEquals(1f, toast.remaining(2900));
        assertEquals(0f, toast.offset(3150));
        assertTrue(toast.begin("locked", 5900));
    }
}
