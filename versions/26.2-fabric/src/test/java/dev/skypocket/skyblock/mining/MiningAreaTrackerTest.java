package dev.skypocket.skyblock.mining;

import dev.skypocket.net.SidebarSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MiningAreaTrackerTest {
    private final MiningAreaTracker.ArrivalProbe probe = new MiningAreaTracker.ArrivalProbe();

    @Test
    void waitsForLocationThenSignalsOnceEvenAcrossTransfersInTheSameMine() {
        probe.begin();
        assertFalse(probe.poll(1000, () -> MiningAreaTracker.classify(null, null)));
        assertFalse(probe.poll(1499, () -> fail("Should wait before retrying")));
        assertTrue(probe.poll(1500, () -> MiningAreaTracker.classify(null, "Crystal Hollows")));
        assertFalse(probe.poll(3000, () -> fail("Already confirmed for this arrival")));

        probe.begin();
        assertTrue(probe.poll(3100, () -> MiningAreaTracker.classify("Crystal Nucleus", null)));
    }

    @Test
    void stopsOnKnownNonMiningAreaOrWhenLocationNeverArrives() {
        probe.begin();
        assertFalse(probe.poll(1000, () -> MiningAreaTracker.classify(null, "Hub")));
        assertFalse(probe.poll(1500, () -> fail("Should stop in a known non-mining area")));

        probe.begin();
        assertFalse(probe.poll(2000, () -> MiningAreaTracker.classify("Unfamiliar sub-area", null)));
        assertFalse(probe.poll(12000, () -> fail("Should stop when the probe expires")));
    }

    @Test
    void aFreshTabAreaCanResolveAnUnfamiliarSidebarArea() {
        assertEquals(MiningAreaTracker.Area.MINING, MiningAreaTracker.classify("New sub-area", "Dwarven Mines"));
    }

    @Test
    void aRetainedSidebarRowOnlyConfirmsMiningAfterItsTextRefreshes() {
        String areaLine = "\uE067 Dwarven Village";
        var retained = new SidebarSnapshot("sb", "SKYBLOCK", List.of(
                new SidebarSnapshot.Row(areaLine, "", false, false)));
        assertNull(MiningAreaTracker.sidebarArea(retained, true));

        var refreshed = new SidebarSnapshot("sb", "SKYBLOCK", List.of(
                new SidebarSnapshot.Row("", areaLine, false, true)));
        String freshArea = MiningAreaTracker.sidebarArea(refreshed, true);
        assertEquals(MiningAreaTracker.Area.MINING, MiningAreaTracker.classify(freshArea, null));
    }
}
