package dev.skypocket.feature;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.ClickGuiSoundConfig;
import dev.skypocket.gui.PanelAudio;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.sound.BuiltinSounds;
import dev.skypocket.sound.SoundManager;
import dev.skypocket.gui.setting.SoundSetting;
import dev.skypocket.gui.setting.SoundLibrarySetting;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.i18n.Localization;
import dev.skypocket.sound.SoundCatalog;
import dev.skypocket.sound.SoundImport;
import dev.skypocket.sound.SoundPreview;
import dev.skypocket.ui.widget.SoundBrowser;
import dev.skypocket.ui.widget.SoundPickerModel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Assemble the shared selector without touching Minecraft during module registration. */
public final class SoundSettings {
    private static SoundCatalog.Snapshot snapshot;
    private static SoundPickerModel index;
    private static boolean indexedEnglish;

    private SoundSettings() {}

    public static PanelAudio panel() {
        return new PanelAudio(SoundSettings::library, SoundSettings::interaction,
                SoundManager::opened, SoundManager::clicked, SoundManager::closeFeedback, SoundManager::previewActive,
                SoundManager::sliderChanged);
    }

    private static GroupSetting interaction(ClickGuiSoundConfig cfg) {
        var cue = cfg.open;
        var click = cfg.click;
        var slider = cfg.slider;
        var sound = picker("打开音效", () -> cue.sound, v -> cue.sound = v,
                () -> cfg.volume, () -> cue.pitch, Context.INTERFACE);
        return new GroupSetting("界面交互音效", () -> cfg.enabled, v -> cfg.enabled = v, List.of(
                new SliderSetting("界面音量", 0, 100, () -> cfg.volume * 100,
                        v -> cfg.volume = (float) (v / 100), "%.0f%%", 1)
                        .hint("只影响界面交互音效及其试听，不影响模块提醒。"),
                new BooleanSetting("打开界面", () -> cue.enabled, v -> cue.enabled = v)
                        .hint("打开 ClickGUI 时播放一次，最长 1.5 秒。手动试听可播放完整音频。"),
                sound,
                new SliderSetting("打开音高", .5, 2, () -> cue.pitch,
                        v -> cue.pitch = (float) v, "%.2f", .05),
                new BooleanSetting("点击反馈", () -> click.enabled, v -> click.enabled = v)
                        .hint("按钮、开关和有效导航时播放，最长 350 毫秒。手动试听可播放完整音频。"),
                picker("点击音效", () -> click.sound, v -> click.sound = v,
                        () -> cfg.volume, () -> click.pitch, Context.INTERFACE),
                new SliderSetting("点击音高", .5, 2, () -> click.pitch,
                        v -> click.pitch = (float) v, "%.2f", .05),
                new BooleanSetting("滑条反馈", () -> slider.enabled, v -> slider.enabled = v)
                        .hint("调整滑条时播放短促刻度音，最长 150 毫秒。手动试听可播放完整音频。"),
                picker("滑条音效", () -> slider.sound, v -> slider.sound = v,
                        () -> cfg.volume, () -> slider.pitch, Context.INTERFACE),
                new SliderSetting("滑条音高", .5, 2, () -> slider.pitch,
                        v -> slider.pitch = (float) v, "%.2f", .05)
        )).subtitle("为 ClickGUI 操作添加声音反馈");
    }

    public static SoundLibrarySetting library() {
        return new SoundLibrarySetting(SoundSettings::model, () -> SoundCatalog.INSTANCE.refresh(),
                () -> new Preview(() -> 0.5, () -> 1, Context.LIBRARY), Imports::new);
    }

    public static SoundSetting picker(String label, Supplier<String> read, Consumer<String> write,
                                      DoubleSupplier gain, DoubleSupplier pitch) {
        return picker(label, read, write, gain, pitch, Context.MODULE);
    }

    private static SoundSetting picker(String label, Supplier<String> read, Consumer<String> write,
                                       DoubleSupplier gain, DoubleSupplier pitch, Context context) {
        return new SoundSetting(label, read, write, SoundSettings::model, () -> SoundCatalog.INSTANCE.refresh())
                .preview(() -> new Preview(gain, pitch, context)).imports(Imports::new);
    }

    public static void add(List<Setting> rows, AlertSoundConfig audio) {
        add(rows, audio, "提醒音效", "音量", "音高");
    }

    public static void add(List<Setting> rows, AlertSoundConfig audio, String soundLabel, String volumeLabel, String pitchLabel) {
        add(rows, () -> audio.sound, v -> audio.sound = v,
                () -> audio.volume, v -> audio.volume = (float) v, () -> audio.pitch, v -> audio.pitch = (float) v,
                soundLabel, volumeLabel, pitchLabel);
    }

    public static void add(List<Setting> rows, Supplier<String> read, Consumer<String> write,
                           DoubleSupplier gain, DoubleConsumer setGain, DoubleSupplier pitch, DoubleConsumer setPitch) {
        add(rows, read, write, gain, setGain, pitch, setPitch, "提醒音效", "音量", "音高");
    }

    private static void add(List<Setting> rows, Supplier<String> read, Consumer<String> write,
                            DoubleSupplier gain, DoubleConsumer setGain, DoubleSupplier pitch, DoubleConsumer setPitch,
                            String soundLabel, String volumeLabel, String pitchLabel) {
        rows.add(picker(soundLabel, read, write, gain, pitch));
        rows.add(new SliderSetting(volumeLabel, 0, 200, () -> gain.getAsDouble() * 100,
                v -> setGain.accept(v / 100), "%.0f%%", 1));
        rows.add(new SliderSetting(pitchLabel, 0.5, 2, pitch, setPitch, "%.2f", 0.05));
    }

    private static final class Imports implements SoundBrowser.Imports {
        private SoundImport job;

        @Override public void start(Consumer<SoundBrowser.Report> send) {
            job = SoundImport.start(result -> deliver(send, result));
        }

        @Override public void requestDelete(String id, Consumer<SoundBrowser.Report> send) {
            job = SoundImport.requestDelete(id, result -> deliver(send, result));
        }

        @Override public void confirmDelete() { job.confirmDelete(); }

        private void deliver(Consumer<SoundBrowser.Report> send, SoundImport.Result result) {
            var name = result.name();
            var message = switch (result.status()) {
                case CANCELLED, CONFLICT -> "";
                case IMPORTED -> Localization.tr("已导入音效") + "  " + name;
                case REPLACED -> Localization.tr("已替换音效") + "  " + name;
                case DELETED -> Localization.tr("已删除") + "  " + name;
                case EXISTING -> Localization.tr("该音效已在音效库中");
                case ERROR, PICKER_ERROR -> Localization.tr(result.errorKey());
            };
            send.accept(new SoundBrowser.Report(name, message,
                    result.status() == SoundImport.Status.CONFLICT,
                    result.status() == SoundImport.Status.PICKER_ERROR));
        }

        @Override public void resolve(boolean replace) {
            job.resolve(replace ? SoundImport.Choice.REPLACE : SoundImport.Choice.KEEP_BOTH);
        }

        @Override public void cancel() {
            if (job != null) job.cancel();
            job = null;
        }

        @Override public void openFolder() { SoundImport.openFolder(); }
    }

    private enum Context { LIBRARY, MODULE, INTERFACE }

    private record Preview(DoubleSupplier gain, DoubleSupplier pitch, Context context) implements SoundBrowser.Preview {
        @Override public void toggle(String id) {
            SoundPreview.INSTANCE.toggle(this, id, (float) gain.getAsDouble(), (float) pitch.getAsDouble());
        }

        @Override public void stop() { SoundPreview.INSTANCE.stop(this); }

        @Override public SoundBrowser.Indicator indicator(String id) {
            return switch (SoundPreview.INSTANCE.state(this, id)) {
                case IDLE -> SoundBrowser.Indicator.PLAY;
                case PENDING, PLAYING -> SoundBrowser.Indicator.STOP;
                case LOADING -> SoundBrowser.Indicator.LOADING;
                default -> SoundBrowser.Indicator.ERROR;
            };
        }

        @Override public String message(String id) {
            return switch (SoundPreview.INSTANCE.state(this, id)) {
                case IDLE -> Localization.tr(context == Context.LIBRARY ? "试听音效 · 音量 50% · 音高 1.00" : "试听音效");
                case PENDING, PLAYING -> Localization.tr("停止试听");
                case LOADING -> Localization.tr("加载中，点击取消");
                case MUTED -> Localization.tr(switch (context) {
                    case INTERFACE -> "界面或游戏音量已静音";
                    case LIBRARY -> "游戏音量已静音";
                    case MODULE -> "模块或游戏音量已静音";
                });
                case BUSY -> Localization.tr("音频通道繁忙");
                case UNAVAILABLE -> Localization.tr("音效不可用");
                case NOT_STARTED -> Localization.tr("声音引擎未启动播放");
                case EXPIRED -> Localization.tr("试听准备超时");
                case FAILED -> Localization.tr("试听失败，请检查音频文件");
            };
        }
    }

    static Map<String, SoundPickerModel.Preset> presets(boolean english) {
        var result = new HashMap<String, SoundPickerModel.Preset>();
        BuiltinSounds.LABELS.forEach((id, zh) -> {
            String en = Localization.english(zh);
            result.put(id, new SoundPickerModel.Preset(english ? en : zh, zh + " " + en + " 内置音效"));
        });
        return result;
    }

    private static SoundPickerModel model() {
        var next = SoundCatalog.INSTANCE.snapshot();
        boolean english = Localization.isEnglish();
        if (next != snapshot || english != indexedEnglish) {
            if (snapshot == null || english != indexedEnglish || next.events() != snapshot.events()
                    || !next.files().equals(snapshot.files())) {
                index = new SoundPickerModel(next.events(), next.files(), next.loading(), next.failed(), presets(english));
                indexedEnglish = english;
            } else {
                index = index.withStatus(next.loading(), next.failed());
            }
            snapshot = next;
        }
        return index;
    }
}
