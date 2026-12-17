package dev.skypocket.skyblock.mining;

import java.util.EnumMap;
import java.util.Map;

/** Owns ready notifications independently of Tab polling and cooldown state. */
final class MiningAbilityReminder {
    private static final long ARRIVAL_MS = 10000;
    private static final long PENDING_MS = 3000;
    private static final long VISIBLE_MS = 3000;
    private static final long DEDUP_MS = 5000;

    private final Map<MiningAbility, Long> lastAlert = new EnumMap<>(MiningAbility.class);
    private boolean confirmedSkyBlock;
    private long arrivalUntil;
    private MiningAbility pending;
    private long pendingUntil;
    private MiningAbility visible;
    private long visibleUntil;

    /** Repeated world and join callbacks can describe the same transfer. */
    void beginArrival(long now) {
        if (now >= arrivalUntil) {
            clearNotifications();
        }
        arrivalUntil = now + ARRIVAL_MS;
    }

    void resetConnection() {
        confirmedSkyBlock = false;
        arrivalUntil = 0;
        clearNotifications();
    }

    void clearNotifications() {
        lastAlert.clear();
        pending = null;
        visible = null;
        visibleUntil = 0;
    }

    /** Releases a pending server message only once the environment is confirmed. */
    MiningAbility observe(boolean skyBlock, boolean allowed, boolean awaitingArea, boolean outside, long now) {
        if (skyBlock) confirmedSkyBlock = true;
        if (skyBlock && !awaitingArea) arrivalUntil = 0;
        if (pending != null && now >= pendingUntil) pending = null;
        if (allowed) {
            MiningAbility queued = pending;
            pending = null;
            return queued == null ? null : show(queued, now);
        }
        if (outside || now >= arrivalUntil) resetConnection();
        return null;
    }

    MiningAbility ready(MiningAbility ability, MiningAbilityEvents.Source source, boolean allowed, long now) {
        if (allowed) return show(ability, now);
        if (now >= arrivalUntil || source != MiningAbilityEvents.Source.SYSTEM) return null;
        if (confirmedSkyBlock) return show(ability, now);
        if (pending != ability) {
            pending = ability;
            pendingUntil = now + PENDING_MS;
        }
        return null;
    }

    void used(MiningAbility ability) {
        lastAlert.remove(ability);
    }

    private MiningAbility show(MiningAbility ability, long now) {
        Long previous = lastAlert.get(ability);
        if (previous != null && now - previous < DEDUP_MS) return null;
        lastAlert.put(ability, now);
        visible = ability;
        visibleUntil = now + VISIBLE_MS;
        return ability;
    }

    MiningAbility visibleAbility(long now) {
        return now < visibleUntil ? visible : null;
    }

    long remainingMs(long now) {
        return visibleUntil - now;
    }
}
