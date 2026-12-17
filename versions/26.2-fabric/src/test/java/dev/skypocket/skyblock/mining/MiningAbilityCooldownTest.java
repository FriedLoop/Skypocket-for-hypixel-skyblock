package dev.skypocket.skyblock.mining;

import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.mining.MiningAbility.MINING_SPEED_BOOST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiningAbilityCooldownTest {
    private final MiningAbilityCooldown cooldown = new MiningAbilityCooldown();

    @Test
    void chatStillAlertsOnceWhenTheTabShowsAvailableFirst() {
        cooldown.used(MINING_SPEED_BOOST, 1000);
        cooldown.tabAvailable(MINING_SPEED_BOOST, 21000);
        assertTrue(cooldown.readyMessage(MINING_SPEED_BOOST, 21100));
        assertFalse(cooldown.readyMessage(MINING_SPEED_BOOST, 21200));
    }

    @Test
    void joiningMidCooldownDoesNotTeachNextCastTheRemainingTime() {
        cooldown.tabCountdown(MINING_SPEED_BOOST, 7, 1000);
        assertEquals(7, cooldown.remainingSeconds(1000));
        cooldown.used(MINING_SPEED_BOOST, 9000);
        assertEquals(-1, cooldown.remainingSeconds(9000));

        cooldown.readyMessage(MINING_SPEED_BOOST, 129000);
        cooldown.used(MINING_SPEED_BOOST, 140000);
        assertEquals(120, cooldown.remainingSeconds(140000));
        cooldown.reset();
        cooldown.used(MINING_SPEED_BOOST, 150000);
        assertEquals(-1, cooldown.remainingSeconds(150000));
    }

    @Test
    void unchangedTabSampleDoesNotRestartCountdown() {
        cooldown.tabCountdown(MINING_SPEED_BOOST, 7, 1000);
        assertFalse(cooldown.tabCountdown(MINING_SPEED_BOOST, 7, 4000));
        assertEquals(4, cooldown.remainingSeconds(4000));
    }
}
