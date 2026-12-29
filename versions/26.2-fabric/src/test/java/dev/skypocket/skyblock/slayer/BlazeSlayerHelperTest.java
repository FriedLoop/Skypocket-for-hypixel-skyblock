package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ModConfig;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.slayer.FirePits.Stage.*;
import static org.junit.jupiter.api.Assertions.*;

class BlazeSlayerHelperTest {
    @Test void pillarsConsumeOneAlertEachEvenWhenMutedOrMissing() {
        var cfg = new ModConfig().blazeSlayerHelperBlock;
        cfg.pillarAudio.sound = "missing.mp3";
        cfg.pillarAudio.volume = 0;
        boolean warned = false;
        int count = 0;
        for (int seconds : new int[]{5, 4, 3, 3, 2, 1}) {
            var audio = BlazeSlayerHelper.pillarAlert(cfg, seconds, warned);
            if (audio != null) {
                assertSame(cfg.pillarAudio, audio);
                assertEquals(3, seconds);
                warned = true;
                count++;
            }
        }
        assertEquals(1, count);
        assertSame(cfg.pillarAudio, BlazeSlayerHelper.pillarAlert(cfg, 2, false));
        assertNull(BlazeSlayerHelper.pillarAlert(cfg, 0, false));
        cfg.urgent = false;
        assertNull(BlazeSlayerHelper.pillarAlert(cfg, 3, false));
        cfg.urgent = true;
        cfg.pillarSound = false;
        assertNull(BlazeSlayerHelper.pillarAlert(cfg, 3, false));
        cfg.pillarSound = true;
        cfg.pillar = false;
        assertNull(BlazeSlayerHelper.pillarAlert(cfg, 3, false));
    }

    @Test void pitSoundsOnlyOnEntryRegardlessOfTextWarning() {
        var cfg = new ModConfig().blazeSlayerHelperBlock;
        assertNull(BlazeSlayerHelper.pitAlert(cfg, false, true));
        cfg.pitSound = true;
        cfg.underfoot = false;
        boolean previous = false;
        int count = 0;
        for (boolean inside : new boolean[]{false, true, true, false, false, true, true}) {
            var audio = BlazeSlayerHelper.pitAlert(cfg, previous, inside);
            if (audio != null) {
                assertSame(cfg.pitAudio, audio);
                assertTrue(inside && !previous);
                count++;
            }
            previous = inside;
        }
        assertEquals(2, count);
    }

    @Test void localFightWorksWithoutCustomNametags() {
        var c = new ModConfig();
        c.slayerNametagBlock.slayerNametagEnabled = false;
        assertFalse(c.blazeSlayerHelperBlock.enabled);
        c.blazeSlayerHelperBlock.enabled = true;
        assertTrue(SlayerBossTracker.needsBoss(c, "Inferno Demonlord"));
        assertTrue(SlayerRadar.blazeEnabled(c));
        c.blazeSlayerHelperBlock.radar = false;
        assertFalse(SlayerRadar.blazeEnabled(c));
    }

    @Test void capturedTimersDistinguishTransitionsAndImmunity() {
        assertNull(BlazeSlayerHelper.parse("Danger!"));
        assertNull(BlazeSlayerHelper.parse("04:19"));
        assertTrue(BlazeSlayerHelper.parse("IMMUNE 04:11").immune());
        assertEquals("SPIRIT", BlazeSlayerHelper.parse("SPIRIT ♨8 04:11").mode());
        assertEquals("ASHEN", BlazeSlayerHelper.parse("ASHEN ♨8 03:52").mode());
        assertEquals(3, BlazeSlayerHelper.parse("CRYSTAL ♨3 03:41").hits());
        assertArrayEquals(new int[]{2, 8}, BlazeSlayerHelper.pillarLine("2s 8 hits"));
        assertArrayEquals(new int[]{1, 1}, BlazeSlayerHelper.pillarLine("1s 1 hit"));
        assertNull(BlazeSlayerHelper.pillarLine("AURIC ♨8 04:01"));
    }

    @Test void targetFollowsImmunityAndNeverGuessesOnAmbiguousUpdates() {
        var boss = new BlazeSlayerHelper.Target(null, null, BlazeSlayerHelper.parse("ASHEN ♨8 04:19"));
        var first = new BlazeSlayerHelper.Target(null, null, BlazeSlayerHelper.parse("SPIRIT ♨8 04:11"));
        var immune = new BlazeSlayerHelper.Target(null, null, BlazeSlayerHelper.parse("IMMUNE 04:11"));
        var second = new BlazeSlayerHelper.Target(null, null, BlazeSlayerHelper.parse("ASHEN ♨8 04:06"));
        assertSame(first, BlazeSlayerHelper.select(boss, java.util.List.of(first, immune)));
        assertSame(second, BlazeSlayerHelper.select(null, java.util.List.of(immune, second)));
        assertNull(BlazeSlayerHelper.select(boss, java.util.List.of(immune)));
        assertNull(BlazeSlayerHelper.select(boss, java.util.List.of(first, second)));
        assertSame(boss, BlazeSlayerHelper.select(boss, java.util.List.of()));
    }

    @Test void capturedPillarLosesBlocksFromTheTopWhileItsLabelLags() {
        assertArrayEquals(new int[]{7, 8}, BlazeSlayerHelper.pillarLine("7s 8 hits"));
        assertArrayEquals(new int[]{5, 1}, BlazeSlayerHelper.pillarLine("5s 1 hits"));
        int[] column = {1, 2, 3, 4};
        for (int n = 4; n >= 0; n--) {
            assertEquals(n, BlazeSlayerHelper.pillarHeight(76, y -> column[y - 76]));
            if (n > 0) column[n - 1] = 0;
        }
        assertEquals(0, BlazeSlayerHelper.pillarHeight(76, y -> 2));
    }

    @Test void replayBothT3WavesIncludingStepsAndDelayedFire() {
        // Red, yellow, black, ignition, air. Relative X/Z and elevation mask from the T3 trace.
        int[][] rows = {
                {614,624,634,646,697,0,0,0}, {619,630,641,651,703,-3,-3,0},
                {624,634,645,656,708,-3,3,0}, {630,641,651,662,713,3,-3,0},
                {634,645,655,666,720,3,3,12}, {990,1000,1010,1021,1073,0,0,0},
                {995,1005,1015,1026,1078,-3,-3,0}, {1000,1010,1020,1032,1082,-3,3,0},
                {1005,1015,1025,1037,1088,3,-3,2}, {1010,1020,1030,1042,1093,3,3,0}
        };
        int[][] shape = {{0,0},{0,-1},{1,0},{0,1},{-1,0}};
        FirePits.Stage[] stages = {RED, YELLOW, BLACK, FIRE, null};
        for (boolean predict : new boolean[]{false, true}) {
            var pits = new FirePits();
            for (int t = 614; t <= 1093; t++) {
                int expected = 0, burning = 0;
                for (int[] row : rows) {
                    if (t >= row[0] && t < row[4]) expected += 5;
                    if (t >= row[3] && t < row[4]) burning += 5;
                    for (int phase = 0; phase < 5; phase++) {
                        if (t != row[phase]) continue;
                        for (int j = 4; j >= 0; j--) {
                            var pos = new BlockPos(row[5] + shape[j][0], 129 + ((row[7] >> j) & 1), row[6] + shape[j][1]);
                            pits.change(phase >= 3 ? pos.above() : pos, stages[phase], t, predict);
                        }
                    }
                }
                var tiles = pits.snapshot(t, predict);
                if (t == 614 || t == 990) assertEquals(predict ? 25 : 5, tiles.size());
                assertEquals(expected, tiles.values().stream().filter(v -> v.stage() != PREDICTED).count(), "tick " + t);
                assertEquals(burning, tiles.values().stream().filter(v -> v.stage() == FIRE).count(), "tick " + t);
            }
        }
    }

    @Test void isolatedTerracottaAndStaleFireDoNotPersist() {
        var pits = new FirePits();
        var p = new BlockPos(1, 2, 3);
        pits.change(p, RED, 0, true);
        pits.change(p.above(), FIRE, 1, true);
        assertTrue(pits.snapshot(1, true).isEmpty());
        for (var floor : new BlockPos[]{p, p.east(), p.west(), p.north(), p.south()}) pits.change(floor, RED, 10, true);
        assertTrue(pits.snapshot(40, true).isEmpty());
    }
}
