package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlayerBossTrackerTest {
    @Test
    void lateOwnerAndLiveToggleUseTheCurrentVisibilityPolicy() {
        assertFalse(SlayerNametagTracker.shouldRedraw(false, null, "Local"));
        assertTrue(SlayerNametagTracker.shouldRedraw(false, "LOCAL", "Local"));
        String other = SlayerLabelBinding.ownerInLine("James‘ SLAYER BOSS");
        assertTrue(SlayerNametagTracker.shouldRedraw(true, other, "Local"));
        assertFalse(SlayerNametagTracker.shouldRedraw(false, other, "Local"));
        assertTrue(SlayerNametagTracker.shouldRedraw(false, other, "james"));
        assertTrue(EndermanSlayerHelper.shouldHideLaserFor(other, "Local"));
        assertFalse(EndermanSlayerHelper.shouldHideLaserFor(other, "james"));
        assertFalse(EndermanSlayerHelper.shouldHideLaserFor(null, "Local"));
    }

    @Test
    void overlappingLinesOrCompetingBossesRequireHalfABlockOfSeparation() {
        assertTrue(SlayerLabelBinding.clearlyCloser(1, Double.POSITIVE_INFINITY));
        assertFalse(SlayerLabelBinding.clearlyCloser(1, 1));
        assertFalse(SlayerLabelBinding.clearlyCloser(1, 0.25));
        assertFalse(SlayerLabelBinding.clearlyCloser(1, 1.49 * 1.49));
        assertTrue(SlayerLabelBinding.clearlyCloser(1, 2.25));
    }

    @Test
    void helpersTrackTheirOwnBossesWithNametagsOff() {
        var cfg = new ModConfig();
        cfg.slayerNametagBlock.slayerNametagEnabled = false;
        cfg.wolfSlayerHelperBlock.wolfHelperEnabled = true;
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Packmaster Soul"));
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Sven Packmaster"));
        assertFalse(SlayerBossTracker.needsBoss(cfg, "Voidgloom Seraph"));
        cfg.endermanSlayerHelperBlock.endermanHelperEnabled = true;
        cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers = true;
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Voidgloom Seraph"));
        assertFalse(SlayerBossTracker.needsBoss(cfg, "Inferno Demonlord"));
        cfg.slayerNametagBlock.slayerNametagEnabled = true;
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Inferno Demonlord"));
    }
}
