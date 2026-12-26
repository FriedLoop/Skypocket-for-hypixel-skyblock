package dev.skypocket.gui;

import dev.skypocket.ClientUpdates;
import dev.skypocket.update.UpdateNotifications;
import dev.skypocket.update.UpdateState;
import dev.skypocket.update.UpdateVersion;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.lang.ref.WeakReference;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static dev.skypocket.i18n.Localization.tr;

/** Process-local chat actions. No command, URL or version is taken from incoming chat text. */
public final class UpdateChat {
    enum Kind { DETAILS, IGNORE, NOTES }
    record Action(Kind kind, UpdateVersion target) {
        boolean valid(UpdateState state, String installedTag) {
            return kind == Kind.NOTES ? notes("v" + target, installedTag) != null
                    : target.equals(UpdateNotifications.recommended(state));
        }
    }

    // Chat owns the events. WeakHashMap would allow a different, equal SuggestCommand to match.
    record Binding(WeakReference<ClickEvent> marker, Action action) {}
    private final List<Binding> actions = new ArrayList<>();

    static void prune(List<Binding> bindings) {
        bindings.removeIf(binding -> binding.marker().refersTo(null));
    }

    static URI notes(String installed, String installedTag) {
        return "v0.6.0".equals(installed) && installed.equals(installedTag)
                ? URI.create(FooterLink.GITHUB.destination + "/releases/tag/" + installed) : null;
    }

    private Component button(String label, Kind kind, UpdateVersion target) {
        // If another mod bypasses ChatScreen, vanilla can only suggest the plain label, never run it.
        var marker = new ClickEvent.SuggestCommand(label + " " + target);
        prune(actions);
        actions.add(new Binding(new WeakReference<>(marker), new Action(kind, target)));
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withUnderlined(true).withClickEvent(marker));
    }

    private static MutableComponent prefix() {
        return Component.literal("[SkyPocket] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("[" + tr("本机模拟") + "] ").withStyle(ChatFormatting.GRAY));
    }

    public Component message(UpdateNotifications.Notice notice, String installedTag) {
        var line = prefix();
        if (notice.upgraded()) {
            line.append(Component.literal(tr("已更新至 %s").formatted(notice.installed())).withStyle(ChatFormatting.WHITE));
            if (notes("v" + notice.installed(), installedTag) != null) {
                line.append(" ").append(button(tr("查看本次更新内容"), Kind.NOTES, notice.installed()));
            }
        }
        if (notice.available() != null) {
            if (notice.upgraded()) line.append("\n");
            line.append(Component.literal(tr("发现新版本 %s，当前版本 %s").formatted(notice.available(), notice.installed()))
                    .withStyle(ChatFormatting.WHITE));
            line.append(" ").append(button(tr("查看更新"), Kind.DETAILS, notice.available()));
            line.append(" ").append(button(tr("忽略此版本"), Kind.IGNORE, notice.available()));
        }
        return line;
    }

    Action lookup(ClickEvent event) {
        if (event == null) return null;
        prune(actions);
        for (var binding : actions) {
            if (binding.marker().refersTo(event)) return binding.action();
        }
        return null;
    }

    static String ignoreFeedback(UpdateVersion target, boolean saved) {
        return tr("已忽略版本") + " " + target + (saved ? "" : " · " + tr(UpdatePanel.SAVE_WARNING));
    }

    public boolean click(ClickEvent event) {
        var action = lookup(event);
        if (action == null) return false;
        var client = Minecraft.getInstance();
        var service = ClientUpdates.service();
        if (service == null || client.player == null) return true;
        var chat = client.gui.hud.getChat();
        String tag = service.installedTag();
        if (!action.valid(service.state(), tag)) {
            chat.addClientSystemMessage(prefix().append(tr("此更新提示已失效，请查看最新版本详情。")));
            return true;
        }
        switch (action.kind()) {
            case DETAILS -> {
                var screen = new OneClickScreen();
                client.gui.setScreen(screen);
                screen.openDetails();
            }
            case IGNORE -> {
                boolean saved = ClientUpdates.ignore(action.target());
                chat.addClientSystemMessage(prefix().append(ignoreFeedback(action.target(), saved)));
            }
            case NOTES -> ConfirmLinkScreen.confirmLinkNow(client.gui.screen(), notes("v" + action.target(), tag));
        }
        return true;
    }
}
