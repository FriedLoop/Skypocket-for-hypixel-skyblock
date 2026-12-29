package dev.skypocket.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** One client-thread handle, including the interval before the PCM is ready. */
final class SoundPlayback implements ClickGuiFeedback.Track {
    @Override public String state() { return state; }
    private Future<?> pending;
    private SoundInstance instance;
    private String state;
    private boolean cancelled;
    private PlaybackPurpose purpose;
    private SoundRequest alert;
    private long submittedAt;
    private long startedAt;

    @Override public long startedAt() { return startedAt; }

    boolean duplicate(SoundRequest request, long now) {
        return request.equals(alert) && now - submittedAt < TimeUnit.MILLISECONDS.toNanos(50) && isActive();
    }

    void markAlert(SoundRequest request, long now) {
        alert = request;
        submittedAt = now;
    }

    SoundPlayback(String state) {
        this.state = state;
    }

    // Evict the oldest handle in the lowest priority class. UI feedback never steals a slot.
    static SoundPlayback reserve(List<SoundPlayback> streams, PlaybackPurpose purpose) {
        streams.removeIf(handle -> !handle.isActive());
        if (streams.size() >= 2) {
            SoundPlayback victim = streams.getFirst();
            for (SoundPlayback candidate : streams) {
                if (candidate.purpose.compareTo(victim.purpose) < 0) victim = candidate;
            }
            if (purpose.automatic() || purpose.compareTo(victim.purpose) < 0) return null;
            streams.remove(victim);
            victim.stop();
        }
        var handle = new SoundPlayback("PENDING");
        handle.purpose = purpose;
        streams.add(handle);
        return handle;
    }

    void pending(Future<?> job) {
        pending = job;
    }

    boolean accept(int submittedEpoch, int currentEpoch) {
        return !cancelled && submittedEpoch == currentEpoch;
    }

    void failed(String reason) {
        pending = null;
        state = reason;
    }

    void start(SoundInstance sound) {
        pending = null;
        if (cancelled) {
            if (sound instanceof CustomSoundInstance custom) custom.discard();
            return;
        }
        SoundEngine.PlayResult result;
        try {
            result = Minecraft.getInstance().getSoundManager().play(sound);
        } catch (RuntimeException failure) {
            if (sound instanceof CustomSoundInstance custom) custom.discard();
            failed("NOT_STARTED");
            dev.skypocket.SkyPocketLog.of("sound").warn("Sound engine rejected playback", failure);
            return;
        }
        if (result == null || result == SoundEngine.PlayResult.NOT_STARTED) {
            if (sound instanceof CustomSoundInstance custom) custom.discard();
            state = "NOT_STARTED";
            return;
        }
        state = result.name();
        startedAt = System.nanoTime();
        instance = sound;
    }

    public boolean isActive() {
        return pending != null || (instance != null
                && Minecraft.getInstance().getSoundManager().isActive(instance));
    }

    public void stop() {
        if (cancelled) return;
        cancelled = true;
        if (pending != null) {
            pending.cancel(true);
            pending = null;
        }
        if (instance != null) {
            if (instance instanceof CustomSoundInstance custom) custom.discard();
            Minecraft.getInstance().getSoundManager().stop(instance);
            instance = null;
        }
        state = "STOPPED";
    }

    String status() {
        if (instance == null) return state;
        boolean active = isActive();
        String detail = instance instanceof CustomSoundInstance custom
                ? custom.status(active, false) : "native";
        return detail + " / active=" + active + " / play=" + state;
    }
}
