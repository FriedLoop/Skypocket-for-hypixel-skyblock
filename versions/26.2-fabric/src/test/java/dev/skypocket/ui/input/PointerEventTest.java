package dev.skypocket.ui.input;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kernel pointer semantics. Platform numbering is translated once by MouseButtons / InputBridge,
 * so PointerEvent's own predicates must use kernel constants and never the platform literals.
 */
class PointerEventTest {

    @Test
    void kernelButtonsMatchPointerEventPredicates() {
        assertTrue(new PointerEvent(0, 0, PointerEvent.LEFT, 0).isLeft());
        assertTrue(new PointerEvent(0, 0, PointerEvent.RIGHT, 0).isRight());
        assertTrue(new PointerEvent(0, 0, PointerEvent.MIDDLE, 0).isMiddle());
        assertFalse(new PointerEvent(0, 0, PointerEvent.RIGHT, 0).isLeft());
        assertFalse(new PointerEvent(0, 0, PointerEvent.LEFT, 0).isRight());
    }

    @Test
    void platformButtonsMapToKernelConstants() {
//#if MC>=260300
        assertEquals(PointerEvent.LEFT, MouseButtons.toKernel(1));
        assertEquals(PointerEvent.RIGHT, MouseButtons.toKernel(3));
//#else
        assertEquals(PointerEvent.LEFT, MouseButtons.toKernel(0));
        assertEquals(PointerEvent.RIGHT, MouseButtons.toKernel(1));
//#endif
        assertEquals(PointerEvent.MIDDLE, MouseButtons.toKernel(2));
    }
}
