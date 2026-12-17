package dev.skypocket.skyblock.mining;

import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.mining.MiningAbility.MINING_SPEED_BOOST;
import static dev.skypocket.skyblock.mining.MiningAbilityEvents.Source.PLAYER_CHAT;
import static dev.skypocket.skyblock.mining.MiningAbilityEvents.Source.SYSTEM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MiningAbilityEventsTest {
    @Test
    void translatesExactMessagesAndDeduplicatesAcrossChatChannels() {
        MiningAbilityEvents messages = new MiningAbilityEvents();
        String used = "You used your Mining Speed Boost Pickaxe Ability!";
        assertNull(messages.accept("Player: " + used, PLAYER_CHAT, 900));
        assertEquals(new MiningAbilityEvents.Transition(MINING_SPEED_BOOST, MiningAbilityEvents.Kind.USED, 1000, SYSTEM),
                messages.accept(used, SYSTEM, 1000));
        assertEquals(MiningAbilityEvents.Kind.EXPIRED,
                messages.accept("Your Mining Speed Boost has expired!", SYSTEM, 1100).kind());
        assertNull(messages.accept(used, PLAYER_CHAT, 1200));
        assertEquals(MiningAbilityEvents.Kind.READY,
                messages.accept("Mining Speed Boost is now available!", SYSTEM, 1300).kind());
        messages.resetSession();
        assertNotNull(messages.accept(used, SYSTEM, 1350));
    }

    @Test
    void playerChatCannotSuppressAnImmediateReadyMessageFromTheServer() {
        MiningAbilityEvents messages = new MiningAbilityEvents();
        String ready = "Mining Speed Boost is now available!";
        assertEquals(PLAYER_CHAT, messages.accept(ready, PLAYER_CHAT, 1000).source());
        assertEquals(SYSTEM, messages.accept(ready, SYSTEM, 1001).source());
        assertNull(messages.accept(ready, SYSTEM, 1010));
    }
}
