package dev.skypocket.skyblock.mining;

import org.junit.jupiter.api.Test;

import static dev.skypocket.skyblock.mining.MiningCooldownPolling.Sample.AVAILABLE;
import static dev.skypocket.skyblock.mining.MiningCooldownPolling.Sample.COUNTDOWN;
import static dev.skypocket.skyblock.mining.MiningCooldownPolling.Sample.MISSING;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiningCooldownPollingTest {
    private final MiningCooldownPolling polling = new MiningCooldownPolling();

    @Test
    void miningArrivalBypassesNormalIntervalAndStopsFastPollOnAvailable() {
        polling.finishPoll(1000, MISSING);
        assertFalse(polling.isDue(2000));
        polling.start(2000, false);
        assertTrue(polling.isDue(2000));
        polling.finishPoll(2000, MISSING);
        assertFalse(polling.isDue(2999));
        assertTrue(polling.isDue(3000));
        polling.finishPoll(3000, AVAILABLE);
        assertFalse(polling.isRetrying(3000));
        assertFalse(polling.isDue(14999));
        assertTrue(polling.isDue(15000));
    }

    @Test
    void miningArrivalStopsFastPollOnCountdown() {
        polling.start(1000, false);
        polling.finishPoll(1000, COUNTDOWN);
        assertFalse(polling.isRetrying(1000));
        assertTrue(polling.isDue(13000));
    }

    @Test
    void missingWidgetFallsBackToNormalPollingWhenTheWindowExpires() {
        polling.start(1000, false);
        polling.finishPoll(15500, MISSING);
        assertTrue(polling.isDue(16000));
        polling.finishPoll(16000, MISSING);
        assertFalse(polling.isRetrying(16000));
        assertFalse(polling.isDue(17000));
        assertTrue(polling.isDue(28000));
    }

    @Test
    void aCastStillWaitsForCountdownIfTheArrivalSignalFollowsIt() {
        polling.start(1000, true);
        polling.start(1100, false);
        polling.finishPoll(1100, AVAILABLE);
        assertTrue(polling.isRetrying(1100));
        polling.finishPoll(2100, COUNTDOWN);
        assertFalse(polling.isRetrying(2100));
    }
}
