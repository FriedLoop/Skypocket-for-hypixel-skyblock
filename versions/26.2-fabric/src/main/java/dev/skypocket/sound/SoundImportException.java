package dev.skypocket.sound;

import java.io.IOException;

/** Keep localized feedback independent of decoder and OS exception text. */
final class SoundImportException extends IOException {
    enum Reason {
        PICKER("无法打开文件选择器，可手动将 MP3 放入音效目录"),
        MISSING("找不到所选文件"),
        FORMAT("请选择 MP3 文件"),
        NAME("文件名不可用，请重命名后重试"),
        READ("无法读取所选文件，请检查文件权限或链接"),
        SIZE("音频文件不能超过 16 MiB"),
        DURATION("音效时长不能超过 30 秒"),
        DECODE("无法解码此音频，请检查 MP3 文件是否损坏"),
        WRITE("无法写入音效目录，请检查权限和可用空间"),
        DELETE("删除失败，请检查文件和权限"),
        DELETE_CHANGED("文件已变化，请刷新后再删除"),
        CHANGED("目标文件已变化，请重新导入"),
        BUSY("已有音效正在导入"),
        FOLDER("无法打开音效目录"),
        OTHER("音效导入失败，请查看日志");

        final String key;

        Reason(String key) {
            this.key = key;
        }
    }

    final Reason reason;

    SoundImportException(Reason reason) {
        this(reason, null);
    }

    SoundImportException(Reason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }
}
