package dev.skypocket.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure math for the slayer boss radar HUD: player-relative bearings, distance colour stops and
 * triangle overlap for merging nearby markers.
 *
 * <p>All screen-space angles use the HUD's x-right/y-down axes. Screen angle 0 points right, and a
 * positive angle rotates clockwise on screen.
 */
public final class RadarMath {

    /** Half the visible Lucide triangle's height, as a fraction of its square sprite size. */
    public static final double TRIANGLE_HALF_HEIGHT_FACTOR = 0.375;
    /** Half the visible Lucide triangle's base width, as a fraction of its square sprite size. */
    public static final double TRIANGLE_HALF_BASE_FACTOR = 0.416;

    private RadarMath() {
    }

    /**
     * World-space horizontal delta -> HUD-relative angle, with the player's facing at the top.
     *
     * @param dx  target X minus player X
     * @param dz  target Z minus player Z
     * @param playerYawDegrees Minecraft yaw ({@code Entity.getYRot()})
     */
    public static double relativeBearing(double dx, double dz, float playerYawDegrees) {
        double yaw = Math.toRadians(playerYawDegrees);
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        double screenX = -dx * cos - dz * sin;
        double screenY = dx * sin - dz * cos;
        return Math.atan2(screenY, screenX);
    }

    /**
     * Interpolates near (green) -> mid (yellow) -> far (red) by distance. The near colour is used at
     * or below {@code nearDistance}, the mid colour exactly at {@code midDistance}, and the far
     * colour at or above {@code farDistance}.
     */
    public static int distanceColor(double distance, double nearDistance, double midDistance,
                                    double farDistance, int nearColor, int midColor, int farColor) {
        if (!(distance > nearDistance)) {
            return nearColor;
        }
        if (distance >= farDistance) {
            return farColor;
        }
        if (distance <= midDistance) {
            double span = midDistance - nearDistance;
            return lerpColor(nearColor, midColor,
                    span <= 0.0 ? 1.0 : (distance - nearDistance) / span);
        }
        double span = farDistance - midDistance;
        return lerpColor(midColor, farColor,
                span <= 0.0 ? 1.0 : (distance - midDistance) / span);
    }

    private static int lerpColor(int from, int to, double t) {
        double k = ColorUtil.clamp(t, 0.0, 1.0);
        int a = (int) Math.round(ColorUtil.alpha(from)
                + (ColorUtil.alpha(to) - ColorUtil.alpha(from)) * k);
        int r = (int) Math.round(ColorUtil.red(from)
                + (ColorUtil.red(to) - ColorUtil.red(from)) * k);
        int g = (int) Math.round(ColorUtil.green(from)
                + (ColorUtil.green(to) - ColorUtil.green(from)) * k);
        int b = (int) Math.round(ColorUtil.blue(from)
                + (ColorUtil.blue(to) - ColorUtil.blue(from)) * k);
        return ColorUtil.argb(a, r, g, b);
    }

    /**
     * Triangle polygon (flat x,y,x,y,x,y) centered at {@code centerX/centerY}, apex pointing along
     * {@code angle}. The outline matches the visible part of the Lucide triangle sprite.
     */
    public static double[] trianglePolygon(double centerX, double centerY, double angle, double size) {
        double dirX = Math.cos(angle);
        double dirY = Math.sin(angle);
        double perpX = -dirY;
        double perpY = dirX;
        double halfHeight = size * TRIANGLE_HALF_HEIGHT_FACTOR;
        double halfBase = size * TRIANGLE_HALF_BASE_FACTOR;
        double apexX = centerX + dirX * halfHeight;
        double apexY = centerY + dirY * halfHeight;
        double baseX = centerX - dirX * halfHeight;
        double baseY = centerY - dirY * halfHeight;
        return new double[]{
                apexX, apexY,
                baseX + perpX * halfBase, baseY + perpY * halfBase,
                baseX - perpX * halfBase, baseY - perpY * halfBase
        };
    }

    /**
     * Fraction of the smaller triangle covered by both triangles, in [0, 1]. Uses convex polygon
     * clipping so the >50% merge test in the radar HUD is a real area comparison rather than an
     * angle heuristic.
     */
    public static double triangleOverlapRatio(double[] a, double[] b) {
        double areaA = Math.abs(polygonArea(a));
        double areaB = Math.abs(polygonArea(b));
        if (areaA <= 1.0e-9 || areaB <= 1.0e-9) {
            return 0.0;
        }
        List<Point> subject = toCounterClockwise(a);
        List<Point> clip = toCounterClockwise(b);
        List<Point> output = subject;
        for (int i = 0; i < clip.size() && !output.isEmpty(); i++) {
            Point a0 = clip.get(i);
            Point a1 = clip.get((i + 1) % clip.size());
            List<Point> input = output;
            output = new ArrayList<>();
            Point previous = input.get(input.size() - 1);
            for (Point current : input) {
                boolean currentInside = inside(a0, a1, current);
                boolean previousInside = inside(a0, a1, previous);
                if (currentInside) {
                    if (!previousInside) {
                        output.add(intersection(previous, current, a0, a1));
                    }
                    output.add(current);
                } else if (previousInside) {
                    output.add(intersection(previous, current, a0, a1));
                }
                previous = current;
            }
        }
        double overlap = Math.abs(polygonArea(output));
        return ColorUtil.clamp(overlap / Math.min(areaA, areaB), 0.0, 1.0);
    }

    private static List<Point> toCounterClockwise(double[] polygon) {
        List<Point> points = new ArrayList<>(polygon.length / 2);
        for (int i = 0; i + 1 < polygon.length; i += 2) {
            points.add(new Point(polygon[i], polygon[i + 1]));
        }
        if (polygonArea(points) < 0.0) {
            java.util.Collections.reverse(points);
        }
        return points;
    }

    private static double polygonArea(double[] polygon) {
        List<Point> points = new ArrayList<>(polygon.length / 2);
        for (int i = 0; i + 1 < polygon.length; i += 2) {
            points.add(new Point(polygon[i], polygon[i + 1]));
        }
        return polygonArea(points);
    }

    private static double polygonArea(List<Point> points) {
        if (points.size() < 3) {
            return 0.0;
        }
        double sum = 0.0;
        for (int i = 0; i < points.size(); i++) {
            Point p = points.get(i);
            Point q = points.get((i + 1) % points.size());
            sum += p.x * q.y - q.x * p.y;
        }
        return sum * 0.5;
    }

    private static boolean inside(Point edgeStart, Point edgeEnd, Point point) {
        return cross(edgeStart, edgeEnd, point) >= -1.0e-9;
    }

    private static double cross(Point a, Point b, Point p) {
        return (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x);
    }

    private static Point intersection(Point p1, Point p2, Point a, Point b) {
        double rX = p2.x - p1.x;
        double rY = p2.y - p1.y;
        double sX = b.x - a.x;
        double sY = b.y - a.y;
        double denominator = rX * sY - rY * sX;
        if (Math.abs(denominator) <= 1.0e-12) {
            return p2;
        }
        double t = ((a.x - p1.x) * sY - (a.y - p1.y) * sX) / denominator;
        return new Point(p1.x + t * rX, p1.y + t * rY);
    }

    private record Point(double x, double y) {
    }
}
