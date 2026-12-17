package dev.skypocket.skyblock;

import dev.skypocket.config.ModConfig;
import dev.skypocket.skyblock.mining.DrillFuelTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ActionBarInputTest {
    private final ModConfig config = new ModConfig();

    @BeforeEach
    void enableAllThreeDisplays() {
        config.statsDisplayBlock.statsEnabled = true;
        config.skillDisplayBlock.skillDisplayEnabled = true;
        config.drillFuelBarBlock.drillFuelBarEnabled = true;
        resetTrackers();
    }

    @AfterEach
    void clearTrackers() {
        resetTrackers();
    }

    @Test
    void allThreeTrackersReadOriginalFieldsBeforeTheyAreHidden() {
        Component original = actionBar();
        String originalText = original.getString();
        assertTrue(ActionBarInput.read(original, true, () -> true, () -> true, config.skillDisplayBlock));
        Component displayed = ActionBarFieldHider.rewrite(original, config);

        assertEquals(1390, PlayerStatsTracker.health());
        assertEquals(171, PlayerStatsTracker.maxMana());
        assertEquals(375, PlayerStatsTracker.overflowMana());
        assertEquals(SkillDisplayTracker.Skill.MINING, SkillDisplayTracker.skill());
        assertEquals(26921, DrillFuelTracker.fuel());
        assertEquals(50000, DrillFuelTracker.maxFuel());
        assertEquals("Secrets 2/5", displayed.getString().strip());
        assertEquals(originalText, original.getString());
    }

    @Test
    void drillReadsTheStyleBoundaryAsASeparatorBetweenAdjacentNumbers() {
        Component original = Component.literal("Counter 2")
                .append(Component.literal("26,921/50k Drill Fuel").withStyle(ChatFormatting.DARK_GREEN));
        assertTrue(ActionBarInput.read(original, true, () -> true, () -> true, config.skillDisplayBlock));
        assertEquals(26921, DrillFuelTracker.fuel());
    }

    @Test
    void nonOverlayMessagesLeaveTheLastActionBarDataAlone() {
        ActionBarInput.read(actionBar(), true, () -> true, () -> true, config.skillDisplayBlock);

        assertTrue(ActionBarInput.read(Component.empty(), false,
                () -> fail("Normal chat should not check scope"),
                () -> fail("Normal chat should not inspect the held item"), config.skillDisplayBlock));
        assertEquals(1390, PlayerStatsTracker.health());
        assertEquals(SkillDisplayTracker.Skill.MINING, SkillDisplayTracker.skill());
        assertEquals(26921, DrillFuelTracker.fuel());
    }

    @Test
    void featureGatesAndOutOfScopeResetStillApply() {
        ActionBarInput.read(actionBar(), true, () -> true, () -> true, config.skillDisplayBlock);
        config.skillDisplayBlock.skillDisplayEnabled = false;
        ActionBarInput.read(actionBar(), true, () -> true, () -> false, config.skillDisplayBlock);
        assertTrue(PlayerStatsTracker.hasData());
        assertNull(SkillDisplayTracker.skill());
        assertFalse(DrillFuelTracker.hasData());

        config.skillDisplayBlock.skillDisplayEnabled = true;
        ActionBarInput.read(actionBar(), true, () -> true, () -> true, config.skillDisplayBlock);
        assertTrue(ActionBarInput.read(actionBar(), true, () -> false,
                () -> fail("Out-of-scope messages should not inspect the held item"), config.skillDisplayBlock));
        assertFalse(PlayerStatsTracker.hasData());
        assertNull(SkillDisplayTracker.skill());
        assertFalse(DrillFuelTracker.hasData());
    }

    private static Component actionBar() {
        return Component.literal("1,390/1,390\uE010").withStyle(ChatFormatting.RED)
                .append("     ")
                .append(Component.literal("183/171\uE003").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("375\uE017").withStyle(ChatFormatting.DARK_AQUA))
                .append("     ")
                .append("+10 Mining (1,500/2,000)")
                .append("     ")
                .append(Component.literal("26,921/50k Drill Fuel").withStyle(ChatFormatting.DARK_GREEN))
                .append("     ")
                .append("Secrets 2/5");
    }

    private static void resetTrackers() {
        PlayerStatsTracker.reset();
        SkillDisplayTracker.reset();
        DrillFuelTracker.reset();
    }
}
