package dev.skypocket.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RadarArcTest {
    @Test
    void edgesHavePartialCoverageAndArcStopsAtThirtySixDegrees() {
        assertEquals(255, RadarArc.coverage(64, 0, 64, 1));
        assertEquals(128, RadarArc.coverage(65, 0, 64, 1));
        assertEquals(128, RadarArc.coverage(63, 0, 64, 1));
        assertEquals(0, RadarArc.coverage(66, 0, 64, 1));
        assertEquals(0, RadarArc.coverage(0, 64, 64, 1));
        double angle = Math.PI / 5;
        assertEquals(128, RadarArc.coverage(64 * Math.cos(angle), 64 * Math.sin(angle), 64, 1));
    }
}
