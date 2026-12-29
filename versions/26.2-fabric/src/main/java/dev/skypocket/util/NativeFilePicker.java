package dev.skypocket.util;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

//#if MC>=260300
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
//#else
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
//#endif

/** Call on the client thread. A null path is cancellation, an exceptional future is a picker failure. */
public final class NativeFilePicker {
    private NativeFilePicker() {}

    public static CompletableFuture<Path> openMp3(long window, String title, Executor worker) {
        try {
//#if MC>=260300
            return Sdl.open(window);
//#else
            return CompletableFuture.supplyAsync(() -> {
                try (var stack = MemoryStack.stackPush()) {
                    String selected = TinyFileDialogs.tinyfd_openFileDialog(title, null,
                            stack.pointers(stack.UTF8("*.mp3"), stack.UTF8("*.MP3")), "MP3", false);
                    return selected == null || selected.isEmpty() ? null : Path.of(selected);
                }
            }, worker);
//#endif
        } catch (RuntimeException | LinkageError failure) {
            return CompletableFuture.failedFuture(failure);
        }
    }

//#if MC>=260300
    // SDL can call back on another thread after the screen closes. Keep one process-lifetime
    // callback and stable filter storage, never a stack pointer or one native allocation per click.
    private static final class Sdl {
        private static final AtomicReference<CompletableFuture<Path>> PENDING = new AtomicReference<>();
        private static final ByteBuffer NAME = utf8("MP3");
        private static final ByteBuffer PATTERN = utf8("mp3;MP3");
        private static final SDL_DialogFileFilter.Buffer FILTERS = SDL_DialogFileFilter.create(1);
        private static final SDL_DialogFileCallback CALLBACK = SDL_DialogFileCallback.create(Sdl::selected);

        static {
            FILTERS.get(0).name(NAME).pattern(PATTERN);
        }

        private static ByteBuffer utf8(String text) {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            return ByteBuffer.allocateDirect(bytes.length + 1).put(bytes).put((byte) 0).flip();
        }

        static CompletableFuture<Path> open(long window) {
            var result = new CompletableFuture<Path>();
            if (!PENDING.compareAndSet(null, result))
                return CompletableFuture.failedFuture(new IllegalStateException("Dialog already open"));
            try {
                SDLDialog.SDL_ShowOpenFileDialog(CALLBACK, 0L, window, FILTERS, (CharSequence) null, false);
            } catch (RuntimeException | LinkageError failure) {
                PENDING.compareAndSet(result, null);
                result.completeExceptionally(failure);
            }
            return result;
        }

        private static void selected(long userdata, long files, int filter) {
            var result = PENDING.getAndSet(null);
            if (result == null) return;
            try {
                if (files == 0L) {
                    result.completeExceptionally(new IOException(SDLError.SDL_GetError()));
                    return;
                }
                long first = MemoryUtil.memGetAddress(files);
                // SDL owns the list and strings only until this callback returns.
                result.complete(first == 0L ? null : Path.of(MemoryUtil.memUTF8(first)));
            } catch (RuntimeException | LinkageError failure) {
                result.completeExceptionally(failure);
            }
        }
    }
//#endif
}
