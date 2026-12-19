package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuaziiLaserTest {
    @Test void capturedEndpointGeometryRequiresOneVerticalColumn() {
        assertTrue(QuaziiLaser.nearBase(9.39, -.02));
        assertTrue(QuaziiLaser.nearBase(9.48, -.25));
        assertFalse(QuaziiLaser.nearBase(7, 0));
        assertFalse(QuaziiLaser.nearBase(9.5, 2));
        double[] y = {76, 76.59375, 77.1875, 77.78125, 78.375, 79};
        for (int i = 0; i < y.length; i++) assertTrue(QuaziiLaser.aligned(i, 0, y[i] - y[0], 0));
        assertFalse(QuaziiLaser.aligned(1, 1, .6, 0));
        assertFalse(QuaziiLaser.aligned(3, 0, 3, 0));
    }

    @Test void oneHundredMillisecondsLeadsSixDegreesAcrossWrap() {
        var rotation = new QuaziiLaser.Rotation();
        for (int i = 0; i <= 12; i++) {
            double angle = VoidgloomLaserPredictor.normalizeAngle(Math.toRadians(166 + i * 3));
            double result = rotation.advance(angle, 1 + i * 50_000_000L, 100);
            if (i >= 3) assertEquals(6, Math.toDegrees(VoidgloomLaserPredictor.angularDelta(angle, result)), 1e-6);
        }
        rotation.clear();
        assertTrue(Double.isNaN(rotation.advance(0, 900_000_000L, 100)));
    }

    @Test void recordedClockwiseMotionLocksButStallsAndMissingPingDoNotDraw() {
        var rotation = new QuaziiLaser.Rotation();
        double[] trace = {90.553,90.553,90.553,90.553,93.112,95.559,97.95,101.516,104.706,107.905,111.081,114.371};
        double angle = 0;
        long time = 1;
        for (double degrees : trace) {
            angle = Math.toRadians(degrees);
            rotation.advance(angle, time += 50_000_000L, -1);
        }
        assertTrue(Double.isNaN(rotation.advance(angle, time += 50_000_000L, -1)));
        assertTrue(rotation.advance(angle, time += 50_000_000L, 150) > angle);
        rotation.advance(angle, time += 50_000_000L, 150);
        assertTrue(Double.isNaN(rotation.advance(angle, time += 50_000_000L, 150)));
        for (int i = 0; i < 8; i++) {
            assertTrue(Double.isNaN(rotation.advance(angle -= .05, time += 50_000_000L, 100)));
        }
    }
}
