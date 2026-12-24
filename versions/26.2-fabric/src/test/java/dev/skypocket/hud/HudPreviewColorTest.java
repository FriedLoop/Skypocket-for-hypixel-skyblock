package dev.skypocket.hud;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.modules.CommissionsFeature;
import dev.skypocket.feature.modules.EndermanSlayerHelperFeature;
import dev.skypocket.feature.modules.MiningAbilityReminderFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudPreviewColorTest {
    @Test void sampleUsesTheCurrentHeaderAndProgressColorsIncludingAlpha() {
        var config = new ModConfig();
        var colors = config.commissionsBlock;
        colors.commissionsHeaderColor = 0x70223344;
        colors.commissionsStartColor = 0x6000FF00;
        colors.commissionsDoneColor = 0x6000FF00;
        var sample = CommissionHudElement.previewRows(config);
        assertEquals(0x70223344, sample.getFirst().color());
        assertEquals(0x6000FF00, sample.get(1).color());
        colors.commissionsDoneColor = 0x85FF0000;
        assertEquals(0x85FF0000, CommissionHudElement.previewRows(config).getLast().color());
    }

    @Test void reminderPreviewPreservesAlphaAndLiveFadeStillApplies() {
        assertEquals(0x80447799, MiningAbilityHudElement.faded(0x80447799, 255));
        assertEquals(0x40447799, MiningAbilityHudElement.faded(0x80447799, 128));
        assertEquals(0x00447799, MiningAbilityHudElement.faded(0x80447799, 0));
    }

    @Test void singleColorPreviewsUseAlertColorsAndMultiColorPreviewsHavePainters() {
        var config = new ModConfig();
        var glyph = new EndermanSlayerHelperFeature().hud().getFirst();
        assertEquals(0xFFFF5555, glyph.previewColor(config));
        var mining = new MiningAbilityReminderFeature().hud();
        var cooldown = mining.stream().filter(s -> s.targetName().equals("MINING_ABILITY")).findFirst().orElseThrow();
        assertEquals(0xFFFF5555, cooldown.previewColor(config));
        assertNotNull(mining.stream().filter(s -> s.targetName().equals("MINING_ABILITY_SUBTITLE"))
                .findFirst().orElseThrow().preview());
        assertNotNull(new CommissionsFeature().hud().getFirst().preview());
    }
}
