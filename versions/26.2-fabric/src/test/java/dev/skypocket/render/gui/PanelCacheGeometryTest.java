package dev.skypocket.render.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PanelCacheGeometryTest {
    @Test void changingEitherAxisOrDeviceScaleInvalidatesEvenForIdenticalContent() {
        var geometry = new GuiPanelCache.Geometry();
        assertTrue(geometry.update(700, 400, 1, 1, 2));
        assertFalse(geometry.update(700, 400, 1, 1, 2));
        assertTrue(geometry.update(701, 400, 1, 1, 2));
        assertTrue(geometry.update(701, 401, 1, 1, 2));
        assertTrue(geometry.update(701, 401, 0.9999f, 1, 2));
        assertTrue(geometry.update(701, 401, 0.9999f, 0.9999f, 2));
        assertTrue(geometry.update(701, 401, 0.9999f, 0.9999f, 3));
        assertFalse(geometry.update(701, 401, 0.9999f, 0.9999f, 3));
    }
}
