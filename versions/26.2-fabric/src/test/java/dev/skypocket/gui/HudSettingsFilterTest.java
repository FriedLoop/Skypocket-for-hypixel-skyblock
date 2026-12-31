package dev.skypocket.gui;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.modules.*;
import dev.skypocket.gui.setting.*;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Text;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.widget.Card;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.ui.widget.Dropdown;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HudSettingsFilterTest {
    private final ModConfig cfg = new ModConfig();

    private List<Setting> rows(FeatureModule module) {
        return SettingDefaults.build(cfg, module::buildSettings);
    }

    private SettingsPage page(Feature feature, String hud) {
        return new SettingsPage(feature, Ui2Theme.palette(), 720, 300, 660,
                (text, max) -> new Size(text.length() * 9, 18), hud, null);
    }

    private Feature module(FeatureModule source) {
        return new Module(source.id(), source.name(), source.category(), () -> true, ignored -> {}, rows(source));
    }

    @Test void sectionHeadingWrapsAboveIndentedRowsAndLeavesSwitchClear() {
        var group = new GroupSetting("An unusually long section heading for a narrow HUD card",
                () -> true, v -> {}, List.of(new BooleanSetting("Example", () -> false, v -> {})))
                .subtitle("A longer explanation that should fit on multiple lines in the narrow view");
        Feature feature = new Module("layout", "Layout", Category.HUD, () -> true, v -> {}, List.of(group));
        var page = new SettingsPage(feature, Ui2Theme.palette(), 720, 500, 660,
                (text, max) -> new Size(text.length() * 9, 18));
        for (int width : List.of(720, 440)) {
            page.resizeHud(width, 500);
            page.layout();
            var scroll = assertInstanceOf(ScrollView.class, page.root().children().getFirst());
            var card = assertInstanceOf(Card.class, scroll.children().getFirst().children().getFirst());
            var header = card.children().getFirst();
            var toggle = header.children().getLast();
            var row = card.children().getLast().children().getFirst();
            var title = assertInstanceOf(Text.class, header.children().getFirst());
            assertEquals(TextWeight.SEMIBOLD, title.weight());
            assertTrue(title.fontScale() > 1);
            assertTrue(row.visualX() + 11 - title.visualX() >= (width == 720 ? 20 : 11));
            assertEquals(toggle.visualX() + toggle.bounds().width(), row.visualX() + row.bounds().width(), 0.01);
            float bottom = header.visualY();
            int titles = 0, descriptions = 0;
            for (var child : header.children()) {
                if (!(child instanceof Text line)) continue;
                assertTrue(line.visualY() >= bottom);
                assertEquals(title.visualX(), line.visualX(), 0.01);
                assertTrue(line.visualX() + line.value().length() * 9 * line.fontScale() < toggle.visualX());
                bottom = line.visualY() + line.bounds().height();
                if (line.weight() == TextWeight.SEMIBOLD) titles++;
                else {
                    assertTrue(line.fontScale() < 1);
                    descriptions++;
                }
            }
            assertTrue(row.visualY() >= bottom + 10);
            if (width == 440) assertTrue(titles > 1 && descriptions > 1);
        }
    }

    @Test void hudControlsShareTheTitleRowAndClickAtTheirDrawnPosition() {
        var feature = module(new ClockFeature());
        var clock = new HudEditorLauncher.Target("CLOCK", "Clock", true);
        var other = new HudEditorLauncher.Target("OTHER", "Other", true);
        var hidden = new HudEditorLauncher.Target("CLOCK", "Clock", false);
        var opened = new java.util.ArrayList<String>();
        try {
            for (var targets : List.of(List.of(clock), List.of(clock, other), List.of(hidden),
                    List.<HudEditorLauncher.Target>of())) {
                HudEditorLauncher.install((parent, module, target) -> null, f -> targets);
                var view = new SettingsPage(feature, Ui2Theme.palette(), 1060, 450, 1002,
                        (text, max) -> new Size(text.length() * 9, 18), null, opened::add);
                view.layout();
                var elements = view.root().children();
                var title = assertInstanceOf(Text.class, elements.getFirst());
                assertTrue(title.fontScale() > 1.2f);
                assertEquals(TextWeight.SEMIBOLD, title.weight());
                var scroll = assertInstanceOf(ScrollView.class, elements.get(targets.isEmpty() ? 1 : 2));
                assertEquals(SettingsPage.HEADER_HEIGHT, scroll.visualY(), 0.01f);
                if (targets.isEmpty()) continue;
                var control = elements.get(1);
                assertEquals(title.visualY() + title.bounds().height() / 2,
                        control.visualY() + control.bounds().height() / 2, 0.01f);
                assertTrue(title.visualX() + title.bounds().width() < control.visualX());
                if (targets.size() > 1) assertInstanceOf(Dropdown.class, control);
                else if (!targets.getFirst().visible()) assertInstanceOf(Text.class, control);
                else {
                    assertInstanceOf(Button.class, control);
                    float x = control.visualX() + 20, y = control.visualY() + 20;
                    view.pointerDown(x, y, 0, 0);
                    view.pointerUp(x, y, 0, 0);
                    assertEquals(List.of("CLOCK"), opened);
                }
            }
        } finally {
            HudEditorLauncher.install((parent, module, target) -> null, f -> List.of());
        }
    }

    @Test void commissionsShowOneScrollViewAtBothEntrances() {
        Feature feature = module(new CommissionsFeature());
        for (SettingsPage view : List.of(page(feature, null), page(feature, "COMMISSION"))) {
            view.layout();
            assertInstanceOf(ScrollView.class, view.root().children().getFirst());
        }
        assertEquals(feature.settings(), HudSettingsFilter.forTarget(feature.settings(), "COMMISSION"));
    }

    @Test void moduleKeepsOriginalDeclarationsAndOrder() {
        for (FeatureModule module : List.of(new StatsDisplayFeature(), new BlockOutlineFeature(),
                new MiningAbilityReminderFeature(), new DayCountFeature())) {
            var rows = rows(module);
            assertSame(rows, HudSettingsFilter.forTarget(rows, null));
        }
    }

    @Test void searchFindsColorAndBehaviorInOneView() {
        var feature = module(new CommissionsFeature());
        var view = page(feature, null);
        var hit = SearchResult.find(List.of(feature), "挖矿委托 完成颜色").stream()
                .filter(r -> r.setting() != null && r.setting().label().equals("完成颜色")).findFirst().orElseThrow();
        view.focusSetting(hit.setting());
        float end = view.scrollOffset();
        assertTrue(end > 0);
        view.focusSetting(feature.settings().get(1));
        assertTrue(view.scrollOffset() < end);
    }

    @Test void singleResetIncludesBehaviorAndColorsButProtectsPositionAndModule() {
        var c = cfg.commissionsBlock;
        c.commissionsEnabled = c.commissionsHideDone = true;
        c.commissionsScale = 4;
        c.commissionsX = 145;
        var settings = HudSettingsFilter.forTarget(rows(new CommissionsFeature()), "COMMISSION");
        new SettingDefaults(settings).restore();
        assertFalse(c.commissionsHideDone);
        assertEquals(1, c.commissionsScale);
        assertTrue(c.commissionsEnabled);
        assertEquals(145, c.commissionsX);
    }

    @Test void groupedRowsKeepOnlyTheMatchingHudAndSwitch() {
        var c = cfg.miningAbilityReminderBlock;
        c.miningAbilityCooldownEnabled = c.miningAbilityAlertEnabled = false;
        c.miningAbilityScale = c.miningAbilitySubtitleScale = 2;
        c.miningAbilityReminderPitch = 1.5f;
        var rows = rows(new MiningAbilityReminderFeature());
        var alert = HudSettingsFilter.forTarget(rows, "MINING_ABILITY_SUBTITLE");
        assertEquals(List.of(rows.getLast()), alert);
        var group = assertInstanceOf(GroupSetting.class, alert.getFirst());
        assertTrue(group.hasSwitch());
        new SettingDefaults(alert).restore();
        assertEquals(1, c.miningAbilitySubtitleScale);
        assertEquals(2, c.miningAbilityScale);
        assertEquals(1, c.miningAbilityReminderPitch);
        assertTrue(c.miningAbilityAlertEnabled);
        assertFalse(c.miningAbilityCooldownEnabled);
    }

    @Test void sharedRadarAppearanceDoesNotResetCombatOrWorldEffects() {
        var radar = cfg.slayerRadarBlock;
        radar.autoCenter = false;
        radar.x = 193;
        var blaze = cfg.blazeSlayerHelperBlock;
        blaze.center = false;
        blaze.markerColor = 123;
        blaze.radar = true;
        for (FeatureModule module : List.of(new WolfSlayerHelperFeature(), new SpiderSlayerHelperFeature(),
                new EndermanSlayerHelperFeature(), new BlazeSlayerHelperFeature())) {
            var settings = HudSettingsFilter.forTarget(rows(module), "ENDERMAN_SLAYER_RADAR");
            assertEquals(1, settings.size());
            assertEquals("Boss 雷达", settings.getFirst().label());
            radar.radius = 24;
            var defaults = new SettingDefaults(settings);
            assertTrue(defaults.shared());
            defaults.restore();
            assertEquals(160, radar.radius);
            assertFalse(radar.autoCenter);
            assertEquals(193, radar.x);
            assertTrue(blaze.radar);
            assertFalse(blaze.center);
            assertEquals(123, blaze.markerColor);
        }
        var combat = HudSettingsFilter.forTarget(rows(new BlazeSlayerHelperFeature()), "BLAZE_COMBAT");
        assertFalse(new SettingDefaults(combat).shared());
        assertEquals("匕首提示", combat.getLast().label());
    }

    @Test void blazeCombatHudExposesOnlyDaggerAudio() {
        var combat = HudSettingsFilter.forTarget(rows(new BlazeSlayerHelperFeature()), "BLAZE_COMBAT");
        var dagger = (GroupSetting) combat.getLast();
        assertEquals(List.of("切换音效", "切换音量", "切换音高"),
                dagger.children().stream().skip(dagger.children().size() - 3).map(Setting::label).toList());
        var b = cfg.blazeSlayerHelperBlock;
        b.pitAudio.sound = "pit.mp3";
        b.pillarAudio.sound = "pillar.mp3";
        b.switchAudio.sound = "weapon.mp3";
        new SettingDefaults(combat).restore();
        assertEquals("skypocket:builtin.dagger_switch", b.switchAudio.sound);
        assertEquals("pit.mp3", b.pitAudio.sound);
        assertEquals("pillar.mp3", b.pillarAudio.sound);
    }

    @Test void blazeSearchEditsAndRestoresEachCueIndependently() {
        var feature = module(new BlazeSlayerHelperFeature());
        var b = cfg.blazeSlayerHelperBlock;
        b.enabled = true;
        b.x = 217;
        var cues = List.of(b.switchAudio, b.pillarAudio, b.pitAudio);
        int i = 0;
        for (String prefix : List.of("切换", "火柱", "火坑")) {
            var cue = cues.get(i++);
            var sound = (SoundSetting) SearchResult.find(List.of(feature), prefix + "音效").getFirst().setting();
            sound.select(prefix + ".mp3");
            var volume = (SliderSetting) SearchResult.find(List.of(feature), prefix + "音量").getFirst().setting();
            var pitch = (SliderSetting) SearchResult.find(List.of(feature), prefix + "音高").getFirst().setting();
            volume.setValue(i * 10);
            pitch.setValue(.5 + i * .1);
            assertEquals(prefix + ".mp3", cue.sound);
            assertEquals(i / 10f, cue.volume);
            assertEquals((float) (.5 + i * .1), cue.pitch);
        }
        assertTrue(SettingDefaults.restoreOne(SearchResult.find(List.of(feature), "火柱音效").getFirst().setting()));
        assertEquals("切换.mp3", b.switchAudio.sound);
        assertEquals("火坑.mp3", b.pitAudio.sound);
        assertEquals(.2f, b.pillarAudio.volume);
        assertEquals("skypocket:builtin.pillar_alert", b.pillarAudio.sound);
        new SettingDefaults(feature.settings()).restore();
        assertTrue(b.enabled);
        assertEquals(217, b.x);
        assertEquals("skypocket:builtin.fire_pit", b.pitAudio.sound);
        assertEquals(.65f, b.switchAudio.volume);
        assertEquals(1.8f, b.pillarAudio.pitch);
        assertEquals(.7f, b.pitAudio.pitch);
        assertFalse(b.switchSound || b.pitSound);
        assertTrue(b.pillarSound);
    }

    @Test void targetOwnershipIsIndependentOfTheLabel() {
        var row = new BooleanSetting("法力", () -> true, ignored -> {}).hudTargets("BAR_HEALTH");
        var rows = List.of(new Header("生命"), row);
        assertSame(row, HudSettingsFilter.forTarget(rows, "BAR_HEALTH").getLast());
        assertTrue(HudSettingsFilter.forTarget(rows, "BAR_MANA").isEmpty());
    }

    @Test void filteredGroupRetainsSwitchAndOnlyOwnedChildren() {
        var rows = SettingDefaults.build(cfg, config -> {
            var c = config.miningAbilityReminderBlock;
            return List.of(new GroupSetting("group", () -> c.miningAbilityAlertEnabled,
                    v -> c.miningAbilityAlertEnabled = v, List.of(
                    new BooleanSetting("mine", () -> c.miningAbilityCooldownEnabled,
                            v -> c.miningAbilityCooldownEnabled = v).hudTargets("A"),
                    new SliderSetting("other", 0.25, 6, () -> c.miningAbilitySubtitleScale,
                            v -> c.miningAbilitySubtitleScale = (float) v, "%.2f", 0.25).hudTargets("B"))));
        });
        var c = cfg.miningAbilityReminderBlock;
        c.miningAbilityAlertEnabled = c.miningAbilityCooldownEnabled = false;
        c.miningAbilitySubtitleScale = 3;
        var group = (GroupSetting) rows.getFirst();
        var filtered = HudSettingsFilter.forTarget(rows, "A");
        var result = assertInstanceOf(GroupSetting.class, filtered.getFirst());
        assertSame(group, result.source());
        assertTrue(result.hasSwitch());
        assertEquals(List.of(group.children().getFirst()), result.children());
        new SettingDefaults(filtered).restore();
        assertTrue(c.miningAbilityAlertEnabled);
        assertTrue(c.miningAbilityCooldownEnabled);
        assertEquals(3, c.miningAbilitySubtitleScale);
    }
}
