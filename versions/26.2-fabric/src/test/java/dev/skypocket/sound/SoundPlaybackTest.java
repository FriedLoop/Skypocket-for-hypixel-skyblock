package dev.skypocket.sound;

import dev.skypocket.config.feature.MentionAlertConfig;
import dev.skypocket.config.feature.MiningAbilityReminderConfig;
import dev.skypocket.config.feature.MiningBreakPredictConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class SoundPlaybackTest {
    @Test void builtinsUseEventPlaybackAndNeverEnterFileWarmup() {
        var cfg = new dev.skypocket.config.ModConfig();
        for (var id : BuiltinSounds.LABELS.keySet()) {
            assertEquals(id, SoundRequest.parse(id, .5f, 1).event().toString());
            assertFalse(SoundRequest.isFileName(id));
            cfg.mentionAlertBlock.mentionAlertSound = id;
            assertTrue(SoundRequest.configuredFiles(cfg).isEmpty());
        }
    }

    @Test void routesExplicitEventsAndSafeLocalFiles() {
        assertEquals("minecraft", SoundRequest.parse(SoundManager.DEFAULT_SOUND, 1, 1).event().getNamespace());
        assertEquals("othermod", SoundRequest.parse("othermod:alerts/bell", 1, 1).event().getNamespace());
        var request = SoundRequest.parse("提示 1.MP3", 1.5f, 0.8f);
        assertNull(request.event());
        assertEquals("提示 1.MP3", request.id());
        assertEquals(1.5f, request.volume());
        assertEquals(0.8f, request.pitch());
    }

    @Test void rejectsInternalAndMalformedSelections() {
        for (String id : List.of("", "ding", "minecraft:", ":bad", "minecraft:Bad id", "x:y:z",
                "bad.ogg", ".mp3", "../a.mp3", "a/b.mp3", "NUL.mp3", "C:\\a.mp3", SoundRequest.INTERNAL))
            assertNull(SoundRequest.parse(id, 1, 1), id);
        assertNull(SoundRequest.parse(null, 1, 1));
    }

    @Test void silenceAndInvalidFloatsNeverReachMinecraftOrDisk() {
        for (String id : List.of(SoundManager.DEFAULT_SOUND, "missing.mp3")) {
            for (float volume : new float[]{-1, 0, Float.NaN, Float.POSITIVE_INFINITY})
                assertFalse(SoundManager.playTracked(id, volume, 1).isActive());
            assertFalse(SoundManager.playTracked(id, 1, Float.NaN).isActive());
            assertEquals(2f, SoundRequest.parse(id, 3, 5).volume());
            assertEquals(2f, SoundRequest.parse(id, 3, 5).pitch());
            assertEquals(0.5f, SoundRequest.parse(id, 1, -1).pitch());
        }
    }

    @Test void legacyDingMigratesButMissingFilesKeepTheirNames() {
        var chat = new MentionAlertConfig();
        chat.mentionAlertSound = "ding";
        chat.sanitize();
        assertEquals(SoundManager.DEFAULT_SOUND, chat.mentionAlertSound);
        var skill = new MiningAbilityReminderConfig();
        var mining = new MiningBreakPredictConfig();
        chat.mentionAlertSound = skill.miningAbilityReminderSound = mining.miningBreakSound = "missing.mp3";
        chat.sanitize();
        skill.sanitize();
        mining.sanitize();
        assertEquals("missing.mp3", chat.mentionAlertSound);
        assertEquals("missing.mp3", skill.miningAbilityReminderSound);
        assertEquals("missing.mp3", mining.miningBreakSound);
    }

    @Test void cancelAndReloadRejectLateCallbacksEvenIfTaskAlreadyCompleted() {
        var playback = new SoundPlayback("PENDING");
        playback.pending(CompletableFuture.completedFuture(null));
        assertTrue(playback.accept(2, 2));
        assertFalse(playback.accept(2, 3));
        playback.stop();
        playback.stop();
        assertFalse(playback.isActive());
        assertFalse(playback.accept(2, 2));
    }

    @Test void previewCannotDisplaceAlertsButAlertCanReplacePreview() {
        var streams = new ArrayList<SoundPlayback>();
        var alert = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        alert.pending(new CompletableFuture<>());
        var preview = SoundPlayback.reserve(streams, PlaybackPurpose.PREVIEW);
        preview.pending(new CompletableFuture<>());
        var next = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        next.pending(new CompletableFuture<>());
        assertFalse(preview.isActive());
        assertNull(SoundPlayback.reserve(streams, PlaybackPurpose.PREVIEW));
        assertEquals(List.of(alert, next), streams);
    }

    @Test void thirdStreamOnlyReplacesOldestOwnedRequest() {
        var streams = new ArrayList<SoundPlayback>();
        var first = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        var job = new CompletableFuture<Void>();
        first.pending(job);
        var second = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        second.pending(new CompletableFuture<>());
        var third = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        third.pending(new CompletableFuture<>());
        assertTrue(job.isCancelled());
        assertEquals(List.of(second, third), streams);
        assertTrue(second.isActive());
        third.failed("NOT_STARTED");
        var fourth = SoundPlayback.reserve(streams, PlaybackPurpose.ALERT);
        assertEquals(List.of(second, fourth), streams);
        assertTrue(second.isActive());
    }
}
