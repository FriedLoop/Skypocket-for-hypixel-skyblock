package dev.skypocket.skyblock.mining;

import java.util.EnumMap;
import java.util.Map;

/** Reconciles chat transitions with the last observed Tab countdown. All times are in ms. */
final class MiningAbilityCooldown {
    private static final long USED_GRACE_MS = 4000;
    private static final long AVAILABLE_HIDE_MS = 30000;
    private static final long REMINDER_DEDUP_MS = 5000;

    enum State { NONE, COOLDOWN, AVAILABLE }

    private final Map<MiningAbility, Long> durations = new EnumMap<>(MiningAbility.class);
    private final Map<MiningAbility, Long> lastReadyMessages = new EnumMap<>(MiningAbility.class);
    private State state = State.NONE;
    private MiningAbility ability;
    private long deadline;
    private long availableSince;
    private MiningAbility usedAbility;
    private long usedAt;
    private MiningAbility sampledAbility;
    private int sampledSeconds = -1;

    void used(MiningAbility next, long now) {
        usedAt = now;
        usedAbility = next;
        lastReadyMessages.remove(next);
        state = State.COOLDOWN;
        ability = next;
        long duration = durations.getOrDefault(next, 0L);
        deadline = duration > 0 ? now + duration : 0;
    }

    /** Accepts an authoritative chat-ready message once per duplicate window. */
    boolean readyMessage(MiningAbility next, long now) {
        Long previous = lastReadyMessages.put(next, now);
        if (previous != null && now - previous < REMINDER_DEDUP_MS) {
            return false;
        }
        if (usedAbility == next && now > usedAt) {
            durations.put(next, now - usedAt);
        }
        usedAbility = null;
        available(next, now);
        return true;
    }

    void tabAvailable(MiningAbility next, long now) {
        sampledAbility = next;
        sampledSeconds = -1;
        if (usedAbility != next || now - usedAt >= USED_GRACE_MS) {
            available(next, now);
        }
    }

    private void available(MiningAbility next, long now) {
        if (state != State.AVAILABLE || ability != next) {
            availableSince = now;
        }
        state = State.AVAILABLE;
        ability = next;
        deadline = 0;
    }

    /** Returns true when this sample set a new deadline. */
    boolean tabCountdown(MiningAbility next, int seconds, long now) {
        if (next == sampledAbility && seconds == sampledSeconds) {
            return false;
        }
        sampledAbility = next;
        sampledSeconds = seconds;
        Long readyAt = lastReadyMessages.get(next);
        if (readyAt != null && now - readyAt < USED_GRACE_MS) {
            return false;
        }
        state = State.COOLDOWN;
        ability = next;
        deadline = now + seconds * 1000L;
        return true;
    }

    MiningAbility visibleAbility(long now) {
        return state == State.AVAILABLE && now - availableSince > AVAILABLE_HIDE_MS ? null : ability;
    }

    State state() {
        return state;
    }

    int remainingSeconds(long now) {
        return deadline <= 0 ? -1 : (int) Math.ceil(Math.max(0, deadline - now) / 1000.0);
    }

    long learnedDurationMs() {
        return ability == null ? 0 : durations.getOrDefault(ability, 0L);
    }

    /** Clears the display, including the last sampled Tab value. */
    void clearDisplay() {
        state = State.NONE;
        ability = null;
        deadline = 0;
        sampledAbility = null;
        sampledSeconds = -1;
    }

    void reset() {
        clearDisplay();
        durations.clear();
        lastReadyMessages.clear();
        usedAbility = null;
        usedAt = 0;
        availableSince = 0;
    }
}
