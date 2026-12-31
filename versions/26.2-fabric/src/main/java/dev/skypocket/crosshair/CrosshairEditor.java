package dev.skypocket.crosshair;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.CrosshairStore.Entry;
import dev.skypocket.crosshair.CrosshairStore.Result;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Session history contains live designs, never file operations or global target colours. */
public final class CrosshairEditor {
    private final ModConfig cfg;
    private final CrosshairStore store;
    private List<Entry> entries;
    private final ArrayDeque<CrosshairPreset> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private String gesture;
    private long lastEdit;

    public CrosshairEditor(ModConfig cfg, CrosshairStore store) {
        this.cfg = cfg;
        this.store = store;
        refresh();
    }

    public List<Entry> entries() { return entries; }
    public Entry current() {
        for (var e : entries) if (e.key().equals(cfg.crosshairBlock.crosshairPresetKey)) return e;
        return null;
    }
    private void select(String key) {
        cfg.crosshairBlock.crosshairPresetKey = key;
        ConfigManager.touch();
    }
    public void refresh() {
        entries = store.entries();
        if ("legacy".equals(cfg.crosshairBlock.crosshairPresetKey)) {
            // Old configs have no origin. Only infer a unique exact match.
            Entry match = null;
            for (var e : entries) {
                if (e.preset() == null || !e.preset().matches(cfg)) continue;
                if (match != null) { match = null; break; }
                match = e;
            }
            select(match == null ? "" : match.key());
        } else if (current() == null && !cfg.crosshairBlock.crosshairPresetKey.isEmpty()) {
            select("");
        }
    }

    public boolean modified() {
        var e = current();
        return e == null || e.preset() == null || !e.preset().matches(cfg);
    }

    private CrosshairPreset snapshot() {
        return CrosshairPreset.fromConfig(cfg.crosshairBlock.crosshairPresetKey, cfg);
    }

    /** One checkpoint per brush stroke. Merge consecutive changes from the same slider. */
    public void beforeEdit(String control) {
        long now = System.nanoTime();
        if (control == null || !control.equals(gesture) || now - lastEdit > 450_000_000L) {
            if (undo.size() == 64) undo.removeFirst();
            undo.addLast(snapshot());
        }
        gesture = control;
        lastEdit = now;
        redo.clear();
    }

    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }
    public void undo() { restore(undo, redo); }
    public void redo() { restore(redo, undo); }

    private void restore(ArrayDeque<CrosshairPreset> from, ArrayDeque<CrosshairPreset> to) {
        if (from.isEmpty()) return;
        gesture = null;
        to.addLast(snapshot());
        var saved = from.removeLast();
        saved.applyTo(cfg);
        select(saved.name());
    }

    public void clear() {
        for (boolean cell : cfg.crosshairBlock.crosshairGrid) if (cell) {
            beforeEdit(null);
            Arrays.fill(cfg.crosshairBlock.crosshairGrid, false);
            ConfigManager.touch();
            return;
        }
    }

    public void apply(Entry e) {
        if (e.preset() == null || (Objects.equals(current(), e) && !modified())) return;
        beforeEdit(null);
        e.preset().applyTo(cfg);
        select(e.key());
    }

    public Result saveChanges() {
        var e = current();
        if (e == null || e.builtin() || e.preset() == null) return Result.FAILED;
        var result = store.save(CrosshairPreset.fromConfig(e.name(), cfg), e);
        if (result == Result.OK) { gesture = null; refresh(); }
        return result;
    }

    /** A copy uses the saved design and leaves the current drawing alone. */
    public Result create(String name, Entry copy) {
        var p = copy == null ? null : copy.preset();
        if (copy != null && p == null) return Result.FAILED;
        var value = p == null ? CrosshairPreset.fromConfig(name, cfg)
                : new CrosshairPreset(name, p.grid(), p.pixelSize(), p.scale(), p.stroke(), p.strokeWidth(), p.color());
        var result = store.save(value, null);
        if (result == Result.OK) {
            gesture = null;
            if (copy == null) select("user:" + name);
            refresh();
        }
        return result;
    }

    public Result rename(Entry e, String name) {
        var result = store.rename(e, name);
        if (result == Result.OK) remap(e, "user:" + name);
        return result;
    }

    public boolean delete(Entry e) {
        if (!store.delete(e)) return false;
        remap(e, "");
        return true;
    }

    private void remap(Entry e, String next) {
        for (var history : List.of(undo, redo)) {
            var updated = history.stream().map(p -> !e.key().equals(p.name()) ? p :
                    new CrosshairPreset(next, p.grid(), p.pixelSize(), p.scale(), p.stroke(), p.strokeWidth(), p.color())).toList();
            history.clear();
            history.addAll(updated);
        }
        if (e.key().equals(cfg.crosshairBlock.crosshairPresetKey)) select(next);
        entries = store.entries();
    }
}
