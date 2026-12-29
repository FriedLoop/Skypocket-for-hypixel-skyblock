package dev.skypocket.sound;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.sounds.AudioStream;

import javax.sound.sampled.AudioFormat;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;

/** One PCM cursor per playback. No file access or decoding on the sound thread. */
final class PcmAudioStream implements AudioStream {
    static final int MAX_BYTES = 16 * 1024 * 1024;
    private final AudioFormat format;
    private final long fileBytes;
    private final int totalBytes;
    private volatile ByteBuffer pcm;
    private volatile int bytesRead;

    /** Cache owns only this immutable payload. A stream never advances the shared position. */
    static final class Clip {
        private final AudioFormat format;
        private final long fileBytes;
        private final ByteBuffer data;

        private Clip(int rate, int channels, byte[] samples, long fileBytes) {
            this.fileBytes = fileBytes;
            format = new AudioFormat(rate, 16, channels, true, false);
            data = ByteBuffer.allocateDirect(samples.length).put(samples).flip().asReadOnlyBuffer();
        }

        int bytes() { return data.capacity(); }
        PcmAudioStream open() { return new PcmAudioStream(this); }
    }

    private PcmAudioStream(Clip clip) {
        fileBytes = clip.fileBytes;
        totalBytes = clip.bytes();
        format = clip.format;
        pcm = clip.data.duplicate();
    }

    static PcmAudioStream tone() {
        int rate = 22050;
        ByteBuffer data = ByteBuffer.allocate(rate * 2 * 8).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < rate * 8; i++) {
            double t = (double) i / rate;
            double envelope = Math.max(0, Math.min(1, Math.min(t % 1, 0.6 - t % 1) * 100));
            data.putShort((short) (2200 * envelope * Math.sin(2 * Math.PI * 440 * t)));
        }
        return new Clip(rate, 1, data.array(), 0).open();
    }

    static Clip decodeClip(Path file) throws Exception {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Missing or linked MP3");
        long fileBytes = Files.size(file);
        if (fileBytes > MAX_BYTES) throw new IOException("Oversized MP3");
        return decodeStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS), fileBytes);
    }

    static void validate(byte[] source) throws Exception {
        decodeStream(new java.io.ByteArrayInputStream(source), source.length);
    }

    private static Clip decodeStream(InputStream source, long fileBytes) throws Exception {
        try (InputStream in = new BufferedInputStream(source)) {
            // JLayer allocates the declared ID3 size before reading the frames.
            in.mark(10);
            byte[] head = in.readNBytes(10);
            in.reset();
            if (head.length < 10) throw new IOException("Truncated file");
            if (head[0] == 'I' && head[1] == 'D' && head[2] == '3') {
                int size = 0;
                for (int i = 6; i < 10; i++) {
                    if (head[i] < 0) throw new IOException("Invalid ID3 size");
                    size = (size << 7) | head[i];
                }
                if (size + 10 > MAX_BYTES || size + 10 > fileBytes)
                    throw new IOException("Invalid ID3 length");
            }
            Bitstream stream = new Bitstream(in);
            try {
                Decoder decoder = new Decoder();
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] frameBytes = new byte[0];
                int rate = 0, channels = 0;
                for (var frame = stream.readFrame(); frame != null; frame = stream.readFrame()) {
                    if (Thread.currentThread().isInterrupted()) throw new CancellationException();
                    if (frame.layer() != 3) throw new IOException("Expected MPEG Layer III");
                    SampleBuffer samples = (SampleBuffer) decoder.decodeFrame(frame, stream);
                    if (rate == 0) {
                        rate = samples.getSampleFrequency();
                        channels = samples.getChannelCount();
                    }
                    int count = samples.getBufferLength();
                    if (rate != samples.getSampleFrequency() || channels != samples.getChannelCount()
                            || channels < 1 || channels > 2 || rate < 8000 || rate > 48000
                            || count % channels != 0)
                        throw new IOException("Unsupported format");
                    if (data.size() + count * 2 > rate * channels * 60)
                        throw new SoundImportException(SoundImportException.Reason.DURATION);
                    short[] buffer = samples.getBuffer();
                    if (frameBytes.length < count * 2) frameBytes = new byte[count * 2];
                    for (int i = 0; i < count; i++) {
                        frameBytes[i * 2] = (byte) buffer[i];
                        frameBytes[i * 2 + 1] = (byte) (buffer[i] >>> 8);
                    }
                    data.write(frameBytes, 0, count * 2);
                    stream.closeFrame();
                }
                if (data.size() == 0) throw new IOException("No MP3 frames");
                return new Clip(rate, channels, data.toByteArray(), fileBytes);
            } finally {
                stream.close();
            }
        }
    }

    @Override public AudioFormat getFormat() { return format; }

    @Override public ByteBuffer read(int size) throws IOException {
        ByteBuffer data = pcm;
        if (data == null || !data.hasRemaining()) return null;
        int n = Math.min(size, data.remaining());
        n -= n % format.getFrameSize();
        if (n <= 0) throw new IOException("Request smaller than a sample frame");
        ByteBuffer block = data.slice(data.position(), n).order(ByteOrder.LITTLE_ENDIAN);
        data.position(data.position() + n);
        bytesRead += n;
        return block;
    }

    @Override public void close() { pcm = null; }

    String status(boolean active, boolean rejected) {
        boolean closed = pcm == null;
        int read = bytesRead;
        String state;
        if (rejected) state = "NOT_STARTED";
        else if (closed) state = read == totalBytes ? "FINISHED" : "CLOSED";
        else if (read == 0) state = "BUFFERING";
        else state = active ? "ACTIVE" : "INACTIVE";
        return state + " / " + (int) format.getSampleRate() + " Hz / 16 bit / "
                + format.getChannels() + " ch"
                + (fileBytes == 0 ? "" : " / MP3=" + fileBytes + " B")
                + " / PCM read=" + read + "/" + totalBytes + " B / closed=" + closed;
    }
}
