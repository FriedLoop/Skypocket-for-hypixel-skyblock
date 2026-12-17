package dev.skypocket.skyblock.mining;

/** Schedules the normal widget poll and the short retries used after an arrival or cast. */
final class MiningCooldownPolling {
    private static final long NORMAL_INTERVAL_MS = 12000;
    private static final long RETRY_INTERVAL_MS = 1000;
    private static final long RETRY_WINDOW_MS = 15000;

    enum Sample { MISSING, AVAILABLE, COUNTDOWN, UNCHANGED_COUNTDOWN }

    private long nextPoll;
    private long retryUntil;
    private boolean waitForCountdown;

    void start(long now, boolean waitForCountdown) {
        this.waitForCountdown = waitForCountdown || (isRetrying(now) && this.waitForCountdown);
        retryUntil = now + RETRY_WINDOW_MS;
        nextPoll = now;
    }

    boolean isDue(long now) {
        return now >= nextPoll;
    }

    boolean isRetrying(long now) {
        return now < retryUntil;
    }

    void finishPoll(long now, Sample sample) {
        boolean found = waitForCountdown ? sample == Sample.COUNTDOWN : sample != Sample.MISSING;
        if (found || !isRetrying(now)) retryUntil = 0;
        nextPoll = isRetrying(now) ? Math.min(now + RETRY_INTERVAL_MS, retryUntil) : now + NORMAL_INTERVAL_MS;
    }

    void reset() {
        nextPoll = 0;
        retryUntil = 0;
        waitForCountdown = false;
    }
}
