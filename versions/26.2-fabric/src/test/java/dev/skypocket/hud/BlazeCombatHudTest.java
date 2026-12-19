package dev.skypocket.hud;

import dev.skypocket.config.feature.BlazeSlayerHelperConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlazeCombatHudTest {
    @Test void neverSuggestUsingTheWrongDaggerWhenSwitchPromptsAreDisabled() {
        var config = new BlazeSlayerHelperConfig();
        assertTrue(BlazeCombatHud.showControls(true, true, config));
        assertFalse(BlazeCombatHud.showControls(false, false, config));
        config.switchWeapon = false;
        assertFalse(BlazeCombatHud.showControls(true, true, config));
        assertTrue(BlazeCombatHud.showControls(false, true, config));
        config.switchMode = false;
        assertFalse(BlazeCombatHud.showControls(false, true, config));
        config.hideCorrect = false;
        assertTrue(BlazeCombatHud.showControls(false, false, config));
    }
}
