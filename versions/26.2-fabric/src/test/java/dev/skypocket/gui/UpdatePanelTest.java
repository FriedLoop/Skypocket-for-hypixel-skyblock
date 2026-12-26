package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.*;
import dev.skypocket.i18n.Localization;
import dev.skypocket.ui.Rect;
import dev.skypocket.update.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateState.*;
import static org.junit.jupiter.api.Assertions.*;

class UpdatePanelTest {
    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private final String language = ConfigManager.get().language;

    @AfterEach void restore() { ConfigManager.get().language = language; }

    private static UpdateState state(Phase phase, Status status) {
        var version = UpdateVersion.parse("0.6.1");
        var build = new UpdateManifest.Build(UpdateVersion.parse("0.19.3"), 25, 123L);
        var candidate = new Candidate(new UpdateManifest.Release(version, "v0.6.1", NOW, Map.of("26.2", build)), build);
        var result = new Result(status, candidate, Platform.CURSEFORGE, candidate, null, null);
        return new UpdateState(phase, result, NOW, null, Failure.NONE, false);
    }

    @Test void quickOffOnClearsPendingImmediatelyOnlyForTheLiveConfiguration() {
        var config = ConfigManager.get().updateCheckBlock;
        boolean original = config.postUpdateNotification;
        try {
            config.postUpdateNotification = true;
            var calls = new java.util.concurrent.atomic.AtomicInteger();
            var toggle = (BooleanSetting) new UpdatePanel(ConfigManager.get()).postUpdateNotification(calls::incrementAndGet);
            toggle.toggle();
            assertEquals(1, calls.get());
            toggle.toggle();
            assertTrue(config.postUpdateNotification);
            var defaults = (BooleanSetting) new UpdatePanel(new ModConfig()).postUpdateNotification(calls::incrementAndGet);
            defaults.toggle();
            assertEquals(1, calls.get());
        } finally {
            config.postUpdateNotification = original;
        }
    }

    @Test void everyOptionRoundTripsThroughConfigAndMatchesLocalizedDetails() {
        var cfg = new ModConfig();
        var prefs = cfg.updateCheckBlock;
        var panel = new UpdatePanel(cfg);
        var channels = (DropdownSetting) panel.channel();
        var platforms = (DropdownSetting) panel.platform();
        prefs.channel = null;
        prefs.platform = "unknown";
        assertEquals("测试版", channels.value());
        assertEquals("自动", platforms.value());
        for (var lang : List.of("zh_cn", "en_us")) {
            ConfigManager.get().language = lang;
            for (var channel : UpdateVersion.Channel.values()) for (var platform : Platform.values()) {
                channels.select(UpdatePanel.channelLabel(channel));
                platforms.select(UpdatePanel.platformLabel(platform));
                prefs.sanitize();
                assertEquals(channel, UpdateVersion.Channel.fromKey(prefs.channel));
                assertEquals(platform, Platform.fromKey(prefs.platform));
                var view = UpdateDetails.build("v0.6.0", "26.2", prefs.channel, prefs.platform, null, null, null, NOW, false);
                assertTrue(view.lines().stream().anyMatch(line -> line.contains(Localization.tr(channels.value()))
                        && line.contains(Localization.tr(platforms.value()))));
            }
        }
    }

    @Test void markerRequiresFreshAvailableResult() {
        ConfigManager.get().language = "en_us";
        for (var phase : Phase.values()) {
            for (var status : Status.values()) {
                var state = state(phase, status);
                assertEquals(phase == Phase.SUCCESS && status == Status.AVAILABLE, state.available());
                assertTrue(UpdatePanel.summary(state).chars().noneMatch(c -> c >= 0x4e00 && c <= 0x9fff));
            }
        }
        assertTrue(UpdatePanel.summary(state(Phase.SUCCESS, Status.AVAILABLE)).contains("v0.6.1 · CurseForge"));
        ConfigManager.get().language = "zh_cn";
        assertTrue(UpdatePanel.summary(state(Phase.SUCCESS, Status.WAITING)).contains("等待 CurseForge 同步"));
    }

    @Test void rateLimitKeepsItsMessageAndDisablesRetryUntilTheServerDeadline() {
        var limited = new UpdateState(Phase.FAILED, null, null, null, Failure.RATE_LIMIT, false);
        var deadline = NOW.plusSeconds(20);
        for (String lang : List.of("zh_cn", "en_us")) {
            ConfigManager.get().language = lang;
            var view = UpdatePanel.panelView(limited, deadline, NOW);
            String message = lang.equals("en_us") ? "Too many requests" : "请求过于频繁";
            assertTrue(view.detail().contains(message));
            assertEquals(lang.equals("en_us") ? "Retry Later" : "稍后重试", view.button());
            var details = UpdateDetails.build("v0.6.0", "26.3", "beta", "auto", limited, deadline, null, NOW, false);
            assertTrue(details.heading().contains(message));
            assertTrue(details.lines().stream().anyMatch(line ->
                    line.contains(lang.equals("en_us") ? "Retry after" : "可重试时间")));
            var halfway = UpdatePanel.panelView(limited, deadline, NOW.plusSeconds(10));
            assertEquals("10s", halfway.button());
            assertFalse(halfway.enabled());
            assertTrue(UpdatePanel.panelView(limited, deadline, deadline).enabled());
        }
    }

    @Test void disabledServiceCooldownAndFailuresHaveDistinctFeedback() {
        ConfigManager.get().language = "en_us";
        assertFalse(UpdatePanel.present(null, null, NOW).enabled());
        assertFalse(UpdatePanel.present(state(Phase.UNKNOWN_VERSION, Status.CURRENT), null, NOW).enabled());
        var checking = UpdatePanel.present(state(Phase.CHECKING, Status.CURRENT), NOW.plusSeconds(10), NOW);
        assertFalse(checking.enabled());
        assertEquals("Checking…", checking.button());
        var success = state(Phase.SUCCESS, Status.CURRENT);
        assertEquals("10s", UpdatePanel.present(success, NOW.plusSeconds(10), NOW).button());
        assertFalse(UpdatePanel.present(success, NOW.plusMillis(1), NOW).enabled());
        assertTrue(UpdatePanel.present(success, NOW, NOW).enabled());
        for (Failure failure : Failure.values()) {
            var failed = new UpdateState(Phase.FAILED, success.result(), NOW, null, failure, true);
            var view = UpdatePanel.present(failed, null, NOW);
            assertEquals("Retry", view.button());
            assertFalse(view.detail().contains("Up to date"));
            assertTrue(view.detail().contains("Last checked"));
            assertTrue(view.detail().contains("Cache write failed"));
            assertEquals("Retry Later", UpdatePanel.present(failed, NOW.plusSeconds(20), NOW).button());
        }
    }

    @Test void settingsAreLocalizedAndResetPreservesIgnore() {
        ConfigManager.get().language = "en_us";
        var cfg = new ModConfig();
        var prefs = cfg.updateCheckBlock;
        prefs.ignoredVersion = "0.6.1";
        var rows = SettingDefaults.build(cfg, c -> PanelSettings.rows(c, () -> fail(), () -> fail(), () -> fail()));
        int first = rows.stream().map(Setting::label).toList().indexOf("更新");
        assertTrue(first > 0);
        assertEquals("性能", rows.get(first + 7).label());
        var group = rows.subList(first, first + 7);
        for (var row : group) {
            if (row.label() != null) assertFalse(Localization.english(row.label()).isBlank());
            if (row.hint() != null) assertFalse(Localization.english(row.hint()).isBlank());
        }
        var channel = (DropdownSetting) group.get(2);
        var platform = (DropdownSetting) group.get(3);
        assertEquals(List.of("Stable", "Beta", "Alpha"), channel.options().stream().map(Localization::tr).toList());
        assertEquals(List.of("Auto", "CurseForge", "GitHub"), platform.options().stream().map(Localization::tr).toList());
        channel.select("实验版");
        platform.select("GitHub");
        assertEquals("alpha", prefs.channel);
        assertEquals("github", prefs.platform);
        for (int i : List.of(1, 4, 5)) ((BooleanSetting) group.get(i)).toggle();
        assertFalse(prefs.enabled || prefs.chatNotification || prefs.postUpdateNotification);
        var check = (ActionSetting) group.getLast();
        assertNotNull(check.description());
        assertFalse(check.enabled());
        assertEquals("Check Now", check.text());
        new SettingDefaults(group).restore();
        assertEquals("beta", prefs.channel);
        assertEquals("auto", prefs.platform);
        assertTrue(prefs.enabled && prefs.chatNotification && prefs.postUpdateNotification);
        assertEquals("0.6.1", prefs.ignoredVersion);
    }

    @Test void versionTargetStaysWithinTitleArea() {
        Rect bounds = new Rect(78, 42, 112, 21);
        assertTrue(PanelInput.overVersion(bounds, 78, 42));
        assertTrue(PanelInput.overVersion(bounds, 189, 62));
        assertFalse(PanelInput.overVersion(bounds, 190, 62));
        assertFalse(PanelInput.overVersion(bounds, 78, 41));
        assertFalse(PanelInput.overVersion(new Rect(0, 0, 1000, 1000), PanelGeometry.SIDEBAR_W, 50));
        assertFalse(PanelInput.overVersion(Rect.ZERO, 0, 0));
    }

    @Test void titleJumpRevealsTheUpdateGroup() {
        ConfigManager.get().language = "en_us";
        var panel = new UpdatePanel(new ModConfig());
        var header = new Header(UpdatePanel.HEADER, "Updates");
        var toggle = panel.automatic();
        List<Setting> rows = List.of(new V2CustomSetting(650, (row, palette) -> {}), header,
                toggle, panel.channel(), panel.platform(), panel.check(() -> fail(), () -> fail()), new V2CustomSetting(500, (row, palette) -> {}));
        var module = new Module("__settings", "Settings", Category.HUD, () -> true, ignored -> {}, rows);
        var page = new SettingsPage(module, Ui2Theme.palette(), 920, 350, 860,
                (text, width) -> new dev.skypocket.ui.Size(text.length() * 9, 18));
        page.layout();
        PanelSettings.focusUpdates(page, rows);
        assertTrue(page.scrollOffset() > 500);
        assertTrue(java.util.stream.IntStream.range(0, 150).anyMatch(y -> page.hintAt(120, y) == toggle));
    }
}
