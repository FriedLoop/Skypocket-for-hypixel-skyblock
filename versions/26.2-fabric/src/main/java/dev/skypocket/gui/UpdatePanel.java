package dev.skypocket.gui;

import dev.skypocket.ClientUpdates;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.UpdateCheckConfig;
import dev.skypocket.gui.setting.*;
import dev.skypocket.update.UpdateService;
import dev.skypocket.update.UpdatePolicy;
import dev.skypocket.update.UpdateResolver.Platform;
import dev.skypocket.update.UpdateVersion.Channel;
import dev.skypocket.update.UpdateState;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import static dev.skypocket.i18n.Localization.tr;

/** Panel preferences and the small shared presentation used by the title and check row. */
final class UpdatePanel {
    static final String HEADER = "更新";
    static final String SAVE_WARNING = "忽略设置保存失败，当前更改仅在本次运行生效。";
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private final ModConfig owner;
    private final UpdateCheckConfig config;
    private UpdateState previous;
    private long second;
    private String language;
    private View view;

    UpdatePanel(ModConfig owner) {
        this.owner = owner;
        config = owner.updateCheckBlock;
    }

    private void changed() {
        if (owner == ConfigManager.get()) ClientUpdates.preferencesChanged();
    }

    Setting automatic() {
        return new BooleanSetting("自动检查更新", () -> config.enabled, value -> {
            config.enabled = value;
            changed();
        }).hint("仅在本机模拟服务启用时检查版本。关闭后仍可手动检查。");
    }

    static String channelLabel(Channel channel) {
        return switch (channel) {
            case STABLE -> "正式版";
            case BETA -> "测试版";
            case ALPHA -> "实验版";
        };
    }

    static String platformLabel(Platform platform) {
        return switch (platform) {
            case AUTO -> "自动";
            case CURSEFORGE -> "CurseForge";
            case GITHUB -> "GitHub";
        };
    }

    private static final List<String> CHANNELS = Arrays.stream(Channel.values()).map(UpdatePanel::channelLabel).toList();
    private static final List<String> PLATFORMS = Arrays.stream(Platform.values()).map(UpdatePanel::platformLabel).toList();

    Setting channel() {
        return new DropdownSetting("更新渠道", () -> CHANNELS,
                () -> channelLabel(Channel.fromKey(config.channel)), option -> {
                    int index = CHANNELS.indexOf(option);
                    if (index < 0) return;
                    config.channel = Channel.values()[index].key();
                    changed();
                }).hint("测试版包含正式版，实验版接收所有版本。切换渠道不会推荐降级。");
    }

    Setting platform() {
        return new DropdownSetting("下载平台", () -> PLATFORMS,
                () -> platformLabel(Platform.fromKey(config.platform)), option -> {
                    int index = PLATFORMS.indexOf(option);
                    if (index < 0) return;
                    config.platform = Platform.values()[index].key();
                    changed();
                }).hint("自动模式优先 CurseForge。GitHub 发布满 12 小时仍未同步时允许推荐 GitHub。");
    }

    Setting postUpdateNotification(Runnable clearUpgrade) {
        return new BooleanSetting("更新后聊天提醒", () -> config.postUpdateNotification, value -> {
            config.postUpdateNotification = value;
            if (!value && owner == ConfigManager.get()) clearUpgrade.run();
        }).hint("升级后首次进入世界时提醒。关闭后清除待显示的升级提醒。");
    }

    ActionSetting check(Runnable openDetails, Runnable manualCheck) {
        return new ActionSetting(() -> tr("检查更新"), () -> current().button(), () -> {
            if (current().details()) openDetails.run();
            else manualCheck.run();
        }).status(() -> current().detail(), () -> current().enabled());
    }

    private View current() {
        UpdateService service = ClientUpdates.service();
        UpdateState state = service == null ? null : service.state();
        long now = System.currentTimeMillis() / 1000;
        String lang = tr("检查更新");
        if (view == null || previous != state || second != now || !lang.equals(language)) {
            previous = state;
            second = now;
            language = lang;
            view = panelView(state, service == null ? null : service.manualDeadline(), Instant.now());
        }
        return view;
    }

    record View(String detail, String button, boolean enabled, boolean details) {
        View(String detail, String button, boolean enabled) { this(detail, button, enabled, false); }
    }

    static View panelView(UpdateState state, Instant deadline, Instant now) {
        View base = present(state, deadline, now);
        if (state == null || state.phase() != UpdateState.Phase.SUCCESS) return base;
        return switch (state.result().status()) {
            case AVAILABLE -> new View(base.detail(), tr("查看更新"), true, true);
            case WAITING, IGNORED, INCOMPATIBLE -> new View(base.detail(), tr("查看详情"), true, true);
            default -> base;
        };
    }

    static View present(UpdateState state, Instant deadline, Instant now) {
        if (state == null) return new View(tr("更新检测服务尚未启用"), tr("立即检查"), false);
        boolean checking = state.phase() == UpdateState.Phase.CHECKING;
        boolean unknown = state.phase() == UpdateState.Phase.UNKNOWN_VERSION;
        boolean failed = state.phase() == UpdateState.Phase.FAILED;
        long seconds = deadline != null && deadline.isAfter(now) ? Duration.between(now, deadline).minusNanos(1).toSeconds() + 1 : 0;
        String button = checking ? tr("检查中…") : seconds > UpdatePolicy.MANUAL_COOLDOWN.toSeconds() ? tr("稍后重试")
                : seconds > 0 ? seconds + "s" : failed ? tr("重试") : tr("立即检查");
        String detail = summary(state);
        if (state.diskError()) detail += " · " + tr("缓存写入失败");
        if (state.lastSuccess() != null) detail += " · " + tr("上次成功") + " " + TIME.format(state.lastSuccess());
        return new View(detail, button, !unknown && !checking && seconds == 0);
    }

    static String summary(UpdateState state) {
        if (state == null) return tr("更新检测服务尚未启用");
        return tr("本机模拟") + " · " + switch (state.phase()) {
            case UNCHECKED -> tr("尚未检查更新");
            case CHECKING -> tr("正在检查更新…");
            case UNKNOWN_VERSION -> tr("无法识别当前版本");
            case FAILED -> tr(switch (state.failure()) {
                case NETWORK -> "无法连接更新服务";
                case TIMEOUT -> "检查更新超时";
                case HTTP -> "更新服务暂时不可用";
                case RATE_LIMIT -> "请求过于频繁，请稍后重试";
                case INVALID_DATA -> "更新清单无效";
                default -> "检查更新失败";
            });
            case SUCCESS -> {
                var result = state.result();
                yield switch (result.status()) {
                    case CURRENT -> tr("已是最新版本");
                    case AHEAD -> tr("当前版本高于所选渠道");
                    case NO_BUILD -> tr("暂无适配当前游戏版本的构建");
                    case INCOMPATIBLE -> tr("需要升级 Java 或 Fabric Loader");
                    case IGNORED -> tr("已忽略版本") + " v" + result.recommended().release().version();
                    case WAITING -> "v" + result.pending().release().version() + " · " + tr("等待 CurseForge 同步");
                    case AVAILABLE -> tr("发现新版本") + " v" + result.recommended().release().version()
                            + " · " + tr(platformLabel(result.destination()));
                };
            }
        };
    }
}
