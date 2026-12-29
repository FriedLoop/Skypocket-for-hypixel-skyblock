package dev.skypocket.sound;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PcmAudioStreamTest {
    @TempDir Path dir;

    @Test void eventSelectsFabricStreamingPath() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/skypocket/sounds.json")) {
            assertNotNull(in);
            var event = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("custom_stream").getAsJsonArray("sounds");
            assertEquals(1, event.size());
            var entry = event.get(0).getAsJsonObject();
            assertTrue(entry.get("stream").getAsBoolean());
            assertEquals("fabric-sound-api-v1:empty", entry.get("name").getAsString());
        }
    }

    @Test void streamsEightSecondsWithPartialLastBlockAndStableEof() throws Exception {
        try (var stream = PcmAudioStream.tone()) {
            int total = 0;
            ByteBuffer block;
            while ((block = stream.read(4097)) != null) {
                assertTrue(block.isDirect());
                assertEquals(0, block.position());
                assertEquals(0, block.remaining() % 2);
                assertTrue(block.remaining() > 0 && block.remaining() <= 4096);
                total += block.remaining();
                assertTrue(total <= 22050 * 2 * 8);
            }
            assertEquals(22050 * 2 * 8, total);
            assertNull(stream.read(4096));
        }
    }

    @Test void independentCursorsAndIdempotentClose() throws Exception {
        try (var a = PcmAudioStream.tone(); var b = PcmAudioStream.tone()) {
            assertThrows(IOException.class, () -> a.read(1));
            var first = a.read(2048);
            a.read(2048);
            a.close();
            a.close();
            assertNull(a.read(2048));
            assertEquals(first, b.read(2048));
        }
    }

    @Test void prefetchIsNotPlaybackCompletion() throws Exception {
        var tone = PcmAudioStream.tone();
        assertTrue(tone.status(true, false).startsWith("BUFFERING"));
        assertTrue(tone.status(true, false).contains("PCM read=0/352800 B"));
        assertFalse(tone.status(true, false).contains("MP3="));
        tone.read(44100);
        assertTrue(tone.status(true, false).contains("PCM read=44100/352800 B"));
        tone.read(352800);
        assertTrue(tone.status(true, false).startsWith("ACTIVE"));
        tone.close();
        assertTrue(tone.status(false, false).startsWith("FINISHED"));
        assertTrue(tone.status(false, false).contains("352800/352800 B / closed=true"));
    }

    @Test void abortedStreamDoesNotReportSuccess() throws Exception {
        var tone = PcmAudioStream.tone();
        tone.read(44100);
        tone.close();
        assertTrue(tone.status(false, false).startsWith("CLOSED"));
        assertTrue(tone.status(false, true).startsWith("NOT_STARTED"));
    }

    // Original 0.18 s sine test signals, 44100 Hz, 96 kbit/s, mono 440 Hz / stereo 660 Hz.
    @Test void decodesMono() throws Exception { verifyClip(1, 440); }
    @Test void decodesStereo() throws Exception { verifyClip(2, 660); }

    private void verifyClip(int channels, int hz) throws Exception {
        Path file = dir.resolve("测试.mp3");
        try (var in = getClass().getResourceAsStream("/sound/test" + channels + ".mp3")) {
            assertNotNull(in);
            Files.copy(in, file);
        }
        try (var clip = PcmAudioStream.decodeClip(file).open()) {
            var format = clip.getFormat();
            assertEquals(44100f, format.getSampleRate());
            assertEquals(16, format.getSampleSizeInBits());
            assertEquals(channels, format.getChannels());
            assertFalse(format.isBigEndian());
            var data = clip.read(100000).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            String status = clip.status(true, false);
            assertTrue(status.contains("MP3=" + Files.size(file) + " B"));
            int pcmSize = data.remaining() * 2;
            assertTrue(status.contains("PCM read=" + pcmSize + "/" + pcmSize + " B"));
            assertNull(clip.read(4096));
            for (int c = 0; c < channels; c++) {
                int crossings = 0;
                for (int i = 2205; i < 6615; i++) {
                    if (data.get(i * channels + c) <= 0 && data.get((i + 1) * channels + c) > 0)
                        crossings++;
                }
                assertEquals(hz / 10.0, crossings, 1.0);
            }
        }
    }

    @Test void rejectsMissingAndCorruptFiles() throws Exception {
        Path file = dir.resolve("probe.mp3");
        assertThrows(IOException.class, () -> PcmAudioStream.decodeClip(file));
        Files.write(file, new byte[128]);
        assertThrows(IOException.class, () -> PcmAudioStream.decodeClip(file));
        Files.write(file, new byte[]{'I','D','3',4,0,0,127,127,127,127});
        assertThrows(IOException.class, () -> PcmAudioStream.decodeClip(file));
    }

    @Test void rejectsOverlongDecodedData() throws Exception {
        Path file = dir.resolve("long.mp3");
        try (var in = getClass().getResourceAsStream("/sound/test1.mp3");
             var out = Files.newOutputStream(file)) {
            assertNotNull(in);
            byte[] bytes = in.readAllBytes();
            int offset = 0;
            while (offset < bytes.length - 1 && !(bytes[offset] == -1 && (bytes[offset + 1] & 0xe0) == 0xe0))
                offset++;
            for (int i = 0; i < 180; i++) out.write(bytes, offset, bytes.length - offset);
        }
        var failure = assertThrows(SoundImportException.class, () -> PcmAudioStream.decodeClip(file));
        assertEquals(SoundImportException.Reason.DURATION, failure.reason);
    }
}
