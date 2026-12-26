package dev.skypocket.gui;

import dev.skypocket.update.UpdatePolicy;
import dev.skypocket.update.UpdateState;
import dev.skypocket.update.UpdateVersion;
import dev.skypocket.update.UpdateVersion.Channel;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static dev.skypocket.i18n.Localization.tr;
import static dev.skypocket.update.UpdateResolver.*;

/** Immutable content for the current snapshot. Only the published release is linkable in preview. */
record UpdateDetails(String heading, List<String> lines, List<Action> actions) {
    enum Kind { CHECK, IGNORE, RESTORE, LOG, DOWNLOAD, SETTINGS, CLOSE }
    record Action(Kind kind, String caption, boolean enabled, UpdateVersion target, URI link) {}
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

    static UpdateDetails build(String installed, String mc, String channel, String platform, UpdateState state,
                               Instant deadline, String installedTag, Instant now, boolean ignoreSaveFailed) {
        var lines = new ArrayList<String>();
        var actions = new ArrayList<Action>();
        var check = UpdatePanel.present(state, deadline, now);
        String heading = UpdatePanel.summary(state);
        var result = state == null ? null : state.result();
        boolean fresh = state != null && state.phase() == UpdateState.Phase.SUCCESS && result != null;
        Candidate target = fresh ? switch (result.status()) {
            case AVAILABLE, IGNORED -> result.recommended();
            case WAITING -> result.pending();
            case INCOMPATIBLE -> result.incompatible();
            default -> null;
        } : null;
        String versions = target == null ? installed : installed + "  →  v" + target.release().version();
        lines.add(versions + "   ·   Minecraft " + mc);
        if (ignoreSaveFailed) lines.add(tr(UpdatePanel.SAVE_WARNING));
        if (target != null) {
            var release = target.release();
            lines.add(tr("发布类型") + "  " + tr(UpdatePanel.channelLabel(release.version().channel()))
                    + "   ·   " + DATE.format(release.publishedAt()));
        }
        Platform selected = Platform.fromKey(platform);
        lines.add(tr("更新渠道") + "  " + tr(UpdatePanel.channelLabel(Channel.fromKey(channel)))
                + "   ·   " + tr("下载平台") + "  " + tr(UpdatePanel.platformLabel(selected)));
        if (fresh && result.pending() != null) {
            var pending = result.pending().release();
            if (result.recommended() != null) lines.add("v" + pending.version() + " · " + tr("等待 CurseForge 同步"));
            if (selected == Platform.AUTO) {
                Instant cutoff = result.pending().fallbackAt();
                long minutes = Math.max(0, (Duration.between(now, cutoff).getSeconds() + 59) / 60);
                lines.add(minutes == 0 ? tr("已到回退时间，请重新检查")
                        : tr("距离允许推荐 GitHub 还有 %s").formatted(minutes / 60 + "h " + minutes % 60 + "m"));
            } else {
                lines.add(tr("仅等待 CurseForge，不自动切换平台。"));
            }
        }
        if (fresh && result.incompatible() != null) {
            var other = result.incompatible();
            lines.add("v" + other.release().version() + " · Java ≥ " + other.build().javaVersion()
                    + " · Fabric Loader ≥ " + other.build().loader());
        }
        if (state != null && !fresh && result != null && result.recommended() != null) {
            lines.add(tr("历史记录，仅供参考") + " · v" + result.recommended().release().version());
        }
        if (state != null && state.lastSuccess() != null) {
            lines.add(tr("上次成功") + "  " + UpdatePanel.TIME.format(state.lastSuccess()));
        }
        if (state != null && state.diskError()) lines.add(tr("缓存写入失败"));
        if (deadline != null && deadline.isAfter(now.plus(UpdatePolicy.MANUAL_COOLDOWN))) {
            lines.add(tr("可重试时间") + "  " + UpdatePanel.TIME.format(deadline));
        }
        actions.add(new Action(Kind.CHECK, check.enabled() && fresh ? tr("重新检查") : check.button(),
                check.enabled(), null, null));
        if (fresh && result.recommended() != null) {
            boolean ignored = result.status() == Status.IGNORED;
            actions.add(new Action(ignored ? Kind.RESTORE : Kind.IGNORE, tr(ignored ? "取消忽略" : "忽略此版本"),
                    true, result.recommended().release().version(), null));
            if (ignored) lines.add(tr("仅忽略此版本，后续新版本仍会提醒。"));
        }
        URI notes = UpdateChat.notes(installed, installedTag);
        if (fresh && result.status() == Status.CURRENT && notes != null) {
            actions.add(new Action(Kind.LOG, tr("查看更新日志"), true, null, notes));
        } else if (target != null) {
            lines.add(tr("本机模拟不提供下载或模拟版本外链。"));
            actions.add(new Action(Kind.LOG, tr("查看更新日志"), false, null, null));
            if (state.available() || result.status() == Status.WAITING && selected == Platform.AUTO) {
                String label = state.available() ? tr(UpdatePanel.platformLabel(result.destination()))
                        : tr("提前查看 GitHub");
                actions.add(new Action(Kind.DOWNLOAD, label, false, null, null));
            }
        }
        return new UpdateDetails(heading, List.copyOf(lines), List.copyOf(actions));
    }
}
