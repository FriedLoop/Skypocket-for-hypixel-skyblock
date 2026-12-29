package dev.skypocket.hud.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LockedDragTest {
    @Test void onlyTheFirstRealMovementOfEachLockedDragRequestsAWarning() {
        var drag = new HudPositionEditorScreen.LockedDrag();
        drag.begin(100, 30);
        assertFalse(drag.shouldWarn(100.5, 30.5));
        assertTrue(drag.shouldWarn(101, 30));
        assertFalse(drag.shouldWarn(130, 55));
        assertFalse(drag.shouldWarn(90, 12));
        drag.begin(130, 55);
        assertFalse(drag.shouldWarn(130, 55));
        assertTrue(drag.shouldWarn(130, 54));
    }
}
