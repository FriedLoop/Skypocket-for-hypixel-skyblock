package dev.skypocket.update;

import java.time.Duration;

/** Independent deadlines, even where two policies currently use the same duration. */
public final class UpdatePolicy {
    private UpdatePolicy() {}

    public static final Duration MANUAL_COOLDOWN = Duration.ofSeconds(10);
    static final Duration CHECK_INTERVAL = Duration.ofHours(12);
    static final Duration AUTO_FALLBACK = Duration.ofHours(12);
    static final Duration PENDING_POLL = Duration.ofMinutes(30);
    static final Duration PENDING_WINDOW = Duration.ofHours(48);
    static final Duration API_CONFIRMATION_TTL = Duration.ofHours(48);
    static final Duration FAILURE_BACKOFF = Duration.ofMinutes(30);
    static final Duration HISTORY = Duration.ofDays(7);
    static final Duration MAX_RETRY = Duration.ofDays(30);
    static final Duration HTTP_TIMEOUT = Duration.ofSeconds(3);
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    static final Duration NOTIFICATION_FLUSH = Duration.ofSeconds(1);
}
