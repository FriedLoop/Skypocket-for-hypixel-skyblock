package dev.skypocket.skyblock.mining;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommissionTrackerTest {
    @Test
    void ignoresSkillProgressWithoutLosingTheFourthCommission() {
        var entries = CommissionTracker.parse(List.of("Mining 42: 72%", "Titanium Miner: DONE",
                "Commissions:", "Mithril Miner: 30%", "Foraging 28: 53%",
                "Goblin Slayer: 55%", "Ice Walker Slayer: 90%"));
        assertEquals(List.of("Titanium Miner", "Mithril Miner", "Goblin Slayer", "Ice Walker Slayer"),
                entries.stream().map(CommissionTracker.Entry::name).toList());
        assertTrue(entries.getFirst().done());
    }

    @Test
    void hidesStaleCommissionRowsWhenTheWidgetHeaderDisappears() {
        assertTrue(CommissionTracker.parse(List.of("Mithril Miner: 30%", "Mining 42: 72%")).isEmpty());
    }
}
