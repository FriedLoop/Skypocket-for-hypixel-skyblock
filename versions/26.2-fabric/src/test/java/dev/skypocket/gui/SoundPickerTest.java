package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.modules.MentionAlertFeature;
import dev.skypocket.feature.modules.MiningAbilityReminderFeature;
import dev.skypocket.feature.modules.MiningBreakPredictFeature;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.HudSettingsFilter;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.SoundSetting;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PreeditEvent;
import dev.skypocket.ui.widget.SoundBrowser;
import dev.skypocket.ui.widget.SoundPicker;
import dev.skypocket.ui.widget.SoundPickerModel;
import dev.skypocket.ui.widget.TextField;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SoundPickerTest {
    private static final String ORB = "minecraft:entity.experience_orb.pickup";
    private SoundPickerModel model = new SoundPickerModel(
            List.of("z_mod:ui.chime", ORB, "minecraft:block.bell.use"), List.of("丢失-Alert.MP3"), false, false);
    // Picker navigation tests start with an explicitly selected entry from the mock catalog.
    private static ModConfig nativeSelection() {
        var cfg = new ModConfig();
        cfg.mentionAlertBlock.mentionAlertSound = ORB;
        return cfg;
    }

    private final ModConfig config = nativeSelection();
    private final List<Setting> settings = SettingDefaults.build(config, c -> List.of(
            new SoundSetting("提醒音效", () -> c.mentionAlertBlock.mentionAlertSound,
                    v -> c.mentionAlertBlock.mentionAlertSound = v, () -> model, () -> {})));
    private final SoundSetting sound = (SoundSetting) settings.getFirst();
    private final Feature feature = new Module("mention_alert", "聊天提及提醒", Category.UTILITIES,
            () -> true, v -> {}, settings);
    private final SettingsPage page = new SettingsPage(feature, Ui2Theme.palette(), 720, 300, 660,
            (text, width) -> new Size(text.length() * 9, 18), null, null);

    private SoundPicker find(UiElement node) {
        if (node instanceof SoundPicker picker) return picker;
        for (var child : node.children()) {
            SoundPicker found = find(child);
            if (found != null) return found;
        }
        return null;
    }

    private void click(float x, float y) {
        page.pointerDown(x, y, 0, 0);
        page.pointerUp(x, y, 0, 0);
    }

    private void key(int code) { page.keyDown(new KeyEvent(code, 0, 0, true)); }

    private SoundPicker open() {
        page.layout();
        var picker = find(page.root());
        click(picker.visualX() + 15, picker.visualY() + 18);
        page.layout();
        assertTrue(page.hasOpenPopup());
        assertTrue(page.blocksSearchShortcut());
        assertInstanceOf(TextField.class, page.input().focused());
        assertTrue(page.input().focused().bounds().width() > 100);
        assertTrue(picker.popup().offsetY() >= 0);
        assertTrue(picker.popup().offsetY() + picker.popup().bounds().height() <= page.height());
        return picker;
    }

    private static class FakePreview implements SoundBrowser.Preview {
        String playing;
        @Override public void toggle(String id) { playing = id.equals(playing) ? null : id; }
        @Override public void stop() { playing = null; }
        @Override public SoundBrowser.Indicator indicator(String id) {
            return id.equals(playing) ? SoundBrowser.Indicator.STOP : SoundBrowser.Indicator.PLAY;
        }
        @Override public String message(String id) { return id.equals(playing) ? "stop" : "play"; }
    }

    private FakePreview install() {
        var preview = new FakePreview();
        sound.preview(() -> preview);
        page.rebuild();
        page.layout();
        return preview;
    }

    private static final class ImportProbe implements SoundBrowser.Imports {
        int calls;
        boolean cancelled, opened;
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
        public void openFolder() { opened = true; }
    }

    private final ImportProbe probe = new ImportProbe();

    private SoundPicker tools() {
        sound.imports(() -> probe);
        install();
        return open();
    }

    private void press(UiElement button) {
        click(button.visualX() + button.bounds().width() / 2, button.visualY() + button.bounds().height() / 2);
    }

    private void begin(SoundPicker picker) {
        var controls = picker.popup().children().getFirst().children();
        assertEquals(3, controls.size());
        press(controls.get(1));
        assertEquals(1, probe.calls);
    }

    private SoundPicker conflict() {
        var picker = tools();
        page.textInput("block");
        begin(picker);
        probe.send.accept(new SoundBrowser.Report("same.mp3", "", true, false));
        page.layout();
        return picker;
    }

    @Test void clearIsInsideFieldAndReturnsSearchFocus() {
        var picker = tools();
        page.textInput("long search text ".repeat(12));
        var field = picker.popup().children().getFirst().children().getFirst();
        var clear = field.children().getFirst();
        assertTrue(clear.visualX() > field.visualX() + field.bounds().width() / 2);
        assertTrue(clear.visualX() + clear.bounds().width() <= field.visualX() + field.bounds().width());
        press(clear);
        assertSame(field, page.input().focused());
        assertEquals("", ((TextField) field).text());
        assertTrue(picker.isOpen());
    }

    @Test void onlyCustomRowsOfferDeletionAndDragBetweenTargetsIsInert() {
        var picker = tools();
        var list = picker.popup().children().getLast();
        float x = list.visualX() + list.bounds().width() - 26;
        float y = list.visualY() + 48;
        page.textInput("alert");
        page.pointerDown(x - 36, y, 0, 0);
        page.pointerUp(x, y, 0, 0);
        assertNull(probe.deletion);
        click(x - 36, y);
        assertEquals("stop", page.soundHintAt(x - 36, y));
        assertNull(probe.deletion);
        press(picker.popup().children().getFirst().children().getFirst().children().getFirst());
        page.textInput("orb");
        click(x, y);
        assertEquals("stop", page.soundHintAt(x, y));
        assertNull(probe.deletion);
    }

    @Test void deleteConfirmationDefaultsToCancel() {
        var picker = tools();
        page.textInput("alert");
        var list = picker.popup().children().getLast();
        click(list.visualX() + list.bounds().width() - 26, list.visualY() + 48);
        page.layout();
        assertEquals("丢失-Alert.MP3", probe.deletion);
        var buttons = picker.popup().children().getLast().children();
        assertEquals(2, buttons.size());
        assertSame(buttons.getFirst(), page.input().focused());
        key(Keys.ENTER);
        assertTrue(probe.cancelled);
        assertFalse(probe.confirmed);
        assertEquals("alert", ((TextField) page.input().focused()).text());
    }

    @Test void confirmedDeletePreservesMissingConfigAndSearch() {
        config.mentionAlertBlock.mentionAlertSound = "丢失-Alert.MP3";
        var picker = tools();
        page.textInput("alert");
        long rev = ConfigManager.revision();
        var list = picker.popup().children().getLast();
        click(list.visualX() + list.bounds().width() - 26, list.visualY() + 48);
        page.layout();
        press(picker.popup().children().getLast().children().getLast());
        assertTrue(probe.confirmed);
        probe.send.accept(new SoundBrowser.Report(probe.deletion, "deleted", false, false));
        model = new SoundPickerModel(List.of(ORB), List.of(), false, false);
        page.layout();
        assertTrue(picker.isOpen());
        assertEquals("alert", ((TextField) page.input().focused()).text());
        assertEquals("丢失-Alert.MP3", sound.value());
        assertEquals(rev, ConfigManager.revision());
    }

    @Test void importLocatesOnlyAfterScanAndNeverWritesUntilEnter() {
        var picker = tools();
        long rev = ConfigManager.revision();
        page.textInput("bell");
        begin(picker);
        model = model.withStatus(true, false);
        probe.send.accept(new SoundBrowser.Report("new.mp3", "OK", false, false));
        page.layout();
        assertEquals("bell", ((TextField) page.input().focused()).text());
        model = new SoundPickerModel(List.of(ORB), List.of("new.mp3", "a.mp3"), false, false);
        page.layout();
        assertEquals("", ((TextField) page.input().focused()).text());
        assertTrue(page.hasOpenPopup());
        assertEquals(rev, ConfigManager.revision());
        assertEquals(ORB, sound.value());
        key(Keys.ENTER);
        assertEquals("new.mp3", sound.value());
    }

    @Test void cancelledDialogPreservesSearchAndSelection() {
        var picker = tools();
        page.textInput("orb");
        begin(picker);
        probe.send.accept(new SoundBrowser.Report("", "", false, false));
        page.layout();
        assertEquals("orb", ((TextField) page.input().focused()).text());
        assertEquals(ORB, sound.value());
    }

    @Test void importButtonsRespectSingleFlightAndOldCallbacks() {
        var picker = tools();
        begin(picker);
        page.layout();
        var bar = picker.popup().children().getFirst().children();
        assertFalse(bar.get(2).enabled());
        assertFalse(bar.get(1).enabled());
        key(Keys.ESCAPE);
        assertTrue(probe.cancelled);
        open();
        page.textInput("bell");
        probe.send.accept(new SoundBrowser.Report("new.mp3", "OK", false, false));
        page.layout();
        assertEquals("bell", ((TextField) page.input().focused()).text());
    }

    @Test void conflictEnterDefaultsToCancelAndRestoresSearch() {
        var picker = conflict();
        var actions = picker.popup().children().getLast().children();
        assertEquals(3, actions.size());
        assertSame(actions.getFirst(), page.input().focused());
        assertTrue(actions.getFirst().bounds().width() > 100);
        key(Keys.ENTER);
        page.layout();
        assertNull(probe.replace);
        assertTrue(probe.cancelled);
        assertTrue(page.hasOpenPopup());
        assertEquals("block", ((TextField) page.input().focused()).text());
    }

    @Test void escapeAndOutsideCancelBeforeDismissingPicker() {
        conflict();
        key(Keys.ESCAPE);
        assertTrue(page.hasOpenPopup());
        assertNull(probe.replace);
        key(Keys.ESCAPE);
        assertFalse(page.hasOpenPopup());
    }

    @Test void outsideClickDoesNotChooseOrPassThroughConflict() {
        conflict();
        click(1, 1);
        assertTrue(probe.cancelled);
        assertTrue(page.hasOpenPopup());
        assertEquals(ORB, sound.value());
    }

    @Test void explicitKeepBothFromKeyboard() {
        conflict();
        key(Keys.TAB);
        key(Keys.ENTER);
        assertEquals(Boolean.FALSE, probe.replace);
        assertEquals(ORB, sound.value());
    }

    @Test void draggingOffReplaceNeverCommits() {
        var picker = conflict();
        var actions = picker.popup().children().getLast().children();
        var replace = actions.getLast();
        page.pointerDown(replace.visualX() + 8, replace.visualY() + 18, 0, 0);
        page.pointerUp(actions.getFirst().visualX() + 8, replace.visualY() + 18, 0, 0);
        assertNull(probe.replace);
        assertFalse(probe.cancelled);
        assertSame(replace, page.input().focused());
    }

    @Test void explicitReplaceByPointerUsesOnlyLastAction() {
        var picker = conflict();
        press(picker.popup().children().getLast().children().getLast());
        assertEquals(Boolean.TRUE, probe.replace);
        assertEquals(ORB, sound.value());
    }

    @Test void refreshRetainsQueryAndClearsVanishedCandidate() {
        var picker = tools();
        page.textInput("bell");
        press(picker.popup().children().getFirst().children().getLast());
        model = new SoundPickerModel(List.of(ORB, "minecraft:other.bell"), List.of(), false, false);
        page.layout();
        assertEquals("bell", ((TextField) page.input().focused()).text());
        key(Keys.ENTER);
        assertTrue(page.hasOpenPopup());
        assertEquals(ORB, sound.value());
    }

    @Test void pickerFailureOffersFolderAction() {
        var picker = tools();
        begin(picker);
        probe.send.accept(new SoundBrowser.Report("", "Dialog failed", false, true));
        page.layout();
        press(picker.popup().children().get(1));
        assertTrue(probe.opened);
        assertTrue(page.hasOpenPopup());
    }

    @Test void toolTabCyclePreservesShiftTabPreviewShortcut() {
        var picker = tools();
        page.keyDown(new KeyEvent(Keys.TAB, 0, 1, true));
        assertSame(picker.popup().children().getLast(), page.input().focused());
        key(Keys.TAB);
        key(Keys.TAB);
        key(Keys.TAB);
        key(Keys.ENTER);
        assertEquals(1, probe.calls);
    }

    @Test void collapsedPreviewButtonDoesNotOpenOrWriteAndFollowsLifetime() {
        var preview = install();
        long rev = ConfigManager.revision();
        var picker = find(page.root());
        float x = picker.visualX() + picker.bounds().width() - 26, y = picker.visualY() + 20;
        assertEquals("play", page.soundHintAt(x, y));
        click(x, y);
        assertEquals(ORB, preview.playing);
        assertFalse(page.hasOpenPopup());
        assertEquals("stop", page.soundHintAt(x, y));
        key(Keys.SPACE);
        assertNull(preview.playing);
        click(x, y);
        page.closePopups();
        assertNull(preview.playing);
        click(x, y);
        page.rebuild();
        assertNull(preview.playing);
        assertEquals(rev, ConfigManager.revision());
        config.mentionAlertBlock.mentionAlertSound = "gone.mp3";
        page.layout();
        click(x, y);
        assertNull(preview.playing);
        assertFalse(page.hasOpenPopup());
    }

    @Test void previewHitDoesNotChooseAndCrossingZonesCancels() {
        var preview = install();
        var picker = open();
        page.textInput("alert");
        var list = picker.popup().children().getLast();
        float x = list.visualX() + list.bounds().width() - 26, y = list.visualY() + 48;
        long rev = ConfigManager.revision();
        click(x, y);
        assertTrue(page.hasOpenPopup());
        assertEquals("丢失-Alert.MP3", preview.playing);
        assertEquals(ORB, sound.value());
        page.pointerDown(x, y, 0, 0);
        page.pointerUp(x - 100, y, 0, 0);
        assertTrue(page.hasOpenPopup());
        assertEquals(rev, ConfigManager.revision());
        assertEquals("丢失-Alert.MP3", preview.playing);
        click(x - 100, y);
        assertNull(preview.playing);
        assertFalse(page.hasOpenPopup());
        assertEquals("丢失-Alert.MP3", sound.value());
    }

    @Test void liveModuleGainAndMutedFeedbackAreReadAtClickTime() {
        var rows = SettingDefaults.build(config, new MentionAlertFeature()::buildSettings);
        var row = (SoundSetting) rows.get(1);
        var preview = row.newPreview();
        config.mentionAlertBlock.mentionAlertVolume = 0;
        preview.toggle(ORB);
        try {
            assertEquals(SoundBrowser.Indicator.ERROR, preview.indicator(ORB));
            assertEquals(SoundBrowser.Indicator.PLAY, row.newPreview().indicator(ORB));
            assertFalse(preview.message(ORB).isBlank());
            assertEquals(ORB, row.value());
        } finally {
            preview.stop();
        }
        assertEquals(SoundBrowser.Indicator.PLAY, preview.indicator(ORB));
    }

    @Test void platformKeysSeparateSearchTextPreviewAndConfirmation() {
        var preview = install();
        open();
        page.textInput("block");
        platform(com.mojang.blaze3d.platform.InputConstants.KEY_SPACE);
        page.textInput(" bell");
        assertEquals("block bell", ((TextField) page.input().focused()).text());
        key(Keys.TAB);
        key(Keys.TAB);
        platform(com.mojang.blaze3d.platform.InputConstants.KEY_3);
        assertNull(preview.playing);
        long rev = ConfigManager.revision();
        platform(com.mojang.blaze3d.platform.InputConstants.KEY_SPACE);
        assertEquals("minecraft:block.bell.use", preview.playing);
        assertEquals(rev, ConfigManager.revision());
        platform(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN);
        assertNull(preview.playing);
        assertEquals("minecraft:block.bell.use", sound.value());
        assertFalse(page.hasOpenPopup());
    }

    private void platform(int code) {
        var event = new net.minecraft.client.input.KeyEvent(code, 0, 0);
        page.keyDown(dev.skypocket.ui.mc.InputBridge.toKernel(event, true));
    }

    @Test void tabToPreviewSpaceAndEscapeNeverWrite() {
        var preview = install();
        open();
        page.textInput("block bell");
        key(Keys.TAB);
        key(Keys.TAB);
        key(Keys.SPACE);
        assertEquals("minecraft:block.bell.use", preview.playing);
        key(Keys.UP);
        key(Keys.ESCAPE);
        assertNull(preview.playing);
        assertFalse(page.hasOpenPopup());
        assertEquals(ORB, sound.value());
    }

    private static SoundSetting checkRows(List<Setting> rows, String id) {
        var row = rows.stream().filter(SoundSetting.class::isInstance).map(SoundSetting.class::cast)
                .findFirst().orElseThrow();
        assertNotNull(row.newPreview());
        assertNotNull(row.newImports());
        int i = rows.indexOf(row);
        row.select(id);
        ((SliderSetting) rows.get(i + 1)).setValue(137);
        ((SliderSetting) rows.get(i + 2)).setValue(0.65);
        return row;
    }

    @Test void bothMiningModulesUseIndependentSlidersAndOnlySubtitleOwnsAbilityAudio() {
        var ability = SettingDefaults.build(config, new MiningAbilityReminderFeature()::buildSettings);
        var mining = SettingDefaults.build(config, new MiningBreakPredictFeature()::buildSettings);
        var subtitle = HudSettingsFilter.forTarget(ability, "MINING_ABILITY_SUBTITLE");
        var group = (GroupSetting) subtitle.getFirst();
        var row = checkRows(group.children(), "a.mp3");
        for (var item : HudSettingsFilter.forTarget(ability, "MINING_ABILITY")) {
            assertFalse(item instanceof SoundSetting);
            if (item instanceof GroupSetting g) assertFalse(g.children().contains(row));
        }
        var breakRow = checkRows(mining, "b.mp3");
        assertEquals("a.mp3", config.miningAbilityReminderBlock.miningAbilityReminderSound);
        assertEquals(1.37f, config.miningAbilityReminderBlock.miningAbilityReminderVolume);
        assertEquals(0.65f, config.miningAbilityReminderBlock.miningAbilityReminderPitch);
        assertEquals("b.mp3", config.miningBreakPredictBlock.miningBreakSound);
        assertEquals(1.37f, config.miningBreakPredictBlock.miningBreakSoundVolume);
        assertEquals(0.65f, config.miningBreakPredictBlock.miningBreakSoundPitch);
        assertEquals(ORB, sound.value());
        assertTrue(SettingDefaults.restoreOne(row));
        assertEquals("skypocket:builtin.mining_ready", row.value());
        assertEquals("b.mp3", config.miningBreakPredictBlock.miningBreakSound);
        assertTrue(SettingDefaults.restoreOne(breakRow));
        assertEquals("skypocket:builtin.block_break", breakRow.value());
    }

    @Test void searchUsesRawIdsNamesAndCompactTokensWithGroupCounts() {
        assertEquals("Entity Experience Orb Pickup", model.find(ORB).name());
        assertEquals("UI Chime · z_mod", model.find("z_mod:ui.chime").name());
        for (String q : List.of("experience orb", "ORB-experience", "entity.experience_orb",
                "minecraft:entity", "experienceorb", "ENTITY / ORB")) {
            var rows = model.filter(q);
            assertEquals(2, rows.size());
            assertEquals(1, rows.getFirst().count());
            assertEquals(ORB, rows.getLast().entry().id());
        }
        assertEquals("丢失-Alert.MP3", model.filter("alert 丢失").getLast().entry().id());
        assertTrue(model.filter("nothing").isEmpty());
        assertEquals(List.of(1, 2, 1), model.filter("").stream().filter(r -> r.entry() == null)
                .map(SoundPickerModel.Row::count).toList());
        assertEquals(0, new SoundPickerModel(List.of(ORB), List.of(), false, false).filter("").getFirst().count());
    }

    @Test void missingValueAndImeDoNotWriteUntilExplicitSelection() {
        config.mentionAlertBlock.mentionAlertSound = "missing.mp3";
        long revision = ConfigManager.revision();
        open();
        page.textInput("no_match");
        key(Keys.ENTER);
        assertTrue(page.hasOpenPopup());
        key(Keys.TAB);
        key(Keys.ENTER);
        page.preedit(new PreeditEvent("拼", 1));
        key(Keys.ENTER);
        key(Keys.ESCAPE);
        assertTrue(page.hasOpenPopup());
        page.preedit(new PreeditEvent("", 0));
        key(Keys.ESCAPE);
        assertFalse(page.hasOpenPopup());
        assertEquals("missing.mp3", sound.value());
        assertEquals(revision, ConfigManager.revision());
        open();
        page.textInput("orb experience");
        key(Keys.ENTER);
        assertFalse(page.hasOpenPopup());
        assertEquals(ORB, sound.value());
        assertEquals(revision + 1, ConfigManager.revision());
        open();
        key(Keys.ENTER);
        assertEquals(revision + 1, ConfigManager.revision());
    }

    @Test void removingHighlightedEntryCannotRedirectEnterToNextSound() {
        open();
        model = new SoundPickerModel(List.of("minecraft:block.bell.use"), List.of(), false, false);
        page.layout();
        key(Keys.ENTER);
        assertTrue(page.hasOpenPopup());
        assertEquals(ORB, sound.value());
        page.rebuild();
        page.layout();
        assertTrue(page.input().layers().isEmpty());
        assertFalse(page.hasOpenPopup());
    }

    @Test void arrowsSkipHeadersAndRefreshKeepsStableId() {
        open();
        key(Keys.DOWN);
        model = new SoundPickerModel(List.of("z_mod:ui.chime", ORB), List.of("a.mp3", "b.mp3"), false, false);
        page.layout();
        key(Keys.ENTER);
        assertEquals("z_mod:ui.chime", sound.value());
        assertEquals("skypocket:builtin.chat_mention", SettingDefaults.defaultText(sound));
        assertTrue(SettingDefaults.restoreOne(sound));
        assertEquals("skypocket:builtin.chat_mention", sound.value());
    }

    @Test void realModuleBindsAndResetsOnlyTheSoundAndIsSearchable() {
        var actual = new MentionAlertFeature();
        var rows = SettingDefaults.build(config, actual::buildSettings);
        var row = assertInstanceOf(SoundSetting.class, rows.get(1));
        assertNotNull(row.newImports());
        assertTrue(rows.stream().noneMatch(setting -> "快捷上传自定义音频".equals(setting.label())));
        var module = new Module(actual.id(), actual.name(), actual.category(), () -> true, v -> {}, rows);
        for (String term : List.of("提醒音效", "alert sound"))
            assertTrue(SearchResult.find(List.of(module), term).stream().anyMatch(hit -> hit.setting() == row));
        config.mentionAlertBlock.mentionAlertVolume = 0.37f;
        row.select("Alert.MP3");
        assertTrue(SettingDefaults.restoreOne(row));
        assertEquals("skypocket:builtin.chat_mention", row.value());
        assertEquals(0.37f, config.mentionAlertBlock.mentionAlertVolume);
    }

    @Test void virtualRowsUseActualPopupCoordinatesAndWheelStaysLocal() {
        model = new SoundPickerModel(List.of(ORB), IntStream.range(0, 2000)
                .mapToObj(i -> "file" + (1000 + i) + ".mp3").toList(), false, false);
        config.mentionAlertBlock.mentionAlertSound = "missing.mp3";
        var picker = open();
        var list = picker.popup().children().getLast();
        assertTrue(list.children().isEmpty());
        float x = list.visualX() + 50, y = list.visualY() + 10;
        assertNull(page.soundHintAt(x, y));
        click(x, y);
        assertTrue(page.hasOpenPopup());
        assertEquals("file1000.mp3", page.soundHintAt(x, y + 28));
        page.wheel(x, y, -1, 0);
        page.wheel(x, y, -1, 0);
        assertEquals("file1001.mp3", page.soundHintAt(x, y));
        float right = list.visualX() + list.bounds().width() - 3;
        page.pointerDown(right, y, 0, 0);
        page.pointerMove(right, list.visualY() + list.bounds().height() - 1, 0);
        page.pointerUp(right, y, 0, 0);
        assertTrue(page.soundHintAt(x, y).startsWith("file299"));
        assertEquals("missing.mp3", sound.value());
        click(right, y);
        page.wheel(x, y, -1, 0);
        page.wheel(x, y, -1, 0);
        click(x, y);
        assertEquals("file1001.mp3", sound.value());
        open();
        click(1, 1);
        assertFalse(page.hasOpenPopup());
        assertEquals("file1001.mp3", sound.value());
    }

    @Test void filesOnlySearchSharesRankingWithoutEventRowsOrHeaders() {
        var index = new SoundPickerModel(List.of("minecraft:bell", "other:bell"),
                List.of("中文-Bell.MP3", "bell.mp3", "bell-alert.mp3"), false, false);
        for (var query : List.of("", "bell", "中文bell", "Bell MP3", "minecraft", "other")) {
            var expected = index.filter(query).stream().filter(row -> row.entry() != null
                    && row.group() == SoundPickerModel.Group.CUSTOM).toList();
            assertEquals(expected, index.filterCustom(query));
        }
        assertEquals(3, index.filterCustom("").size());
        assertEquals("中文-Bell.MP3", index.filterCustom("中文bell").getFirst().entry().id());
    }

    @Test void emptyFileIndexDoesNotExposeNativeResultsOrPlaceholderRows() {
        var index = new SoundPickerModel(List.of(ORB), List.of(), true, false);
        assertTrue(index.filterCustom("").isEmpty());
        assertTrue(index.withStatus(false, true).filterCustom("orb").isEmpty());
        assertNotNull(index.find(ORB));
    }

    @Test void escapeReturnsFocusToOwnerAndReopenClearsSearch() {
        var picker = open();
        String original = sound.value();
        var field = (TextField) page.input().focused();
        field.text("nonexistent");
        key(Keys.ESCAPE);
        assertFalse(picker.isOpen());
        assertSame(picker, page.input().focused());
        assertSame(picker, open());
        assertEquals("", field.text());
        assertEquals(original, sound.value());
    }

    @Test void feedbackIsForOpenAndChangedSelectionOnly() {
        int[] clicks = {0};
        page.clickFeedback(() -> clicks[0]++);
        var picker = tools();
        assertEquals(1, clicks[0]);
        page.textInput("alert");
        key(Keys.TAB);
        key(Keys.ESCAPE);
        assertEquals(1, clicks[0]);
        picker = open();
        begin(picker);
        probe.send.accept(new SoundBrowser.Report("", "", false, false));
        page.layout();
        assertEquals(2, clicks[0]);
        page.textInput("alert");
        key(Keys.ENTER);
        assertEquals(3, clicks[0]);
        open();
        key(Keys.ENTER);
        assertEquals(4, clicks[0]);
    }
}
