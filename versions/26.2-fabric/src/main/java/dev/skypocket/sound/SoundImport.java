package dev.skypocket.sound;

import dev.skypocket.SkyPocketLog;
import dev.skypocket.i18n.Localization;
import dev.skypocket.sound.SoundImportException.Reason;
import dev.skypocket.util.NativeFilePicker;
import dev.skypocket.util.FileName;
import java.nio.file.Files;
import java.io.IOException;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A one-shot client-thread transaction. Cancellation detaches the view, never a committed file. */
public final class SoundImport {
    public enum Choice { KEEP_BOTH, REPLACE }
    public enum Status { CANCELLED, CONFLICT, IMPORTED, REPLACED, EXISTING, DELETED, ERROR, PICKER_ERROR }
    public record Result(Status status, String name, String errorKey) {}

    private static SoundImport active;
    private final Path directory;
    private final Executor client, worker;
    private final BooleanSupplier valid;
    private final Runnable rescan;
    private final Consumer<Path> invalidate;
    private Consumer<Result> listener;
    private SoundFileImport conflict;
    private Work deletion;
    private volatile boolean cancelled;

    SoundImport(Path directory, Executor client, Executor worker, BooleanSupplier valid,
                Runnable rescan, Consumer<Path> invalidate, Consumer<Result> listener) {
        this.directory = directory;
        this.client = client;
        this.worker = worker;
        this.valid = valid;
        this.rescan = rescan;
        this.invalidate = invalidate;
        this.listener = listener;
    }

    private static SoundImport create(Consumer<Result> callback) {
        var mc = Minecraft.getInstance();
        var owner = mc.gui.screen();
        var worker = CustomSoundLibrary.IMPORT;
        return new SoundImport(CustomSoundLibrary.soundDir(), mc::schedule, worker,
                () -> !worker.isShutdown() && mc.gui.screen() == owner,
                SoundCatalog.INSTANCE::imported, SoundManager::invalidate, callback);
    }

    public static SoundImport start(Consumer<Result> callback) {
        var job = create(callback);
        job.pick(() -> NativeFilePicker.openMp3(Minecraft.getInstance().getWindow().handle(),
                Localization.tr("选择音频文件"), job.worker));
        return job;
    }

    public static SoundImport requestDelete(String name, Consumer<Result> callback) {
        var job = create(callback);
        job.prepareDelete(name);
        return job;
    }

    public static void openFolder() {
        Path dir = CustomSoundLibrary.soundDir();
        try {
            Files.createDirectories(dir);
            if (Files.isSymbolicLink(dir)) throw new IOException("Linked sound directory");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
//#if MC>=260300
        com.mojang.blaze3d.Blaze3D.openPath(dir);
//#else
        net.minecraft.util.Util.getPlatform().openPath(dir);
//#endif
    }

    private boolean acquire() {
        if (active != null) {
            finish(new Result(Status.ERROR, "", Reason.BUSY.key));
            return false;
        }
        active = this;
        return true;
    }

    void prepareDelete(String name) {
        if (!acquire()) return;
        submit(() -> {
            Path path = FileName.resolve(directory, name, "");
            if (path == null || !SoundRequest.isFileName(name)) throw new SoundImportException(Reason.NAME);
            var stamp = checkedStamp(path);
            client.execute(() -> {
                if (cancelled || !valid.getAsBoolean()) {
                    finish(null);
                    return;
                }
                deletion = () -> {
                    if (!stamp.equals(checkedStamp(path))) throw new SoundImportException(Reason.DELETE_CHANGED);
                    if (cancelled || Thread.currentThread().isInterrupted()) {
                        client.execute(() -> finish(null));
                        return;
                    }
                    try {
                        Files.delete(path);
                    } catch (IOException | SecurityException error) {
                        throw new SoundImportException(Reason.DELETE, error);
                    }
                    invalidate.accept(path);
                    client.execute(() -> {
                        rescan.run();
                        finish(new Result(Status.DELETED, name, ""));
                    });
                };
                listener.accept(new Result(Status.CONFLICT, name, ""));
            });
        });
    }

    private PcmCache.Stamp checkedStamp(Path path) throws SoundImportException {
        try {
            if (Files.isSymbolicLink(directory)) throw new IOException("Linked directory");
            return PcmCache.Stamp.read(path);
        } catch (IOException | SecurityException error) {
            throw new SoundImportException(Reason.DELETE_CHANGED, error);
        }
    }

    public void confirmDelete() {
        if (deletion == null || cancelled) return;
        Work action = deletion;
        deletion = null;
        if (valid.getAsBoolean()) submit(action);
        else finish(null);
    }

    void pick(Supplier<CompletableFuture<Path>> dialog) {
        if (!acquire()) return;
        CompletableFuture<Path> future;
        try {
            future = dialog.get();
        } catch (RuntimeException | LinkageError error) {
            future = CompletableFuture.failedFuture(error);
        }
        future.whenCompleteAsync((path, error) -> {
            if (cancelled || !valid.getAsBoolean()) finish(null);
            else if (error != null) fail(new SoundImportException(Reason.PICKER, error));
            else if (path == null) finish(new Result(Status.CANCELLED, "", ""));
            else submit(() -> {
                var file = SoundFileImport.prepare(directory, path);
                if (file.conflict()) {
                    client.execute(() -> {
                        if (cancelled || !valid.getAsBoolean()) finish(null);
                        else {
                            conflict = file;
                            listener.accept(new Result(Status.CONFLICT, file.name(), ""));
                        }
                    });
                } else commit(file, null);
            });
        }, client);
    }

    public void resolve(Choice choice) {
        if (conflict == null || cancelled) return;
        var file = conflict;
        conflict = null;
        if (!valid.getAsBoolean()) finish(null);
        else submit(() -> commit(file, choice));
    }

    public void cancel() {
        cancelled = true;
        listener = null;
        if (conflict != null || deletion != null) finish(null);
    }

    static void cancelActive() {
        if (active != null) {
            var job = active;
            var callback = job.listener;
            job.cancel();
            if (callback != null) callback.accept(new Result(Status.CANCELLED, "", ""));
        }
    }

    private void commit(SoundFileImport file, Choice choice) throws SoundImportException {
        Path path = file.commit(choice, () -> !cancelled);
        if (path != null && !file.sameFile()) invalidate.accept(path);
        client.execute(() -> {
            if (path == null) {
                finish(null);
                return;
            }
            rescan.run();
            Status status = file.sameFile() ? Status.EXISTING
                    : choice == Choice.REPLACE ? Status.REPLACED : Status.IMPORTED;
            finish(new Result(status, path.getFileName().toString(), ""));
        });
    }

    private interface Work { void run() throws SoundImportException; }

    private void submit(Work work) {
        try {
            worker.execute(() -> {
                try {
                    if (cancelled) client.execute(() -> finish(null));
                    else work.run();
                } catch (SoundImportException failure) {
                    client.execute(() -> fail(failure));
                } catch (RuntimeException failure) {
                    client.execute(() -> fail(new SoundImportException(Reason.OTHER, failure)));
                }
            });
        } catch (RuntimeException rejected) {
            fail(new SoundImportException(Reason.OTHER, rejected));
        }
    }

    private void fail(SoundImportException failure) {
        SkyPocketLog.of("sound").warn("Sound file operation failed (" + failure.reason + ")", failure);
        finish(new Result(failure.reason == Reason.PICKER ? Status.PICKER_ERROR : Status.ERROR,
                "", failure.reason.key));
    }

    private void finish(Result result) {
        if (active == this) active = null;
        conflict = null;
        deletion = null;
        var callback = listener;
        listener = null;
        if (callback != null && result != null && valid.getAsBoolean()) callback.accept(result);
    }
}
