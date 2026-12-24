package dev.skypocket.feature.modules;

import dev.skypocket.config.feature.SlayerRadarConfig;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SliderSetting;

import java.util.List;

final class SlayerRadarSettings {
    static final String TARGET = "ENDERMAN_SLAYER_RADAR";

    private SlayerRadarSettings() {
    }

    static List<Setting> appearance(SlayerRadarConfig radar) {
        List<Setting> rows = List.of(
                new BooleanSetting("自动居中",
                        () -> radar.autoCenter,
                        v -> radar.autoCenter = v).preserveOnReset()
                        .hint("将雷达固定在屏幕中央；关闭后可手动摆放位置"),
                new SliderSetting("轨道半径", 16, 160,
                        () -> radar.radius,
                        v -> radar.radius = v,
                        "%.0f", 1),
                new SliderSetting("圆弧线宽", 1, 12,
                        () -> radar.arcWidth,
                        v -> radar.arcWidth = v,
                        "%.0f", 1),
                new SliderSetting("三角形与圆弧间距", 0, 40,
                        () -> radar.triangleGap,
                        v -> radar.triangleGap = v,
                        "%.0f", 1),
                new SliderSetting("三角形大小", 4, 48,
                        () -> radar.triangleSize,
                        v -> radar.triangleSize = v,
                        "%.0f", 1),
                new SliderSetting("头像大小", 4, 64,
                        () -> radar.headSize,
                        v -> radar.headSize = (int) Math.round(v),
                        "%.0f", 1),
                new SliderSetting("头像与三角形间距", 0, 40,
                        () -> radar.headGap,
                        v -> radar.headGap = v,
                        "%.0f", 1),
                new SliderSetting("绿色距离上限", 0.5, 64,
                        () -> radar.nearDistance,
                        v -> radar.nearDistance = v,
                        "%.1f", 0.5),
                new SliderSetting("黄色距离", 1, 64,
                        () -> radar.midDistance,
                        v -> radar.midDistance = v,
                        "%.1f", 0.5),
                new SliderSetting("红色距离下限", 1, 64,
                        () -> radar.farDistance,
                        v -> radar.farDistance = v,
                        "%.1f", 0.5),
                new ColorSetting("近距颜色",
                        () -> radar.nearColor,
                        v -> radar.nearColor = v),
                new ColorSetting("中距颜色",
                        () -> radar.midColor,
                        v -> radar.midColor = v),
                new ColorSetting("远距颜色",
                        () -> radar.farColor,
                        v -> radar.farColor = v));
        rows.forEach(Setting::sharedOnReset);
        return rows;
    }
}
