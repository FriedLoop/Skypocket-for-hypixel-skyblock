package dev.skypocket.sound;

import dev.skypocket.SkyPocketLog;
import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.SoundDefaults;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.ClientSession;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.server.packs.PackType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Client-thread UI playback. Only file decoding is dispatched to workers. */
public final class SoundManager {
    public static final String DEFAULT_SOUND = SoundDefaults.EXPERIENCE_ORB;
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("sound");
    private static final SoundReload RELOAD = new SoundReload(SoundManager::reload);
    private static final ThreadPoolExecutor DECODER = new ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), Thread.ofPlatform().daemon().name("skypocket-mp3-", 1).factory());
    private static final PcmCache CACHE = new PcmCache(DECODER);
    private static final ClickGuiFeedback FEEDBACK = new ClickGuiFeedback(System::nanoTime,
            () -> SoundPreview.INSTANCE.active() || SoundPreview.gameMuted(),
            SoundManager::submit);
    private static final SoundWarmup WARMUP = new SoundWarmup(
            name -> CACHE.warm(CustomSoundLibrary.soundDir().resolve(name)));
    private static long revision = -1;
    private static long expired, suppressed;

    private static final List<SoundPlayback> EVENTS = new ArrayList<>();
    private static final List<SoundPlayback> STREAMS = new ArrayList<>();

    private SoundManager() {}

    public static void init() {
        CustomSoundLibrary.init();
        DECODER.allowCoreThreadTimeOut(true);
        ClientSession.registerLevelScoped(SoundManager::clear);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            SoundPreview.INSTANCE.tick();
            FEEDBACK.tick(ConfigManager.get().clickGuiSounds);
            if (revision != ConfigManager.revision()) warm(false);
            if (WARMUP.remaining() > 0 || WARMUP.reporting())
                WARMUP.tick(!DECODER.getQueue().isEmpty() || DECODER.getActiveCount() >= DECODER.getCorePoolSize());
            if (!EVENTS.isEmpty()) EVENTS.removeIf(handle -> !handle.isActive());
            if (!STREAMS.isEmpty()) STREAMS.removeIf(handle -> !handle.isActive());
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            clear();
            CACHE.reset(true);
            DECODER.shutdownNow();
            CustomSoundLibrary.shutdown();
        });
        ResourceLoader loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        Identifier id = Identifier.fromNamespaceAndPath("skypocket", "sound_playback");
        loader.registerReloadListener(id, RELOAD);
        loader.addListenerOrdering(ResourceReloaderKeys.Client.SOUNDS, id);
    }

    private static void clear() {
        FEEDBACK.stop();
        FEEDBACK.retry();
        SoundPreview.INSTANCE.clear();
        SoundImport.cancelActive();
        EVENTS.forEach(SoundPlayback::stop);
        STREAMS.forEach(SoundPlayback::stop);
        EVENTS.clear();
        STREAMS.clear();
        if (WARMUP.remaining() > 0) revision = -1;
        WARMUP.clear();
        CACHE.reset(false);
        DECODER.purge();
        SoundProbe.clear();
    }

    private static void reload() {
        SoundCatalog.INSTANCE.invalidateEvents();
        clear();
        warm(true);
    }

    private static void warm(boolean force) {
        force |= revision == -1;
        revision = ConfigManager.revision();
        WARMUP.update(SoundRequest.configuredFiles(ConfigManager.get()), force);
    }

    static void pruneChanged(Path directory) {
        CACHE.pruneChanged(directory);
    }

    public static void opened(Object owner) {
        FEEDBACK.open(owner, ConfigManager.get().clickGuiSounds);
    }

    public static void clicked(Object owner) {
        FEEDBACK.click(owner, ConfigManager.get().clickGuiSounds);
    }

    public static boolean sliderChanged(Object owner) {
        return FEEDBACK.slider(owner, ConfigManager.get().clickGuiSounds);
    }

    public static boolean previewActive() { return SoundPreview.INSTANCE.active(); }

    public static void closeFeedback(Object owner) { FEEDBACK.stop(owner); }

    static void retryFeedback() { FEEDBACK.retry(); }

    static void invalidate(Path file) {
        CACHE.invalidate(file);
    }

    static int warmConfigured() {
        warm(true);
        int count = WARMUP.configuredCount();
        if (count > 0) WARMUP.observe(SoundProbe::warmed);
        return count;
    }

    static PcmCache.Reset flush() {
        // A pending revision must not immediately repopulate a manually cleared cache.
        if (revision != ConfigManager.revision()) warm(false);
        WARMUP.clear();
        var removed = CACHE.reset(true);
        DECODER.purge();
        return removed;
    }

    static String cacheStatus() {
        var stats = CACHE.stats();
        return "PCM=" + stats.bytes() + "/" + PcmCache.MAX_BYTES + " B · entries=" + stats.entries()
                + "/" + PcmCache.MAX_ENTRIES + " · pending=" + stats.pending() + " warm=" + WARMUP.remaining()
                + "\n"
                + "decodes=" + stats.decodes() + " hits=" + stats.hits() + " joined=" + stats.joined()
                + " evictions=" + stats.evictions() + " failed=" + stats.failed() + " rejected=" + stats.rejected()
                + " expired=" + expired + " suppressed=" + suppressed;
    }

    static int reloads() { return RELOAD.completed(); }

    static List<String> listEvents() {
        var manager = Minecraft.getInstance().getSoundManager();
        List<String> ids = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.SOUND_EVENT.keySet()) {
            if (!SoundRequest.INTERNAL.equals(id.toString()) && !BuiltinSounds.LABELS.containsKey(id.toString())
                    && manager.getSoundEvent(id) != null) ids.add(id.toString());
        }
        // Client-only resource events need no synchronized registry entries.
        for (String id : BuiltinSounds.LABELS.keySet()) {
            if (manager.getSoundEvent(Identifier.parse(id)) != null) ids.add(id);
        }
        ids.sort(null);
        return ids;
    }

    public static void play(AlertSoundConfig audio) {
        play(audio.sound, audio.volume, audio.pitch);
    }

    /** Preserve configured gain up to 2. Minecraft clamps after the resource multiplier. */
    public static void play(String id, float volume, float pitch) {
        submit(id, volume, pitch, PlaybackPurpose.ALERT);
    }

    /** A stoppable preview cannot displace module alerts when both stream slots are occupied. */
    static SoundPlayback playTracked(String id, float volume, float pitch) {
        FEEDBACK.stop();
        return submit(id, volume, pitch, PlaybackPurpose.PREVIEW);
    }

    private static SoundPlayback submit(String id, float volume, float pitch, PlaybackPurpose purpose) {
        SoundRequest request = SoundRequest.parse(id, volume, pitch);
        if (request == null) return new SoundPlayback(volume <= 0 ? "MUTED" : "INVALID");
        if (request.event() == null) {
            long now = System.nanoTime();
            if (purpose == PlaybackPurpose.ALERT) {
                for (var active : STREAMS) {
                    if (active.duplicate(request, now)) {
                        suppressed++;
                        return new SoundPlayback("SUPPRESSED");
                    }
                }
            }
            var handle = decode(CustomSoundLibrary.soundDir().resolve(request.id()),
                    request.volume(), request.pitch(), false, purpose);
            if (purpose == PlaybackPurpose.ALERT) handle.markAlert(request, now);
            return handle;
        }

        var manager = Minecraft.getInstance().getSoundManager();
        var event = BuiltinSounds.LABELS.containsKey(request.id())
                ? SoundEvent.createVariableRangeEvent(request.event())
                : BuiltInRegistries.SOUND_EVENT.get(request.event()).map(holder -> holder.value()).orElse(null);
        if (event == null || manager.getSoundEvent(request.event()) == null)
            return new SoundPlayback("UNAVAILABLE");
        var handle = new SoundPlayback("READY");
        handle.start(request.volume() > 1f
                ? new BoostedUiSound(event, request.pitch(), request.volume())
                : SimpleSoundInstance.forUI(event, request.pitch(), request.volume()));
        if (handle.isActive()) EVENTS.add(handle);
        return handle;
    }

    static SoundPlayback tone(float volume, float pitch) {
        SoundPlayback handle = SoundPlayback.reserve(STREAMS, PlaybackPurpose.PREVIEW);
        if (handle == null) return new SoundPlayback("BUSY");
        handle.start(new CustomSoundInstance(PcmAudioStream.tone(), volume, pitch));
        return handle;
    }

    static SoundPlayback decode(Path file, float volume, float pitch, boolean delay, PlaybackPurpose purpose) {
        // Leave space for real alerts. A busy interaction is dropped, never retried later.
        if (purpose.automatic() && !DECODER.getQueue().isEmpty())
            return new SoundPlayback("BUSY");
        Minecraft mc = Minecraft.getInstance();
        SoundPlayback handle = SoundPlayback.reserve(STREAMS, purpose);
        if (handle == null) return new SoundPlayback("BUSY");
        int epoch = RELOAD.epoch();
        if (!delay) {
            prepare(file, volume, pitch, purpose, handle, epoch, mc);
            return handle;
        }
        // The probe delay must not occupy a decoder or count against the playback deadline.
        handle.pending(CompletableFuture.runAsync(() -> {
            if (handle.accept(epoch, RELOAD.epoch()))
                prepare(file, volume, pitch, purpose, handle, epoch, mc);
        }, CompletableFuture.delayedExecutor(8, TimeUnit.SECONDS, mc)));
        return handle;
    }

    private static void prepare(Path file, float volume, float pitch, PlaybackPurpose purpose,
                                SoundPlayback handle, int epoch, Minecraft mc) {
        long start = System.nanoTime();
        var ready = CACHE.open(file);
        handle.pending(ready);
        ready.whenComplete((audio, error) -> mc.execute(() -> {
            if (!handle.accept(epoch, RELOAD.epoch())) {
                if (audio != null) audio.close();
                return;
            }
            if (error != null) {
                Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                if (cause instanceof CancellationException) handle.failed("CANCELLED");
                else if (cause instanceof RejectedExecutionException) handle.failed("BUSY");
                else {
                    handle.failed("FAILED · " + cause.getMessage());
                    LOGGER.warn("Cannot decode {}: {}", file.getFileName(), cause.toString());
                }
                return;
            }
            if (purpose.expired(System.nanoTime() - start)) {
                expired++;
                audio.close();
                handle.failed("EXPIRED");
                return;
            }
            if (purpose.automatic()) {
                var cfg = ConfigManager.get().clickGuiSounds;
                var cue = purpose.cue(cfg);
                if (!cfg.enabled || !cue.enabled || cfg.volume <= 0 || SoundPreview.INSTANCE.active()
                        || SoundPreview.gameMuted() || !file.getFileName().toString().equals(cue.sound)) {
                    audio.close();
                    handle.failed("CANCELLED");
                    return;
                }
            }
            handle.start(new CustomSoundInstance(audio, volume, pitch));
        }));
    }
}
