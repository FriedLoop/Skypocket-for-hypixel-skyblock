package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.SoundLibrarySetting;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.widget.SoundBrowser;
import dev.skypocket.ui.widget.SoundLibraryDialog;
import dev.skypocket.ui.widget.SoundPickerModel;
import dev.skypocket.ui.widget.TextField;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SoundLibraryTest {
    private static class FakePreview implements SoundBrowser.Preview {
        String playing;
        @Override public void toggle(String id) { playing = id.equals(playing) ? null : id; }
        @Override public void stop() { playing = null; }
        @Override public SoundBrowser.Indicator indicator(String id) {
            return id.equals(playing) ? SoundBrowser.Indicator.STOP : SoundBrowser.Indicator.PLAY;
        }
        @Override public String message(String id) { return id.equals(playing) ? "stop" : "play"; }
    }

    private static final class ImportProbe implements SoundBrowser.Imports {
        int calls;
        boolean cancelled, opened, folderFailure;
        Boolean replace;
        java.util.function.Consumer<SoundBrowser.Report> send;
        public void start(java.util.function.Consumer<SoundBrowser.Report> callback) {
            calls++;
            send = callback;
        }
        String deletion;
        boolean confirmed;
        public void requestDelete(String id, java.util.function.Consumer<SoundBrowser.Report> callback) {
            deletion = id;
            send = callback;
            send.accept(new SoundBrowser.Report(id, "", true, false));
        }
        public void confirmDelete() { confirmed = true; }
        public void cancel() { cancelled = true; }
        public void resolve(boolean replace) { this.replace = replace; }
        public void openFolder() {
            if (folderFailure) throw new IllegalStateException("Unavailable");
            opened = true;
        }
    }

    private final ImportProbe probe = new ImportProbe();


    private final FakePreview preview = new FakePreview();
    private int refreshes;
    private SoundPickerModel model = index("a.mp3", "中文.mp3");
    private final SoundLibrarySetting library = new SoundLibrarySetting(() -> model, () -> refreshes++,
            () -> preview, () -> probe);
    private final Feature feature = new Module("test", "test", Category.RENDER, () -> true,
            v -> fail("No module edits"), List.of(library));
    private final SettingsPage page = new SettingsPage(feature, Ui2Theme.palette(), 720, 500, 660,
            (text, width) -> new Size(text.length() * 9, 18), null, null);

    private static SoundPickerModel index(String... files) {
        return new SoundPickerModel(List.of("minecraft:bell", "mod:bell"), List.of(files), false, false);
    }

    private SoundLibraryDialog find(UiElement node) {
        if (node instanceof SoundLibraryDialog picker) return picker;
        for (var child : node.children()) {
            SoundLibraryDialog found = find(child);
            if (found != null) return found;
        }
        return null;
    }

    private void click(float x, float y) {
        page.pointerDown(x, y, 0, 0);
        page.pointerUp(x, y, 0, 0);
    }

    private void key(int code) { page.keyDown(new KeyEvent(code, 0, 0, true)); }

    private void press(UiElement button) {
        click(button.visualX() + button.bounds().width() / 2, button.visualY() + button.bounds().height() / 2);
    }


    private SoundLibraryDialog open() {
        page.layout();
        var dialog = find(page.root());
        assertNotNull(dialog);
        press(dialog);
        page.layout();
        assertTrue(page.hasOpenPopup());
        assertInstanceOf(TextField.class, page.input().focused());
        return dialog;
    }

    private UiElement tool(SoundLibraryDialog dialog, int index) {
        return dialog.popup().children().get(1).children().get(index);
    }

    @Test void globalRowHasNoBindingAndNoEagerFileAccess() {
        var rows = SettingDefaults.build(new ModConfig(), c -> PanelSettings.rows(c, () -> fail("drawer"),
                dev.skypocket.feature.SoundSettings.panel()));
        var libraries = rows.stream().filter(SoundLibrarySetting.class::isInstance).toList();
        assertEquals(1, libraries.size());
        assertFalse(SettingDefaults.canRestore(libraries.getFirst()));
        assertFalse(SettingDefaults.restoreOne(libraries.getFirst()));
    }

    @Test void centeredAndConstrainedOnResize() {
        var d = open();
        for (int width : List.of(720, 360, 290)) {
            int height = width - 70;
            d.layoutPopup((text, w) -> new Size(text.length() * 9, 18), width, height);
            var popup = d.popup();
            assertEquals(width, popup.offsetX() * 2 + popup.bounds().width(), 0.1);
            assertEquals(height, popup.offsetY() * 2 + popup.bounds().height(), 0.1);
            assertTrue(tool(d, 0).bounds().width() > 70);
            assertTrue(tool(d, 3).visualX() + tool(d, 3).bounds().width() <= width);
            assertTrue(popup.children().get(2).bounds().height() >= 40);
        }
    }

    @Test void enterFocusesFilesSpaceTogglesAndEscapeRestoresFocus() {
        long revision = ConfigManager.revision();
        var d = open();
        page.textInput("中文");
        key(Keys.ENTER);
        assertTrue(d.isOpen());
        assertNull(preview.playing);
        key(Keys.SPACE);
        assertEquals("中文.mp3", preview.playing);
        key(Keys.SPACE);
        assertNull(preview.playing);
        key(Keys.ESCAPE);
        assertFalse(d.isOpen());
        assertSame(d, page.input().focused());
        assertEquals(revision, ConfigManager.revision());
    }

    @Test void nativeEventsAreExcludedEvenOnAnEmptyDisk() {
        model = index();
        var d = open();
        page.textInput("bell");
        key(Keys.ENTER);
        assertInstanceOf(TextField.class, page.input().focused());
        assertTrue(d.isOpen());
        assertNull(preview.playing);
    }

    @Test void folderKeepsQueryRefreshStopsPreviewAndRetainsQuery() {
        var d = open();
        assertEquals(1, refreshes);
        page.textInput("中文");
        press(tool(d, 3));
        assertTrue(probe.opened);
        assertTrue(d.isOpen());
        press(tool(d, 0));
        key(Keys.ENTER);
        key(Keys.SPACE);
        assertEquals("中文.mp3", preview.playing);
        press(tool(d, 2));
        page.layout();
        assertNull(preview.playing);
        assertEquals(2, refreshes);
        assertEquals("中文", ((TextField) tool(d, 0)).text());
    }

    @Test void countUpdatesCachedPageWithoutConfigWrites() {
        var d = open();
        var revision = page.revision();
        long config = ConfigManager.revision();
        assertTrue(d.countText().startsWith("2 "));
        model = index("a.mp3");
        page.layout();
        assertTrue(d.countText().startsWith("1 "));
        assertTrue(page.revision() > revision);
        model = model.withStatus(true, false);
        page.layout();
        assertTrue(d.countText().contains("…"));
        model = index().withStatus(false, true);
        page.layout();
        assertFalse(d.countText().startsWith("0 "));
        assertEquals(config, ConfigManager.revision());
    }

    @Test void nameClickOnlyMovesCursorAndCloseButtonStopsPlayback() {
        var d = open();
        var list = d.popup().children().get(2);
        click(list.visualX()+18, list.visualY()+58);
        assertNull(preview.playing);
        assertTrue(d.isOpen());
        key(Keys.SPACE);
        assertEquals("中文.mp3", preview.playing);
        press(d.popup().children().getFirst().children().getLast());
        assertFalse(d.isOpen());
        assertNull(preview.playing);
    }

    @Test void outsideClickCancelsConflictBeforeClosingAndLateResultsAreIgnored() {
        var d = open();
        press(tool(d, 1));
        probe.send.accept(new SoundBrowser.Report("a.mp3", "", true, false));
        page.layout();
        click(2, 2);
        assertTrue(probe.cancelled);
        assertNull(probe.replace);
        assertTrue(d.isOpen());
        click(2, 2);
        assertFalse(d.isOpen());
        open();
        probe.send.accept(new SoundBrowser.Report("a.mp3", "", true, false));
        page.layout();
        assertInstanceOf(TextField.class, page.input().focused());
    }

    @Test void folderFailureLeavesSearchAndToolsUsable() {
        var d = open();
        page.textInput("中文");
        probe.folderFailure = true;
        press(tool(d, 3));
        page.layout();
        var notice = d.popup().children().get(2);
        assertNotNull(page.soundHintAt(notice.visualX() + 10, notice.visualY() + 10));
        assertEquals("中文", ((TextField) tool(d, 0)).text());
        probe.folderFailure = false;
        press(tool(d, 3));
        assertTrue(probe.opened);
    }

    @Test void importRevealsNewFileWithoutPlayingAndRebuildStopsPreview() {
        var d = open();
        page.textInput("other");
        press(tool(d, 1));
        model = index("a.mp3", "new.mp3", "中文.mp3");
        probe.send.accept(new SoundBrowser.Report("new.mp3", "OK", false, false));
        page.layout();
        assertTrue(d.countText().startsWith("3 "));
        assertTrue(d.isOpen());
        assertNull(preview.playing);
        assertEquals("", ((TextField) tool(d, 0)).text());
        key(Keys.ENTER);
        key(Keys.SPACE);
        assertEquals("new.mp3", preview.playing);
        page.rebuild();
        assertNull(preview.playing);
        assertTrue(probe.cancelled);
    }

    @Test void deletionRequiresConfirmationAndRefreshesCount() {
        var d = open();
        var list = d.popup().children().get(2);
        click(list.visualX()+list.bounds().width()-25, list.visualY()+20);
        page.layout();
        assertEquals("a.mp3", probe.deletion);
        key(Keys.ENTER);
        page.layout();
        assertFalse(probe.confirmed);
        click(list.visualX()+list.bounds().width()-25, list.visualY()+20);
        page.layout();
        press(d.popup().children().getLast().children().getLast());
        assertTrue(probe.confirmed);
        model = index("中文.mp3");
        probe.send.accept(new SoundBrowser.Report("a.mp3", "Deleted", false, false));
        page.layout();
        assertTrue(d.countText().startsWith("1 "));
        assertTrue(d.isOpen());
    }

    @Test void filesPreviewAndToolsAreSilentAfterTheManagerOpens() {
        int[] clicks = {0};
        page.clickFeedback(() -> clicks[0]++);
        var dialog = open();
        assertEquals(1, clicks[0]);
        page.textInput("中文");
        key(Keys.ENTER);
        key(Keys.SPACE);
        assertNotNull(preview.playing);
        key(Keys.SPACE);
        press(tool(dialog, 3));
        press(tool(dialog, 2));
        page.layout();
        key(Keys.ESCAPE);
        assertEquals(1, clicks[0]);
    }
}
