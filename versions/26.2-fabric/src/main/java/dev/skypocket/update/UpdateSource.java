package dev.skypocket.update;

import java.time.Clock;
import java.time.Instant;

@FunctionalInterface
public interface UpdateSource {
    static Instant validRetry(Instant retry, Instant received) {
        if (retry == null || retry.isBefore(received)) return null;
        Instant limit = received.plus(UpdatePolicy.MAX_RETRY);
        return retry.isAfter(limit) ? limit : retry;
    }

    record Response(int status, String body, String etag, Instant retryAfter) {}

    Response fetch(String etag, Clock clock) throws Exception;
}
