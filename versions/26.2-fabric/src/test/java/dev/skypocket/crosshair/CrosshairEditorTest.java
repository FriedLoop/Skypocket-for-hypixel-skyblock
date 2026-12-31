package dev.skypocket.crosshair;

import com.google.gson.Gson;
import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.CrosshairStore.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class CrosshairEditorTest {
    @TempDir Path dir;
    private final ModConfig cfg = new ModConfig();

    private CrosshairEditor editor() {
        return new CrosshairEditor(cfg, new CrosshairStore(dir));
    }

    @Test void builtinsAreIndependentAndReadOnly() {
        var editor = editor();
        assertEquals(8, editor.entries().size());
        assertEquals(8, editor.entries().stream().map(e -> Arrays.toString(e.preset().grid())).distinct().count());
        for (var e : editor.entries()) {
            editor.apply(e);
            assertFalse(editor.modified());
            assertEquals(Result.FAILED, editor.saveChanges());
            assertEquals(Result.EXISTS, editor.create(e.name(), null));
            assertEquals(Result.FAILED, editor.rename(e, "test"));
            assertFalse(editor.delete(e));
        }
    }

    @Test void oldFileWithNewBuiltinTitleStillLoadsAndCanBeSaved() throws Exception {
        Files.writeString(dir.resolve("中心点.json"), """
                {"version":1,"rows":["#.............."],"color":"#80102030","scale":1.5,"pixelSize":2,
                 "stroke":true,"strokeWidth":2.5}
                """);
        var editor = editor();
        var e = editor.entries().getLast();
        assertFalse(e.builtin());
        editor.apply(e);
        assertTrue(cfg.crosshairBlock.crosshairGrid[0]);
        assertEquals(0x80102030, cfg.getCrosshairColorARGB());
        assertEquals(1.5, cfg.crosshairBlock.crosshairScale);
        assertEquals(2.5, cfg.crosshairBlock.crosshairStrokeWidth);
        cfg.crosshairBlock.crosshairGrid[2] = true;
        assertEquals(Result.OK, editor.saveChanges());
        assertTrue(editor().current().preset().grid()[2]);
        assertFalse(BuiltinCrosshairs.byName("中心点").grid()[2]);
    }

    @Test void createNeverOverwritesEvenAfterLoadingABuiltin() throws Exception {
        var editor = editor();
        assertEquals(Result.OK, editor.create("Archer", null));
        var original = Files.readString(dir.resolve("Archer.json"));
        editor.apply(editor.entries().getFirst());
        assertEquals(Result.FAILED, editor.saveChanges());
        assertEquals(Result.EXISTS, editor.create("Archer", null));
        for (String illegal : new String[]{"", "NUL", "../bad", "a:b"})
            assertEquals(Result.INVALID, editor.create(illegal, null));
        assertEquals(original, Files.readString(dir.resolve("Archer.json")));
    }

    @Test void modifiedOriginSurvivesRestartAndTargetTintsRemainGlobal() {
        var editor = editor();
        assertEquals(Result.OK, editor.create("设置", null));
        cfg.crosshairBlock.crosshairHostileColor = 42;
        cfg.crosshairBlock.crosshairEntityColorEnabled = true;
        assertFalse(editor.modified());
        editor.clear();
        var gson = new Gson();
        var after = gson.fromJson(gson.toJson(cfg), ModConfig.class);
        var reopened = new CrosshairEditor(after, new CrosshairStore(dir));
        assertEquals("设置", reopened.current().name());
        assertTrue(reopened.modified());
        reopened.apply(reopened.current());
        assertFalse(reopened.modified());
        assertEquals(42, after.crosshairBlock.crosshairHostileColor);
        assertTrue(after.crosshairBlock.crosshairEntityColorEnabled);
    }

    @Test void copyUsesSavedDesignRenameKeepsDraftAndDeleteDetachesHistory() {
        var editor = editor();
        editor.create("one", null);
        var original = editor.current();
        editor.clear();
        assertEquals(Result.OK, editor.create("two", original));
        assertArrayEquals(original.preset().grid(), editor.entries().getLast().preset().grid());
        assertTrue(editor.modified());
        assertEquals(Result.EXISTS, editor.rename(original, "two"));
        assertEquals(Result.OK, editor.rename(original, "new"));
        editor.undo();
        assertEquals("new", editor.current().name());
        assertFalse(editor.modified());
        assertTrue(editor.delete(editor.current()));
        editor.redo();
        assertNull(editor.current());
        assertFalse(Files.exists(dir.resolve("new.json")));
    }

    @Test void switchUndoRedoRestoresDraftAndAppearanceTogether() {
        var editor = editor();
        editor.create("A", null);
        cfg.crosshairBlock.crosshairScale = 3;
        cfg.crosshairBlock.crosshairGrid[0] = true;
        editor.apply(editor.entries().getFirst());
        editor.undo();
        assertEquals("A", editor.current().name());
        assertTrue(cfg.crosshairBlock.crosshairGrid[0]);
        assertEquals(3, cfg.crosshairBlock.crosshairScale);
        editor.redo();
        assertTrue(editor.current().builtin());
        editor.undo();
        editor.clear();
        assertFalse(editor.canRedo());
    }

    @Test void legacyConfigOnlyInfersOneExactMatchAndMissingOriginKeepsDrawing() {
        var e = editor();
        e.apply(e.entries().getFirst());
        cfg.crosshairBlock.crosshairPresetKey = "legacy";
        assertTrue(editor().current().builtin());
        e.create("duplicate", null);
        cfg.crosshairBlock.crosshairPresetKey = "legacy";
        assertNull(editor().current());
        cfg.crosshairBlock.crosshairPresetKey = "user:missing";
        assertNull(editor().current());
        assertTrue(e.entries().getFirst().preset().matches(cfg));
    }

    @Test void invalidFilesNeverReplaceDrawing() throws Exception {
        Files.writeString(dir.resolve("bad.json"), "{}");
        Files.writeString(dir.resolve("future.json"), "{\"version\":99}");
        var editor = editor();
        var old = CrosshairPreset.fromConfig("", cfg);
        for (var e : editor.entries()) if (!e.builtin()) {
            assertNull(e.preset());
            editor.apply(e);
            assertTrue(old.matches(cfg));
        }
    }
}
