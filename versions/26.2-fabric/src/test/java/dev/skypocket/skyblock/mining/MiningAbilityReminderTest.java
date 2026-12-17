package dev.skypocket.skyblock.mining;

import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.mining.MiningAbility.MINING_SPEED_BOOST;
import static dev.skypocket.skyblock.mining.MiningAbilityEvents.Source.PLAYER_CHAT;
import static dev.skypocket.skyblock.mining.MiningAbilityEvents.Source.SYSTEM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MiningAbilityReminderTest {
    private final MiningAbilityReminder reminder = new MiningAbilityReminder();

    @Test
    void firstServerReadyAfterSkyBlockTransferAlertsImmediatelyAndOnlyOnce() {
        reminder.observe(true, true, false, false, 1000);
        reminder.beginArrival(2000);
        reminder.observe(false, false, true, false, 2010);

        assertNull(reminder.ready(MINING_SPEED_BOOST, PLAYER_CHAT, false, 2015));
        assertEquals(MINING_SPEED_BOOST, reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 2020));
        reminder.beginArrival(2030);
        reminder.observe(false, false, true, false, 2050);
        assertEquals(MINING_SPEED_BOOST, reminder.visibleAbility(2050));
        assertNull(reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 2100));

        assertNull(reminder.observe(true, true, false, false, 2600));
        assertNull(reminder.ready(MINING_SPEED_BOOST, PLAYER_CHAT, true, 2610));
        assertEquals(MINING_SPEED_BOOST, reminder.visibleAbility(5019));
        assertNull(reminder.visibleAbility(5020));
    }

    @Test
    void unconfirmedServerMessageWaitsForSkyBlockThenAlertsOnce() {
        reminder.beginArrival(1000);
        assertNull(reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 1200));
        assertNull(reminder.visibleAbility(1200));
        assertEquals(MINING_SPEED_BOOST, reminder.observe(true, true, false, false, 1500));
        assertNull(reminder.observe(true, true, false, false, 1510));
        assertNull(reminder.ready(MINING_SPEED_BOOST, SYSTEM, true, 1520));
    }

    @Test
    void pendingMessagesExpireOrAreDiscardedWhenLeavingTheConnectionOrSkyBlock() {
        reminder.beginArrival(1000);
        reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 1200);
        assertNull(reminder.observe(true, true, false, false, 4200));

        reminder.resetConnection();
        reminder.beginArrival(5000);
        reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 5100);
        reminder.resetConnection();
        assertNull(reminder.observe(true, true, false, false, 5200));

        reminder.resetConnection();
        reminder.beginArrival(6000);
        reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 6100);
        reminder.observe(false, false, false, true, 6200);
        assertNull(reminder.observe(true, true, false, false, 6300));
    }

    @Test
    void newArrivalAndNewCastCanEachAlertAgain() {
        reminder.observe(true, true, false, false, 1000);
        assertEquals(MINING_SPEED_BOOST, reminder.ready(MINING_SPEED_BOOST, SYSTEM, true, 1100));
        reminder.beginArrival(1200);
        assertEquals(MINING_SPEED_BOOST, reminder.ready(MINING_SPEED_BOOST, SYSTEM, false, 1300));

        reminder.observe(true, true, false, false, 1400);
        reminder.used(MINING_SPEED_BOOST);
        assertEquals(MINING_SPEED_BOOST, reminder.ready(MINING_SPEED_BOOST, SYSTEM, true, 1500));
    }
}
