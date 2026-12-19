package dev.skypocket.skyblock.slayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Correlates the three server representations of a glyph on the client thread. */
final class YangGlyphTracker {
    private static final int LAUNCH_WINDOW = 5;
    private static final int LANDING_WINDOW = 3;
    private static final int MAX_FLIGHT = 60;
    // Observed T4 launch offsets: 0.74 to 1.40 horizontal, -0.84 to -0.28 vertical.
    private static final double LAUNCH_RADIUS_SQ = 2.0 * 2.0;
    private static final double MAX_LAUNCH_HEIGHT_DIFF = 1.5;
    private static final double LANDING_RADIUS_SQ = 4;

    private static final class Throw {
        final int tick;
        final int bossId;
        final Vec3 origin;
        final boolean local;
        boolean sawStand;

        Throw(int tick, int bossId, Vec3 origin, boolean local) {
            this.tick = tick;
            this.bossId = bossId;
            this.origin = origin;
            this.local = local;
        }
    }

    private final List<Throw> throwsSeen = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private final Map<BlockPos, Integer> placements = new HashMap<>();
    private int tick;

    private static final class Flight {
        final int id;
        final int start;
        final Vec3 origin;
        Supplier<Vec3> position;
        Vec3 last;
        int removed = -1;
        Throw source;
        BlockPos landed;
        boolean ambiguous;

        Flight(int id, int tick, Vec3 origin, Supplier<Vec3> position) {
            this.id = id;
            this.start = tick;
            this.origin = last = origin;
            this.position = position;
        }

        boolean matches(Throw event) {
            double dx = origin.x - event.origin.x;
            double dz = origin.z - event.origin.z;
            return Math.abs(start - event.tick) <= LAUNCH_WINDOW
                    && Math.abs(origin.y - event.origin.y) <= MAX_LAUNCH_HEIGHT_DIFF
                    && dx * dx + dz * dz <= LAUNCH_RADIUS_SQ;
        }

        boolean near(BlockPos pos) {
            return last.distanceToSqr(Vec3.atCenterOf(pos)) < LANDING_RADIUS_SQ;
        }
    }

    void clear() {
        throwsSeen.clear();
        flights.clear();
        placements.clear();
        tick = 0;
    }

    void thrown(int bossId, Vec3 origin, boolean local) {
        throwsSeen.add(new Throw(tick, bossId, origin, local));
    }

    // Capture the original position immediately, even when equipment precedes the throw packet.
    void equipped(int id, Vec3 origin, Supplier<Vec3> position) {
        if (flights.stream().noneMatch(f -> f.id == id)) {
            flights.add(new Flight(id, tick, origin, position));
        }
    }

    void blockChanged(BlockPos pos, boolean beacon) {
        if (flights.isEmpty() && throwsSeen.isEmpty()) return;
        if (beacon) {
            placements.putIfAbsent(pos.immutable(), tick);
        } else {
            placements.remove(pos);
            flights.removeIf(f -> pos.equals(f.landed));
        }
    }

    void update(List<SlayerRadarTarget> targets, Predicate<BlockPos> stillBeacon) {
        for (Flight flight : flights) {
            if (flight.removed < 0) {
                Vec3 next = flight.position.get();
                if (next == null) {
                    flight.removed = tick;
                    flight.position = null;
                } else {
                    flight.last = next;
                }
            }
            if (tick - flight.start <= LAUNCH_WINDOW) bind(flight);
        }
        for (Flight flight : flights) {
            if (flight.ambiguous || flight.source == null || !flight.source.local) continue;
            if (flight.removed >= 0 && flight.landed == null) matchLanding(flight);
            if (flight.ambiguous) continue;
            if (flight.landed != null && !stillBeacon.test(flight.landed)) {
                flight.ambiguous = true;
                continue;
            }
            Vec3 point = flight.landed == null ? flight.last : Vec3.atCenterOf(flight.landed);
            targets.add(new SlayerRadarTarget(flight.id, point.x, point.z, "minecraft:beacon", 2));
        }
        // Until equipment arrives, the only confirmed location is the throwing boss.
        for (Throw event : throwsSeen) {
            if (event.local && !event.sawStand) {
                targets.add(new SlayerRadarTarget(event.bossId, event.origin.x, event.origin.z,
                        "minecraft:beacon", 2));
            }
        }
        tick++;
        throwsSeen.removeIf(t -> tick - t.tick > LAUNCH_WINDOW);
        placements.values().removeIf(time -> tick - time > LANDING_WINDOW);
        flights.removeIf(f -> {
            if (f.landed != null) return f.ambiguous;
            if (f.removed >= 0) return tick - f.removed > LANDING_WINDOW;
            return tick - f.start > MAX_FLIGHT;
        });
    }

    // Other and unknown bosses compete too. Never resolve a tie by iteration order or proximity alone.
    private void bind(Flight flight) {
        for (Throw event : throwsSeen) {
            if (!flight.matches(event)) continue;
            event.sawStand = true;
            if ((flight.source != null && flight.source != event)
                    || flights.stream().anyMatch(other -> other != flight && other.matches(event))) {
                flight.ambiguous = true;
                continue;
            }
            flight.source = event;
        }
    }

    private void matchLanding(Flight flight) {
        for (var entry : placements.entrySet()) {
            BlockPos pos = entry.getKey();
            if (entry.getValue() < flight.start || !flight.near(pos)) continue;
            if (flight.landed != null || flights.stream().anyMatch(other -> other != flight && other.near(pos))) {
                flight.ambiguous = true;
                return;
            }
            flight.landed = pos;
        }
    }
}
