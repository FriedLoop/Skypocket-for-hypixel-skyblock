package dev.skypocket.update;

import java.time.Instant;

public record UpdateState(Phase phase, UpdateResolver.Result result, Instant lastSuccess,
                          Instant nextCheck, Failure failure, boolean diskError) {
    public enum Phase { UNCHECKED, CHECKING, SUCCESS, FAILED, UNKNOWN_VERSION }
    public enum Failure { NONE, NETWORK, TIMEOUT, HTTP, RATE_LIMIT, INVALID_DATA, PREVIOUS }

    public boolean available() {
        return phase == Phase.SUCCESS && result != null && result.status() == UpdateResolver.Status.AVAILABLE;
    }
}
