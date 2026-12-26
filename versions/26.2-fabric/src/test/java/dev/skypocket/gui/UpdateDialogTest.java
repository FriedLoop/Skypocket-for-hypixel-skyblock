package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.update.*;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.*;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static dev.skypocket.gui.UpdateDetails.Kind.*;
import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateState.*;
import static org.junit.jupiter.api.Assertions.*;

class UpdateDialogTest {
    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");
    private final String language = ConfigManager.get().language;

    @AfterEach void restoreLanguage() { ConfigManager.get().language = language; }

    private static UpdateManifest.Release release(String version, Long file) {
        var build = new UpdateManifest.Build(UpdateVersion.parse("0.20.0"), 25, file);
        return new UpdateManifest.Release(UpdateVersion.parse(version), "v" + version, NOW, Map.of("26.3", build));
    }

    private static UpdateState resolveFor(String ignored, UpdateManifest.Release... releases) {
        var result = resolve(new UpdateManifest(1, NOW, List.of(releases)),
                new Environment(UpdateVersion.parse("0.6.0"), "26.3", UpdateVersion.parse("0.20.0"), 25),
                new Preferences(UpdateVersion.Channel.BETA, Platform.AUTO,
                        ignored == null ? null : UpdateVersion.parse(ignored)), NOW);
        return new UpdateState(Phase.SUCCESS, result, NOW, null, Failure.NONE, false);
    }

    private static UpdateDetails model(UpdateState state) {
        return UpdateDetails.build("v0.6.0", "26.3", "beta", "auto", state, null, "v0.6.0", NOW, false);
    }

    private static UpdateDetails.Action action(UpdateDetails model, UpdateDetails.Kind kind) {
        return model.actions().stream().filter(a -> a.kind() == kind).findFirst().orElseThrow();
    }

    @Test void simultaneousRecommendationAndWaitingShowBothButOnlyIgnoreTheRecommendation() {
        ConfigManager.get().language = "en_us";
        var state = resolveFor(null, release("0.6.1", 123L), release("0.6.2-beta.1", null));
        var details = model(state);
        assertTrue(details.heading().contains("0.6.1"));
        assertTrue(details.lines().stream().anyMatch(s -> s.contains("0.6.2-beta.1")));
        assertTrue(details.lines().stream().anyMatch(s -> s.contains("12h")));
        assertEquals("0.6.1", action(details, IGNORE).target().toString());
        assertTrue(details.actions().stream().allMatch(a -> a.link() == null));
        assertFalse(action(details, DOWNLOAD).enabled());
        var row = UpdatePanel.panelView(state, NOW.plusSeconds(10), NOW);
        assertTrue(row.details() && row.enabled());
        assertEquals("View Update", row.button());
        assertFalse(details.toString().matches(".*[一-鿿].*"));
        ConfigManager.get().language = "zh_cn";
        assertEquals("忽略此版本", action(model(state), IGNORE).caption());
    }

    @Test void failedIgnoreAndRestoreKeepTheActionAndWarnOnlyWhileUnsavedInBothLanguages() {
        var target = UpdateVersion.parse("0.6.1");
        for (var lang : List.of("zh_cn", "en_us")) {
            ConfigManager.get().language = lang;
            String warning = lang.equals("zh_cn") ? "保存失败" : "Couldn't save";
            assertTrue(UpdateChat.ignoreFeedback(target, false).contains(warning));
            assertFalse(UpdateChat.ignoreFeedback(target, true).contains(warning));
            for (boolean ignored : List.of(true, false)) {
                var state = resolveFor(ignored ? "0.6.1" : null, release("0.6.1", 123L));
                var view = UpdateDetails.build("v0.6.0", "26.3", "beta", "auto", state, null, "v0.6.0", NOW, true);
                assertTrue(view.lines().get(1).contains(warning));
                assertEquals(target, action(view, ignored ? RESTORE : IGNORE).target());
                assertFalse(model(state).lines().stream().anyMatch(line -> line.contains(warning)));
            }
        }
    }

    @Test void waitingRespectsFixedPlatformAndCountdown() {
        ConfigManager.get().language = "en_us";
        var state = resolveFor(null, release("0.6.1", null));
        assertFalse(action(model(state), DOWNLOAD).enabled());
        var fixed = UpdateDetails.build("v0.6.0", "26.3", "beta", "curseforge", state, null, null, NOW, false);
        assertTrue(fixed.lines().stream().anyMatch(s -> s.contains("No fallback")));
        assertFalse(fixed.actions().stream().anyMatch(a -> a.kind() == DOWNLOAD));
        assertTrue(UpdatePanel.panelView(state, null, NOW).details());
    }

    @Test void onlyKnownPublishedInstalledTagProvidesAnExternalLink() {
        var state = resolveFor(null, release("0.6.0", 123L));
        assertEquals("https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases/tag/v0.6.0",
                action(model(state), LOG).link().toString());
        for (String tag : new String[]{null, "v0.6.1", "https://example.org"}) {
            var details = UpdateDetails.build("v0.6.0", "26.3", "beta", "auto", state, null, tag, NOW, false);
            assertTrue(details.actions().stream().allMatch(a -> a.link() == null));
        }
        assertFalse(action(model(null), CHECK).enabled());
    }

    @Test void failureAndCheckingCanNeverActOnHistory() {
        var state = resolveFor(null, release("0.6.1", 123L));
        for (var phase : List.of(Phase.CHECKING, Phase.FAILED, Phase.UNCHECKED)) {
            var stale = new UpdateState(phase, state.result(), NOW, null, Failure.RATE_LIMIT, true);
            var details = UpdateDetails.build("v0.6.0", "26.3", "beta", "auto", stale, NOW.plusSeconds(20), null, NOW, false);
            assertEquals(1, details.actions().size());
            assertFalse(action(details, CHECK).enabled());
            assertFalse(UpdatePanel.panelView(stale, null, NOW).details());
            assertTrue(details.lines().stream().anyMatch(s -> s.contains("0.6.1")));
        }
    }

    private static MouseButtonEvent button(int code) {
        return new MouseButtonEvent(0, 0, new MouseButtonInfo(code, 0));
    }

    @Test void platformEscapeClosesEvenWithoutFocusOrAnActiveService() {
        var dialog = new UpdateDialog();
        dialog.open(model(null));
        var escape = new KeyEvent(KEY_ESCAPE, 0, 0);
        var action = dialog.key(escape);
        assertNotNull(action);
        assertEquals(CLOSE, action.kind());
    }

    @Test void platformLeftClickActivatesExactlyTheHoveredControl() {
        var dialog = new UpdateDialog();
        dialog.open(model(resolveFor(null, release("0.6.1", 123L))));
        for (var target : dialog.targets()) {
            float x = target.box().x() + 5, y = target.box().y() + 5;
            for (int code : new int[]{MOUSE_BUTTON_RIGHT, MOUSE_BUTTON_MIDDLE, MOUSE_BUTTON_LEFT}) {
                var event = button(code);
                dialog.down(x, y, event);
                var action = dialog.up(x, y, event);
                assertEquals(code == MOUSE_BUTTON_LEFT && target.action().enabled() ? target.action() : null, action);
            }
        }
    }

    @Test void stalePressCannotIgnoreAnotherVersionAndRestoreTargetsExactVersion() {
        var dialog = new UpdateDialog();
        dialog.open(model(resolveFor(null, release("0.6.1", 100L))));
        var box = dialog.targets().stream().filter(t -> t.action().kind() == IGNORE).findFirst().orElseThrow().box();
        dialog.down(box.x(), box.y(), button(MOUSE_BUTTON_LEFT));
        dialog.update(model(resolveFor(null, release("0.6.2", 110L))));
        assertNull(dialog.up(box.x(), box.y(), button(MOUSE_BUTTON_LEFT)));
        var ignored = resolveFor("0.6.2", release("0.6.2", 110L));
        assertFalse(ignored.available());
        dialog.update(model(ignored));
        dialog.down(box.x(), box.y(), button(MOUSE_BUTTON_LEFT));
        var restore = dialog.up(box.x(), box.y(), button(MOUSE_BUTTON_LEFT));
        assertEquals(RESTORE, restore.kind());
        assertEquals("0.6.2", restore.target().toString());
        assertTrue(resolveFor("0.6.2", release("0.6.3", 120L)).available());
    }

    @Test void keyboardSkipsDisabledActionsAndOutsideClickRequiresMatchingRelease() {
        var dialog = new UpdateDialog();
        dialog.open(model(null));
        ConfigManager.get().language = "en_us";
        var gear = dialog.targets().getFirst().box();
        assertEquals("Update Settings", dialog.hint(gear.x(), gear.y()));
        dialog.key(new KeyEvent(KEY_TAB, 0, MOD_SHIFT));
        assertEquals(CLOSE, dialog.key(new KeyEvent(KEY_RETURN, 0, 0)).kind());
        dialog.key(new KeyEvent(KEY_TAB, 0, 0));
        assertNull(dialog.key(new KeyEvent(KEY_3, 0, 0)));
        assertEquals(SETTINGS, dialog.key(new KeyEvent(KEY_SPACE, 0, 0)).kind());
        assertEquals(CLOSE, dialog.key(new KeyEvent(KEY_ESCAPE, 0, 0)).kind());
        dialog.down(0, 0, button(MOUSE_BUTTON_LEFT));
        assertNull(dialog.up(UpdateDialog.BOX.x(), UpdateDialog.BOX.y(), button(MOUSE_BUTTON_LEFT)));
        dialog.down(0, 0, button(MOUSE_BUTTON_LEFT));
        assertEquals(CLOSE, dialog.up(0, 0, button(MOUSE_BUTTON_LEFT)).kind());
    }

    @Test void expandedDialogCentersBothRowsWithinThePanel() {
        var box = UpdateDialog.BOX;
        assertEquals(720f, box.width());
        assertEquals(448f, box.height());
        assertEquals(PanelGeometry.PANEL_W, box.x() + box.right());
        assertEquals(PanelGeometry.PANEL_H, box.y() + box.bottom());
        var dialog = new UpdateDialog();
        dialog.open(model(resolveFor(null, release("0.6.1", 123L))));
        for (var target : dialog.targets()) {
            var b = target.box();
            assertTrue(b.x() > box.x() && b.right() < box.right());
            assertTrue(b.y() > box.y() && b.bottom() < box.bottom());
            for (var other : dialog.targets()) {
                var c = other.box();
                if (other != target) assertTrue(b.right() <= c.x() || b.bottom() <= c.y()
                        || c.right() <= b.x() || c.bottom() <= b.y());
            }
        }
    }

    @Test void scrollingReachesLastLineAndLeavesControlsFixed() {
        var dialog = new UpdateDialog();
        var lines = new ArrayList<String>();
        var painter = new UiPainter() {
            public void fill(Rect r, int color) {}
            public void outline(Rect r, int color) {}
            public void text(String text, float x, float y, int color) { lines.add(text); }
            public float textWidth(String text) { return text.length() * 9; }
            public float lineHeight() { return 18; }
            public void pushClip(Rect r) {}
            public void popClip() {}
        };
        dialog.open(new UpdateDetails("head", Collections.nCopies(24, "body"), model(null).actions()));
        var buttons = dialog.targets();
        dialog.paint(painter, 0, 0);
        assertTrue(lines.contains("head"));
        lines.clear();
        dialog.key(new KeyEvent(KEY_DOWN, 0, 0));
        dialog.paint(painter, 0, 0);
        assertFalse(lines.contains("head"));
        dialog.key(new KeyEvent(KEY_UP, 0, 0));
        dialog.paint(painter, 0, 0);
        assertTrue(lines.contains("head"));
        lines.clear();
        dialog.scroll(100);
        dialog.paint(painter, 0, 0);
        assertFalse(lines.contains("head"));
        assertEquals(11, Collections.frequency(lines, "body"));
        assertEquals(buttons, dialog.targets());
    }
}
