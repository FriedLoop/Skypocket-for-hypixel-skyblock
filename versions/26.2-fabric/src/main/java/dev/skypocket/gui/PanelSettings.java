package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.ActionSetting;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.DropdownSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.font.FontLab;
import dev.skypocket.render.gui.ClickGuiBlur;
import dev.skypocket.render.gui.GuiPanelCache;
import dev.skypocket.util.Easing;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The ClickGUI's own settings page rows, independent of the screen's navigation and shell. */
final class PanelSettings {
    private PanelSettings() {
    }

    static List<Setting> build(Runnable toggleDevDrawer) {
        ModConfig cfg = ConfigManager.get();
        return List.of(
                new Header("外观", "调整主题、毛玻璃、透明度与字体"),
                // Palette. The setter applies it immediately; Setting already wraps it with touch(), so
                // the panel cache drops its baked texture and the very next frame is drawn with the new
                // colours (see GuiTheme).
                new DropdownSetting("主题", dev.skypocket.gui.theme.ThemeStore::names,
                        () -> cfg.clickGuiTheme, v -> {
                            cfg.clickGuiTheme = v;
                            dev.skypocket.gui.theme.ThemeStore.apply(v);
                        }),
                new BooleanSetting("毛玻璃效果", () -> cfg.clickGuiBlur, v -> {
                    cfg.clickGuiBlur = v;
                    ClickGuiBlur.apply();
                }),
                new SliderSetting("毛玻璃强度", 0, 100, () -> cfg.clickGuiBlurIntensity, v -> {
                    cfg.clickGuiBlurIntensity = (int) Math.round(v);
                    ClickGuiBlur.apply();
                }, "%.0f%%", 1),
                new SliderSetting("背景透明度", 0, 255, () -> cfg.clickGuiBackgroundAlpha,
                        v -> cfg.clickGuiBackgroundAlpha = (int) Math.round(v), "%.0f", 1),
                new BooleanSetting("HUD 使用 SkyPocket 字体", () -> cfg.hudSkyPocketFont,
                        v -> {
                            cfg.hudSkyPocketFont = v;
                            ConfigManager.touch();
                        }),

                new Header("布局与动画", "调整 ClickGUI 缩放和打开/关闭动画"),
                new SliderSetting("ClickGUI 缩放",
                        ModConfig.CLICK_GUI_SCALE_MIN, ModConfig.CLICK_GUI_SCALE_MAX,
                        () -> cfg.clickGuiScale, v -> cfg.clickGuiScale = (float) v, "%.1f",
                        ModConfig.CLICK_GUI_SCALE_STEP),
                new SliderSetting("动画时长", 0, 600, () -> cfg.clickGuiAnimDuration,
                        v -> cfg.clickGuiAnimDuration = (int) Math.round(v), "%.0fms", 10),
                new DropdownSetting("缓动曲线", Easing::ids,
                        () -> cfg.clickGuiEasing, v -> cfg.clickGuiEasing = v),

                new Header("行为", "控制模块生效范围和界面语言"),
                new BooleanSetting("SkyBlock 模块仅在 SkyBlock 生效", () -> cfg.skyBlockModulesOnly,
                        v -> cfg.skyBlockModulesOnly = v),
                new DropdownSetting("语言",
                        () -> List.of("跟随系统", "中文", "English"),
                        Localization::displayName,
                        value -> {
                            String code = switch (value) {
                                case "中文" -> "zh_cn";
                                case "English" -> "en_us";
                                default -> "system";
                            };
                            if (code.equals(cfg.language)) {
                                return;
                            }
                            cfg.language = code;
                            ConfigManager.save();
                            Minecraft mc = Minecraft.getInstance();
                            mc.schedule(() -> {
                                if (mc.gui.screen() instanceof OneClickScreen s) {
                                    s.rebuildAfterLanguageChange();
                                }
                            });
                        }),

                new Header("性能", "控制面板渲染缓存"),
                new BooleanSetting("面板渲染缓存", () -> cfg.clickGuiPanelCache, v -> {
                    cfg.clickGuiPanelCache = v;
                    if (!v) {
                        GuiPanelCache.release();
                    }
                }),

                // Everything diagnostic lives here, folded away: these rows only write to the log and
                // are of no use to a player. Giving the next debug switch an obvious home beats
                // sprinkling them through the panel's settings.
                new GroupSetting("调试", List.of(
                        // Live token editor: gallery on the left, tokens in the middle, editor on the right.
                        new ActionSetting("主题工作室", toggleDevDrawer),
                        // Master switch for the mod's information logs; warnings and errors always print.
                        new BooleanSetting("调试日志", () -> cfg.debugLog, v -> {
                            cfg.debugLog = v;
                            dev.skypocket.SkyPocketLog.apply(v);
                        }),
                        // Five-second line: frames, blits, bakes, and which gate a frame stopped at.
                        new BooleanSetting("面板缓存统计", () -> cfg.panelCacheStats,
                                v -> cfg.panelCacheStats = v),
                        // UI v2 font comparison. These knobs are intentionally not persisted config:
                        // they are temporary experiment controls and disappear when a policy is chosen.
                        new Header("字体实验", "字体栅格、字重与渲染实验"),
                        new BooleanSetting("实验：整数 advance", FontLab::integerAdvance,
                                FontLab::setIntegerAdvance),
                        new DropdownSetting("实验：原点定位", FontLab::originIds,
                                FontLab::originId, FontLab::setOrigin),
                        new DropdownSetting("实验：Hinting", FontLab::hintingIds,
                                FontLab::hintingId, FontLab::setHinting),
                        new DropdownSetting("实验：字重", FontLab::weightIds,
                                FontLab::weightId, FontLab::setWeight),
                        new DropdownSetting("实验：光栅倍率", FontLab::oversampleIds,
                                FontLab::oversampleId, FontLab::setOversample),
                        new BooleanSetting("实验：线性字体采样", FontLab::linearFilter,
                                FontLab::setLinearFilter),
                        new BooleanSetting("实验：自研字形图集", FontLab::atlasText,
                                FontLab::setAtlasText),
                        new SliderSetting("实验：覆盖率 Gamma", 0.8, 1.4,
                                FontLab::gamma, FontLab::setGamma, "%.2f", 0.05),
                        new ActionSetting("实验：应用最佳预设", () -> {
                            FontLab.applyBestPreset();
                            ConfigManager.touch();
                        }),
                        new ActionSetting("实验：应用 2x 平滑", () -> {
                            FontLab.applySmoothPreset();
                            ConfigManager.touch();
                        }),
                        new ActionSetting("实验：恢复原生字体", () -> {
                            FontLab.applyCrispPreset();
                            ConfigManager.touch();
                        })
                )).subtitle("字体与渲染调试选项")
        );
    }

    static int height(List<Setting> settings) {
        int total = 0;
        for (Setting setting : settings) {
            total += setting.height();
        }
        return total;
    }
}
