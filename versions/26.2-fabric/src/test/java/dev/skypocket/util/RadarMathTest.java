package dev.skypocket.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadarMathTest {

    @Test
    void bearingsAreRelativeToPlayerFacingWithForwardAtTop() {
        assertEquals(-Math.PI / 2.0, RadarMath.relativeBearing(0, 1, 0), 1e-9);
        assertEquals(0.0, RadarMath.relativeBearing(-1, 0, 0), 1e-9);
        assertEquals(Math.PI, RadarMath.relativeBearing(1, 0, 0), 1e-9);
        // Facing west (yaw 90): north is to the right, west is straight ahead.
        assertEquals(0.0, RadarMath.relativeBearing(0, -1, 90), 1e-9);
        assertEquals(-Math.PI / 2.0, RadarMath.relativeBearing(-1, 0, 90), 1e-9);
    }

    @Test
    void distanceColourInterpolatesGreenYellowRed() {
        int green = 0xFF00FF00;
        int yellow = 0xFFFFFF00;
        int red = 0xFFFF0000;
        assertEquals(green, RadarMath.distanceColor(1.0, 2, 4, 8, green, yellow, red));
        assertEquals(green, RadarMath.distanceColor(2.0, 2, 4, 8, green, yellow, red));
        assertEquals(0xFF80FF00, RadarMath.distanceColor(3.0, 2, 4, 8, green, yellow, red));
        assertEquals(yellow, RadarMath.distanceColor(4.0, 2, 4, 8, green, yellow, red));
        assertEquals(0xFFFF8000, RadarMath.distanceColor(6.0, 2, 4, 8, green, yellow, red));
        assertEquals(red, RadarMath.distanceColor(8.0, 2, 4, 8, green, yellow, red));
        assertEquals(red, RadarMath.distanceColor(20.0, 2, 4, 8, green, yellow, red));
    }

    @Test
    void trianglePolygonPointsAlongRadialDirection() {
        double[] triangle = RadarMath.trianglePolygon(10, 20, 0, 20);
        assertEquals(10 + 20 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR, triangle[0], 1e-9);
        assertEquals(20, triangle[1], 1e-9);
        assertEquals(10 - 20 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR, triangle[2], 1e-9);
        assertTrue(Math.abs(triangle[3] - 20) > 1.0);
    }

    @Test
    void triangleOverlapMeasuresActualArea() {
        double[] first = RadarMath.trianglePolygon(0, 0, 0, 20);
        assertEquals(1.0, RadarMath.triangleOverlapRatio(first, first), 1e-9);
        double[] far = RadarMath.trianglePolygon(100, 0, 0, 20);
        assertEquals(0.0, RadarMath.triangleOverlapRatio(first, far), 1e-9);
        double[] opposite = RadarMath.trianglePolygon(0, 0, Math.PI, 20);
        assertTrue(RadarMath.triangleOverlapRatio(first, opposite) < 0.5);
        double[] shifted = RadarMath.trianglePolygon(12, 0, 0, 20);
        assertFalse(RadarMath.triangleOverlapRatio(first, shifted) > 0.5);
    }
}
