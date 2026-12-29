package dev.skypocket.gui;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.SoundSettings;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.SoundSetting;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.ui.widget.Slider;
import dev.skypocket.ui.widget.Switch;
import dev.skypocket.ui.widget.SoundBrowser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PanelAudioTest {
    @Test void seaSettingsAreIndependentAndRestoreWithoutDisablingTheModule() {
        var live = new ModConfig();
        var cfg = live.legendarySeaCreatureWarningBlock;
        cfg.legendarySeaCreatureWarning = true;
        var feature = new dev.skypocket.feature.modules.LegendarySeaCreatureWarningFeature();
        var rows = SettingDefaults.build(live, feature::buildSettings);
        var group = (GroupSetting) rows.getLast();
        assertEquals("声音提醒", group.label());
        assertTrue(group.switchValue());
        group.toggleSwitch();
        var picker = (SoundSetting) group.children().getFirst();
        picker.select("sea.mp3");
        ((SliderSetting) group.children().get(1)).setValue(125);
        ((SliderSetting) group.children().get(2)).setValue(1.25);
        assertFalse(cfg.warningSoundEnabled);
        assertEquals("sea.mp3", cfg.warningAudio.sound);
        assertEquals(1.25f, cfg.warningAudio.volume);
        assertEquals(1.25f, cfg.warningAudio.pitch);
        assertEquals(.5f, live.clickGuiSounds.volume);
        new SettingDefaults(rows).restore();
        assertTrue(cfg.legendarySeaCreatureWarning);
        assertTrue(cfg.warningSoundEnabled);
        assertEquals("skypocket:builtin.sea_creature", picker.value());
        assertEquals(.5f, cfg.warningAudio.volume);
        assertEquals(1f, cfg.warningAudio.pitch);
    }

    @Test void spinnerResizeAndChildReturnConsumeOneOpenPerScreen() {
        var opened = new ArrayList<>();
        var closed = new ArrayList<>();
        var services = SoundSettings.panel();
        var screen = new PanelAudio(services.library, services.settings, opened::add, token -> {}, closed::add, () -> false, token -> false);
        screen.reveal(true);
        assertTrue(opened.isEmpty());
        screen.reveal(false);
        screen.reveal(false);
        screen.close();
        screen.reveal(false);
        assertEquals(List.of(screen), opened);
        assertEquals(List.of(screen), closed);
        var next = new PanelAudio(services.library, services.settings, opened::add, token -> {}, closed::add, () -> false, token -> false);
        next.reveal(false);
        assertEquals(List.of(screen, next), opened);
    }

    @Test void removalDuringWarmupCannotReplayLater() {
        var services = SoundSettings.panel();
        var screen = new PanelAudio(services.library, services.settings, token -> fail("late open"), token -> {}, token -> {}, () -> false, token -> false);
        screen.reveal(true);
        screen.close();
        screen.reveal(false);
    }

    private static UiElement find(UiElement node, Class<?> type) {
        if (type.isInstance(node)) return node;
        for (var child : node.children()) {
            var match = find(child, type);
            if (match != null) return match;
        }
        return null;
    }

    private static void click(SettingsPage page, Class<?> type) {
        var node = find(page.root(), type);
        assertNotNull(node);
        float x = node.visualX() + node.bounds().width() / 2;
        float y = node.visualY() + node.bounds().height() / 2;
        page.pointerDown(x, y, 0, 0);
        page.pointerUp(x, y, 0, 0);
        page.layout();
    }

    @Test void eachInputMayEmitOnlyOnceAndPreviewSuppressionSurvivesClose() {
        var calls = new ArrayList<>();
        var services = SoundSettings.panel();
        boolean[] preview = {false};
        var gate = new PanelAudio(services.library, services.settings, t -> {}, calls::add, t -> {}, () -> preview[0], t -> true);
        gate.click();
        assertTrue(calls.isEmpty());
        for (int i = 0; i < 10; i++) {
            gate.beginInput();
            gate.click();
            gate.click();
        }
        assertEquals(10, calls.size());
        preview[0] = true;
        gate.beginInput();
        preview[0] = false;
        gate.click();
        assertEquals(10, calls.size());
    }

    @Test void repeatedSliderStepsShareAGestureWithoutClickOrPreviewLeakage() {
        var services = SoundSettings.panel();
        boolean[] preview = {true};
        var gate = new PanelAudio(services.library, services.settings, t -> {}, t -> fail("extra click"),
                t -> {}, () -> preview[0], t -> true);
        gate.beginInput();
        preview[0] = false;
        assertFalse(gate.slider());
        gate.beginInput();
        assertTrue(gate.slider());
        assertTrue(gate.slider());
        gate.click();
        gate.close();
        assertFalse(gate.slider());
    }

    @Test void pageSeparatesSliderStepsFromClicks() {
        var cfg = new ModConfig().clickGuiSounds;
        cfg.enabled = false;
        cfg.volume = .25f;
        var child = new SliderSetting("Volume", 0, 100, () -> cfg.volume * 100, value -> cfg.volume = (float)value/100, "%.0f", 1);
        var group = new GroupSetting("Interface", () -> cfg.enabled, v -> cfg.enabled = v, List.of(child));
        var feature = new Module("test", "test", Category.RENDER, () -> true, v -> fail(), List.of(group));
        var page = new SettingsPage(feature, Ui2Theme.palette(), 720, 500, 660,
                (text, width) -> new Size(text.length() * 9, 18), null, null);
        int[] clicks = {0};
        page.clickFeedback(() -> clicks[0]++);
        int[] steps = {0};
        page.sliderFeedback(() -> ++steps[0] > 0);
        page.layout();
        assertNotNull(find(page.root(), Slider.class));
        click(page, Switch.class);
        assertTrue(cfg.enabled);
        click(page, Slider.class);
        assertEquals(1, steps[0]);
        assertEquals(1, clicks[0]);
        assertNotNull(find(page.root(), Slider.class));
        page.rebuild();
        page.layout();
        click(page, Switch.class);
        assertEquals(2, clicks[0]);
        assertFalse(cfg.enabled);
    }

    @Test void interfacePreviewReadsLiveGainEvenWithAutomaticFeedbackDisabled() {
        var cfg = new ModConfig().clickGuiSounds;
        cfg.enabled = false;
        var group = SoundSettings.panel().settings.apply(cfg);
        var sound = (SoundSetting) group.children().get(2);
        var preview = sound.newPreview();
        cfg.volume = 0f;
        try {
            preview.toggle(sound.value());
            assertEquals(SoundBrowser.Indicator.ERROR, preview.indicator(sound.value()));
            assertEquals(dev.skypocket.i18n.Localization.tr("界面或游戏音量已静音"), preview.message(sound.value()));
            assertFalse(cfg.enabled);
        } finally {
            preview.stop();
        }
    }

    @Test void alwaysVisibleCuesAndDefaultsUseSeparateConfig() {
        var live = new ModConfig();
        var services = SoundSettings.panel();
        var rows = SettingDefaults.build(live, cfg -> PanelSettings.rows(cfg, () -> fail("drawer"), services));
        var group = (GroupSetting) rows.stream().filter(s -> s.label().equals("界面交互音效")).findFirst().orElseThrow();
        assertTrue(group.switchValue());
        assertEquals(10, group.children().size());
        var slider = (SoundSetting) group.children().get(8);
        assertEquals("滑条音效", slider.label());
        slider.select("step.mp3");
        ((SliderSetting) group.children().get(9)).setValue(1.25);
        assertEquals("step.mp3", live.clickGuiSounds.slider.sound);
        assertEquals(1.25f, live.clickGuiSounds.slider.pitch);
        var click = (SoundSetting) group.children().get(5);
        assertEquals("点击音效", click.label());
        click.select("tap.mp3");
        assertEquals("tap.mp3", live.clickGuiSounds.click.sound);
        var sound = (SoundSetting) group.children().get(2);
        assertEquals("打开音效", sound.label());
        assertNotSame(sound.newPreview(), sound.newPreview());
        sound.select("new.mp3");
        group.toggleSwitch();
        ((SliderSetting) group.children().getFirst()).setValue(65);
        ((SliderSetting) group.children().get(3)).setValue(1.5);
        assertFalse(live.clickGuiSounds.enabled);
        assertEquals(.65f, live.clickGuiSounds.volume);
        assertEquals(1.5f, live.clickGuiSounds.open.pitch);
        assertEquals("new.mp3", live.clickGuiSounds.open.sound);
        new SettingDefaults(rows).restore();
        assertTrue(live.clickGuiSounds.enabled);
        assertEquals("skypocket:builtin.button_click", click.value());
        assertEquals("skypocket:builtin.slider_tick", slider.value());
        assertEquals(1f, live.clickGuiSounds.slider.pitch);
        assertEquals(.5f, live.clickGuiSounds.volume);
        assertEquals(1f, live.clickGuiSounds.open.pitch);
        assertEquals("skypocket:builtin.menu_open", sound.value());
    }

    @Test void resetOnlySignalsWhenConfirmedAndValuesActuallyChanged() {
        var live = new ModConfig();
        var rows = SettingDefaults.build(live, cfg -> List.of(
                new SliderSetting("Opacity", 0, 255, () -> cfg.clickGuiBackgroundAlpha,
                        v -> cfg.clickGuiBackgroundAlpha = (int)v, "%.0f", 1)));
        var reset = new PageReset(new SettingDefaults(rows));
        assertFalse(reset.click(0));
        assertFalse(reset.click(1));
        live.clickGuiBackgroundAlpha = 15;
        assertFalse(reset.click(2));
        assertTrue(reset.click(3));
        assertEquals(255, live.clickGuiBackgroundAlpha);
    }

    @Test void actionButtonUsesFeedbackOnlyInBoundPageAndSurvivesRebuild() {
        int[] count = {0};
        var feature = new Module("test", "test", Category.RENDER, () -> true, v -> fail(),
                List.of(new dev.skypocket.gui.setting.ActionSetting("Action", "Do", () -> {})));
        var page = new SettingsPage(feature, Ui2Theme.palette(), 720, 500, 660,
                (text, width) -> new Size(text.length() * 9, 18), null, null);
        page.layout();
        click(page, Button.class);
        page.clickFeedback(() -> count[0]++);
        click(page, Button.class);
        click(page, Button.class);
        assertEquals(2, count[0]);
    }
}
