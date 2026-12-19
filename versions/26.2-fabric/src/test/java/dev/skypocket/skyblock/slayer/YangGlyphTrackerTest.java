package dev.skypocket.skyblock.slayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class YangGlyphTrackerTest {
    private final YangGlyphTracker tracker = new YangGlyphTracker();
    private static final Vec3 ORIGIN = new Vec3(1, 72, 5);
    private static final BlockPos LANDING = new BlockPos(8, 70, 10);
    private Vec3 head = ORIGIN;
    private boolean beacon = true;

    private List<SlayerRadarTarget> tick() {
        List<SlayerRadarTarget> targets = new ArrayList<>();
        tracker.update(targets, pos -> beacon);
        return targets;
    }

    @Test
    void markerAtMeasuredServerOffsetBindsEvenWhenEquipmentArrivesOneTickEarly() {
        // T4 sample, tick 1344. Offset relative to the boss base, not its scaled eye.
        Vec3 marker = ORIGIN.add(-1.16064453125, -0.5, -0.149169921875);
        tracker.equipped(2, marker, () -> head);
        assertTrue(tick().isEmpty());
        tracker.thrown(1, ORIGIN, true);
        head = new Vec3(8, 71, 10);
        for (int i = 0; i < 8; i++) {
            assertEquals(List.of(new SlayerRadarTarget(2, 8, 10, "minecraft:beacon", 2)), tick());
        }
    }

    @Test
    void differentFloorAndDistantStandCannotClaimLocalThrow() {
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN.add(0, -2.5, 0), () -> head);
        tracker.equipped(3, ORIGIN.add(2.75, 0, 0), () -> head);
        tracker.equipped(4, ORIGIN.add(1.2, -0.5, 0), () -> head);
        assertEquals(4, tick().getFirst().entityId());
    }

    @Test
    void launchFlightDelayedLandingAndRemoval() {
        tracker.thrown(1, ORIGIN, true);
        assertEquals(1, tick().getFirst().entityId());
        tracker.equipped(2, ORIGIN, () -> head);
        head = new Vec3(8, 71, 10);
        assertEquals(new SlayerRadarTarget(2, 8, 10, "minecraft:beacon", 2), tick().getFirst());
        head = null;
        assertEquals(8, tick().getFirst().x());
        tracker.blockChanged(LANDING, true);
        for (int i = 0; i < 120; i++) {
            assertEquals(new SlayerRadarTarget(2, 8.5, 10.5, "minecraft:beacon", 2), tick().getFirst());
        }
        tracker.blockChanged(LANDING, false);
        assertTrue(tick().isEmpty());
    }

    @Test
    void fastPickupDoesNotRestoreTheLaunchMarker() {
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN, () -> head);
        head = Vec3.atCenterOf(LANDING);
        tick();
        head = null;
        tracker.blockChanged(LANDING, true);
        assertEquals(2, tick().getFirst().entityId());
        tracker.blockChanged(LANDING, false);
        assertTrue(tick().isEmpty());
    }

    @Test
    void equipmentCanPrecedeThrowAndPlacementCanPrecedeDespawn() {
        tracker.equipped(2, ORIGIN, () -> head);
        assertTrue(tick().isEmpty());
        tracker.thrown(1, ORIGIN, true);
        head = Vec3.atCenterOf(LANDING);
        tracker.blockChanged(LANDING, true);
        assertEquals(2, tick().getFirst().entityId());
        head = null;
        for (int i = 0; i < 8; i++) assertEquals(1, tick().size());
        beacon = false;
        assertTrue(tick().isEmpty());
    }

    @Test
    void unknownOrForeignThrowDoesNotProduceMarkersEvenAfterLanding() {
        tracker.thrown(1, ORIGIN, false);
        tracker.equipped(2, ORIGIN, () -> head);
        head = Vec3.atCenterOf(LANDING);
        assertTrue(tick().isEmpty());
        head = null;
        tracker.blockChanged(LANDING, true);
        assertTrue(tick().isEmpty());
    }

    @Test
    void competingSourcesOrTwoPossibleStandsAreRejected() {
        tracker.thrown(1, ORIGIN, true);
        tracker.thrown(3, ORIGIN, false);
        tracker.equipped(2, ORIGIN, () -> head);
        assertTrue(tick().isEmpty());
        tracker.clear();
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN, () -> head);
        tracker.equipped(4, ORIGIN, () -> head);
        assertTrue(tick().isEmpty());
    }

    @Test
    void overlappingLandingsCannotStealAnotherPlayersBeacon() {
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN, () -> head);
        Vec3 other = ORIGIN.add(10, 0, 0);
        tracker.thrown(3, other, false);
        tracker.equipped(4, other, () -> head);
        head = Vec3.atCenterOf(LANDING);
        assertEquals(1, tick().size());
        head = null;
        tracker.blockChanged(LANDING, true);
        assertTrue(tick().isEmpty());
    }

    @Test
    void multipleOrDistantBlocksAndLateEquipmentNeverLatch() {
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN, () -> head);
        head = Vec3.atCenterOf(LANDING);
        tick();
        head = null;
        tracker.blockChanged(LANDING, true);
        tracker.blockChanged(LANDING.above(), true);
        assertTrue(tick().isEmpty());
        tracker.clear();
        tracker.thrown(1, ORIGIN, true);
        tracker.equipped(2, ORIGIN, () -> ORIGIN);
        tracker.blockChanged(LANDING, true);
        assertEquals(1, tick().getFirst().x());
        tracker.clear();
        for (int i = 0; i < 8; i++) assertTrue(tick().isEmpty());
        tracker.thrown(1, ORIGIN, true);
        for (int i = 0; i < 8; i++) tick();
        tracker.equipped(2, ORIGIN, () -> ORIGIN);
        assertTrue(tick().isEmpty());
    }
}
