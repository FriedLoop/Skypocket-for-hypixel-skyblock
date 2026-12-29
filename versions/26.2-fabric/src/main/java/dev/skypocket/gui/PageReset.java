package dev.skypocket.gui;

import dev.skypocket.SkyPocketLog;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.i18n.Localization;

/** Confirmation and feedback belong to one page, never to the shared settings list. */
final class PageReset {
    enum Status { IDLE, CONFIRM, DONE, FAILED }

    private final SettingDefaults defaults;
    private Status status = Status.IDLE;
    private long until;
    private long revision;

    PageReset(SettingDefaults defaults) {
        this.defaults = defaults;
    }

    Status status(long now) {
        if (status != Status.IDLE && (now >= until || revision != ConfigManager.revision())) {
            status = Status.IDLE;
        }
        return status;
    }

    boolean click(long now) {
        if (!defaults.available()) return false;
        boolean changed = false;
        if (status(now) != Status.CONFIRM) {
            status = Status.CONFIRM;
            until = now + 5_000_000_000L;
        } else {
            try {
                boolean modified = defaults.modified();
                defaults.restore();
                changed = modified && !defaults.modified();
                status = Status.DONE;
            } catch (RuntimeException failure) {
                SkyPocketLog.of("settings").warn("Page reset incomplete", failure);
                status = Status.FAILED;
            }
            until = now + 2_000_000_000L;
        }
        revision = ConfigManager.revision();
        return changed;
    }

    String label() {
        return switch (status(System.nanoTime())) {
            case IDLE -> Localization.tr("恢复默认值");
            case CONFIRM -> defaults.shared()
                    ? Localization.tr("再次点击确认（含共享雷达外观）")
                    : Localization.tr("再次点击确认恢复本页");
            case DONE -> Localization.tr("已恢复默认值");
            case FAILED -> Localization.tr("未能完整恢复，请检查日志");
        };
    }
}
