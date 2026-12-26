package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.update.*;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.*;

import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateState.*;
import static dev.skypocket.update.UpdateVersion.parse;
import static org.junit.jupiter.api.Assertions.*;

class UpdateChatTest {
    private final String language = ConfigManager.get().language;
    private final UpdateChat chat = new UpdateChat();

    @AfterEach void restore() { ConfigManager.get().language = language; }

    @Test void discardedChatMarkersArePrunedWithoutExpiringVisibleDuplicates() {
        var target = parse("0.6.1");
        var notice = new UpdateNotifications.Notice(parse("0.6.0"), false, target);
        var first = buttons(chat.message(notice, null)).getFirst();
        var second = buttons(chat.message(notice, null)).getFirst();
        assertEquals(first, second);
        assertNotSame(first, second);
        var discarded = new UpdateChat.Binding(new java.lang.ref.WeakReference<>(first), chat.lookup(first));
        var visible = new UpdateChat.Binding(new java.lang.ref.WeakReference<>(second), chat.lookup(second));
        var entries = new ArrayList<>(List.of(discarded, visible));
        discarded.marker().clear();
        UpdateChat.prune(entries);
        assertEquals(List.of(visible), entries);
        assertEquals(visible.action(), chat.lookup(second));
        assertNull(chat.lookup(null));
    }

    private List<ClickEvent> buttons(Component message) {
        return message.getSiblings().stream().map(c -> c.getStyle().getClickEvent()).filter(Objects::nonNull).toList();
    }

    @Test void combinedNoticeUsesLocalMarkersAndShowsInstalledBeforeAvailableInBothLanguages() {
        var notice = new UpdateNotifications.Notice(parse("0.6.0"), true, parse("0.6.1"));
        for (String language : List.of("zh_cn", "en_us")) {
            ConfigManager.get().language = language;
            var component = chat.message(notice, "v0.6.0");
            String text = component.getString();
            assertTrue(text.contains(language.equals("en_us") ? "Updated to 0.6.0" : "已更新至 0.6.0"));
            assertTrue(text.indexOf("0.6.0") < text.indexOf("0.6.1"));
            assertEquals(language.equals("zh_cn"), text.matches("(?s).*[一-鿿].*"));
            var events = buttons(component);
            assertEquals(List.of(UpdateChat.Kind.NOTES, UpdateChat.Kind.DETAILS, UpdateChat.Kind.IGNORE),
                    events.stream().map(event -> chat.lookup(event).kind()).toList());
            for (var event : events) {
                var marker = assertInstanceOf(ClickEvent.SuggestCommand.class, event);
                assertFalse(marker.command().startsWith("/"));
                assertNull(chat.lookup(new ClickEvent.SuggestCommand(marker.command())));
            }
        }
    }

    @Test void unverifiedUpgradeHasNoLinkAndOldTargetCannotChangeNewRecommendation() {
        var notice = new UpdateNotifications.Notice(parse("0.6.0"), true, null);
        assertTrue(buttons(chat.message(notice, null)).isEmpty());
        assertTrue(buttons(chat.message(notice, "v0.6.1")).isEmpty());
        var notes = chat.lookup(buttons(chat.message(notice, "v0.6.0")).getFirst());
        assertTrue(notes.valid(null, "v0.6.0"));
        assertFalse(notes.valid(null, null));

        var available = new UpdateNotifications.Notice(parse("0.6.0"), false, parse("0.6.1"));
        var events = buttons(chat.message(available, null));
        assertEquals(2, events.size());
        for (var event : events) {
            var action = chat.lookup(event);
            assertFalse(action.valid(null, null));
            assertTrue(action.valid(snapshot("0.6.1", Phase.SUCCESS, Status.AVAILABLE), null));
            assertFalse(action.valid(snapshot("0.6.2", Phase.SUCCESS, Status.AVAILABLE), null));
            assertFalse(action.valid(snapshot("0.6.1", Phase.SUCCESS, Status.IGNORED), null));
            assertFalse(action.valid(snapshot("0.6.1", Phase.FAILED, Status.AVAILABLE), null));
        }
    }

    private UpdateState snapshot(String version, Phase phase, Status status) {
        var build = new UpdateManifest.Build(parse("0.20.0"), 25, 123L);
        var release = new UpdateManifest.Release(parse(version), "v" + version, Instant.EPOCH, Map.of("26.3", build));
        return new UpdateState(phase, new Result(status, new Candidate(release, build), Platform.AUTO, null,
                null, null), Instant.EPOCH, null, Failure.NONE, false);
    }
}
