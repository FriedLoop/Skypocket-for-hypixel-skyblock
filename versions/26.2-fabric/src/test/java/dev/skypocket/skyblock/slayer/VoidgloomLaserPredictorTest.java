package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure rotation math used by the zero-ping laser prediction. */
class VoidgloomLaserPredictorTest {

    @Test
    void anglesWrapAcrossThePiBoundary() {
        assertEquals(0.5, VoidgloomLaserPredictor.normalizeAngle(Math.PI * 2.0 + 0.5), 1e-9);
        assertEquals(Math.PI - 0.5, VoidgloomLaserPredictor.normalizeAngle(-Math.PI - 0.5), 1e-9);
        assertEquals(2.0 * Math.PI - 6.0,
                VoidgloomLaserPredictor.angularDelta(3.0, -3.0), 1e-6);
    }

    @Test
    void rotationAdvancesByAngularVelocityTimesLatency() {
        double omega = Math.PI / 2.0;
        assertEquals(Math.PI / 2.0,
                VoidgloomLaserPredictor.predictAngle(0.0, omega, 1000.0), 1e-9);
        assertEquals(-Math.PI / 2.0,
                VoidgloomLaserPredictor.predictAngle(0.0, -omega, 1000.0), 1e-9);
    }

    @Test
    void latencyIsClampedAndNeverNegative() {
        assertEquals(1.0, VoidgloomLaserPredictor.predictAngle(1.0, 4.0, -500.0), 1e-9);
        assertEquals(VoidgloomLaserPredictor.normalizeAngle(1.0 + 4.0),
                VoidgloomLaserPredictor.predictAngle(1.0, 4.0, 5000.0), 1e-9);
    }

    @Test
    void reverseAngularSamplesAreRejectedAfterLockingClockwise() {
        assertTrue(VoidgloomLaserPredictor.isForwardStep(
                VoidgloomLaserPredictor.angularDelta(3.0, -3.0)));
        assertTrue(VoidgloomLaserPredictor.isForwardStep(0.0));
        assertFalse(VoidgloomLaserPredictor.isForwardStep(-0.01));
    }
}
