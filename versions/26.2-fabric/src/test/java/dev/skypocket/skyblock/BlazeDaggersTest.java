package dev.skypocket.skyblock;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlazeDaggersTest {
    @Test void changedAttunementRespectsWeaponAndModePrompts() {
        var cfg = new dev.skypocket.config.feature.BlazeSlayerHelperConfig();
        var weapon = new BlazeDaggers.Prompt(1, true, true, null);
        var mode = new BlazeDaggers.Prompt(2, false, true, null);
        var correct = new BlazeDaggers.Prompt(2, false, false, null);
        assertNull(BlazeDaggers.switchAlert(cfg, null, "ASHEN", weapon));
        cfg.switchSound = true;
        assertSame(cfg.switchAudio, BlazeDaggers.switchAlert(cfg, null, "ASHEN", weapon));
        assertNull(BlazeDaggers.switchAlert(cfg, "ASHEN", "ASHEN", weapon));
        assertNull(BlazeDaggers.switchAlert(cfg, "ASHEN", "AURIC", correct));
        cfg.switchWeapon = false;
        assertNull(BlazeDaggers.switchAlert(cfg, "ASHEN", "AURIC", weapon));
        assertSame(cfg.switchAudio, BlazeDaggers.switchAlert(cfg, "ASHEN", "AURIC", mode));
        cfg.switchMode = false;
        assertNull(BlazeDaggers.switchAlert(cfg, "ASHEN", "AURIC", mode));
    }

    @Test void mapsCapturedAttunementFieldsToHotbar() {
        int[] slots = {2,-1,-1,-1,-1,-1,-1,0,-1};
        String[] expected = {"ASHEN", "AURIC", "SPIRIT", "CRYSTAL"};
        for (int i = 0; i < 4; i++) {
            assertEquals(i, BlazeDaggers.mode(expected[i]));
            assertEquals(i < 2 ? 7 : 0, BlazeDaggers.choose(slots, 0, i));
        }
        assertEquals(-1, BlazeDaggers.choose(slots, 0, BlazeDaggers.mode("IMMUNE")));
        assertEquals(-1, BlazeDaggers.choose(new int[]{0,-1}, 1, 3));
        assertEquals(1, BlazeDaggers.choose(new int[]{0,1}, 0, 1));
        assertEquals(1, BlazeDaggers.choose(new int[]{2,2}, 1, 3));
    }
}
