package dev.skypocket.sound;

import dev.skypocket.i18n.Localization;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SoundProbeTest {
    @Test void warmAndFlushHaveDistinctLocalizedActionResults() {
        assertNotEquals(SoundProbe.warming(0), SoundProbe.warming(3));
        assertTrue(SoundProbe.warming(3).contains("3"));
        var flush = SoundProbe.flushed(new PcmCache.Reset(2, 12345, 1));
        assertTrue(flush.contains("12345 B"));
        assertFalse(flush.contains("decodes="));
        assertTrue(Localization.english("预热完成 · 成功 %d · 失败 %d · 跳过 %d")
                .formatted(3, 2, 1).contains("Ready 3"));
        assertTrue(Localization.english("已清理声音缓存 · 移除 %d 项（%d B）· 取消 %d 个在途任务")
                .formatted(2, 12345, 1).contains("Cancelled 1"));
    }
}
