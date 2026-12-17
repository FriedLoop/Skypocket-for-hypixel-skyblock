package dev.skypocket.skyblock;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TabListSnapshotTest {
    @Test
    void preservesGroupedTextAndProvidesImmutableViews() {
        var input = new ArrayList<>(List.of("Commissions:\nMithril Miner: 30%", "Area: Dwarven Mines"));
        var snapshot = TabListText.Snapshot.from(input, List.of("Area: Dwarven Mines"));
        input.clear();
        assertEquals(List.of("Commissions:\nMithril Miner: 30%", "Area: Dwarven Mines"), snapshot.entries());
        assertEquals(List.of("Commissions: Mithril Miner: 30%", "Area: Dwarven Mines"), snapshot.flat());
        assertEquals(List.of("Commissions:", "Mithril Miner: 30%", "Area: Dwarven Mines"), snapshot.lines());
        assertEquals(List.of("Area: Dwarven Mines"), snapshot.freshLines());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.lines().clear());
    }
}
